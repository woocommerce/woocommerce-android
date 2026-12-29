package com.woocommerce.android.ui.media

import com.woocommerce.android.R.string
import com.woocommerce.android.media.MediaFilesRepository
import com.woocommerce.android.media.ProductImagesNotificationHandler
import com.woocommerce.android.media.ProductImagesUploadWorker
import com.woocommerce.android.media.ProductImagesUploadWorker.Event
import com.woocommerce.android.media.ProductImagesUploadWorker.Work
import com.woocommerce.android.media.ProductUploadTarget
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.media.MediaFileUploadHandler.ProductImageUploadData
import com.woocommerce.android.ui.media.MediaFileUploadHandler.UploadStatus
import com.woocommerce.android.ui.products.details.ProductDetailRepository
import com.woocommerce.android.ui.products.details.ProductDetailViewModel
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.media.MediaTestUtils
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.MediaStore.MediaErrorType
import org.wordpress.android.fluxc.store.MediaStore.MediaErrorType.NULL_MEDIA_ARG
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.util.DateTimeUtils
import java.util.Date

@ExperimentalCoroutinesApi
class MediaFileUploadHandlerTest : BaseUnitTest() {
    companion object {
        private const val REMOTE_PRODUCT_ID = 1L
        private const val LOCAL_SITE_ID = 1
        private const val OTHER_LOCAL_SITE_ID = 2
        private val TARGET = ProductUploadTarget(LOCAL_SITE_ID, REMOTE_PRODUCT_ID)
        private const val TEST_URI = "test"
        private const val OTHER_TEST_URI = "test2"
    }

    private val eventsFlow = MutableSharedFlow<Event>(extraBufferCapacity = Int.MAX_VALUE)

    private val notificationHandler: ProductImagesNotificationHandler = mock()
    private val productImagesUploadWorker: ProductImagesUploadWorker = mock {
        on { events } doReturn eventsFlow
    }
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) } doAnswer { it.arguments.first().toString() }
    }
    private val productDetailRepository: ProductDetailRepository = mock()
    private val selectedSite: SelectedSite = mock {
        on { getSelectedSiteId() } doReturn LOCAL_SITE_ID
    }
    private val siteStore: SiteStore = mock()
    private lateinit var mediaFileUploadHandler: MediaFileUploadHandler

    @Before
    fun setup() {
        mediaFileUploadHandler = MediaFileUploadHandler(
            notificationHandler = notificationHandler,
            worker = productImagesUploadWorker,
            resourceProvider = resourceProvider,
            productDetailRepository = productDetailRepository,
            selectedSite = selectedSite,
            siteStore = siteStore,
            appCoroutineScope = TestScope(coroutinesTestRule.testDispatcher)
        )
    }

    @Test
    fun `when an upload is requested, then update the status`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val ongoingUploads = mediaFileUploadHandler.observeCurrentUploads(REMOTE_PRODUCT_ID).first()

        assertThat(ongoingUploads).contains(TEST_URI)
    }

    @Test
    fun `when media is fetched, then start uploading it`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val fetchedMedia = MediaTestUtils.createRemoteTestMedia().build()
        eventsFlow.tryEmit(
            Event.MediaUploadEvent.FetchSucceeded(
                TARGET,
                TEST_URI,
                fetchedMedia
            )
        )

        verify(productImagesUploadWorker).enqueueWork(
            Work.UploadMedia(
                TARGET,
                TEST_URI,
                fetchedMedia
            )
        )
    }

    @Test
    fun `given there is no external observer, when fetching media fails, then notify failure`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        eventsFlow.tryEmit(
            Event.MediaUploadEvent.FetchFailed(
                TARGET,
                TEST_URI
            )
        )

        val error = ProductImageUploadData(
            target = TARGET,
            localUri = TEST_URI,
            uploadStatus = UploadStatus.Failed(
                mediaErrorMessage = resourceProvider.getString(string.product_image_service_error_media_null),
                mediaErrorType = NULL_MEDIA_ARG
            )
        )
        verify(notificationHandler).postUploadFailureNotification(anyOrNull(), eq(listOf(error)))
    }

    @Test
    fun `given there is external observer, when upload finishes, then notify it`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val mediaModel = MediaTestUtils.createRemoteTestMedia()
            .postId(REMOTE_PRODUCT_ID)
            .build()

        val delivered = mediaFileUploadHandler.observeSuccessfulUploads(REMOTE_PRODUCT_ID).runAndCaptureValues {
            eventsFlow.tryEmit(Event.MediaUploadEvent.UploadSucceeded(TARGET, TEST_URI, mediaModel))
        }

        assertThat(delivered).containsExactly(mediaModel)
    }

    @Test
    fun `given an upload is queued in one store, when the merchant switches stores, then keep it in that store`() =
        testBlocking {
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))
            assertThat(mediaFileUploadHandler.activeUploadProductIds.first()).containsExactly(REMOTE_PRODUCT_ID)
            doReturn(OTHER_LOCAL_SITE_ID).whenever(selectedSite).getSelectedSiteId()
            val fetchedMedia = MediaTestUtils.createRemoteTestMedia().build()

            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchSucceeded(TARGET, TEST_URI, fetchedMedia))

            verify(productImagesUploadWorker).enqueueWork(Work.UploadMedia(TARGET, TEST_URI, fetchedMedia))
            val uploadsInNewStore = mediaFileUploadHandler.observeCurrentUploads(REMOTE_PRODUCT_ID).first()
            assertThat(uploadsInNewStore).isEmpty()
            assertThat(mediaFileUploadHandler.activeUploadProductIds.first()).isEmpty()
        }

    @Test
    fun `given uploads for the same product ID in another store, when observing the product, then do not deliver them`() =
        testBlocking {
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI, OTHER_TEST_URI))
            val mediaModel = MediaTestUtils.createRemoteTestMedia()
                .postId(REMOTE_PRODUCT_ID)
                .build()
            eventsFlow.tryEmit(Event.MediaUploadEvent.UploadSucceeded(TARGET, TEST_URI, mediaModel))
            doReturn(OTHER_LOCAL_SITE_ID).whenever(selectedSite).getSelectedSiteId()

            val delivered = mediaFileUploadHandler.observeSuccessfulUploads(REMOTE_PRODUCT_ID).runAndCaptureValues {
                eventsFlow.tryEmit(Event.MediaUploadEvent.UploadSucceeded(TARGET, OTHER_TEST_URI, mediaModel))
            }

            assertThat(delivered).isEmpty()
        }

    @Test
    fun `given the merchant switched stores, when a failed upload is retried, then upload only that one to its store`() =
        testBlocking {
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI, OTHER_TEST_URI))
            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchFailed(TARGET, TEST_URI))
            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchFailed(TARGET, OTHER_TEST_URI))
            lenient().doReturn(OTHER_LOCAL_SITE_ID).whenever(selectedSite).getSelectedSiteId()

            mediaFileUploadHandler.retryUpload(LOCAL_SITE_ID, REMOTE_PRODUCT_ID, TEST_URI)

            // The original attempt and the retry
            verify(productImagesUploadWorker, times(2)).enqueueWork(Work.FetchMedia(TARGET, TEST_URI))
            val errors = mediaFileUploadHandler.observeCurrentUploadErrors(LOCAL_SITE_ID, REMOTE_PRODUCT_ID).first()
            assertThat(errors.map { it.localUri }).containsExactly(OTHER_TEST_URI)
        }

    @Test
    fun `given failed uploads for the same product ID in two stores, when clearing one, then keep the other`() =
        testBlocking {
            val otherTarget = ProductUploadTarget(OTHER_LOCAL_SITE_ID, REMOTE_PRODUCT_ID)
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))
            doReturn(OTHER_LOCAL_SITE_ID).whenever(selectedSite).getSelectedSiteId()
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))
            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchFailed(TARGET, TEST_URI))
            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchFailed(otherTarget, TEST_URI))

            mediaFileUploadHandler.clearImageErrors(LOCAL_SITE_ID, REMOTE_PRODUCT_ID)

            verify(notificationHandler).removeUploadFailureNotification(TARGET)
            val errors = mediaFileUploadHandler.observeCurrentUploadErrors(LOCAL_SITE_ID, REMOTE_PRODUCT_ID).first()
            val otherErrors = mediaFileUploadHandler.observeCurrentUploadErrors(REMOTE_PRODUCT_ID).first()
            assertThat(errors).isEmpty()
            assertThat(otherErrors.map { it.target }).containsExactly(otherTarget)
        }

    @Test
    fun `given the merchant switched stores, when an upload fails, then read the product from its own store`() =
        testBlocking {
            val site = SiteModel().apply { id = LOCAL_SITE_ID }
            whenever(siteStore.getSiteByLocalId(LOCAL_SITE_ID)).thenReturn(site)
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))
            lenient().doReturn(OTHER_LOCAL_SITE_ID).whenever(selectedSite).getSelectedSiteId()

            eventsFlow.tryEmit(Event.MediaUploadEvent.FetchFailed(TARGET, TEST_URI))

            verify(productDetailRepository).getProduct(site, REMOTE_PRODUCT_ID)
        }

    @Test
    fun `given there is no external observer, when uploads finish, then start product update`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val mediaModel = MediaTestUtils.createRemoteTestMedia()
            .fileName("test")
            .url("url")
            .uploadDate(DateTimeUtils.iso8601FromDate(Date()))
            .postId(REMOTE_PRODUCT_ID)
            .build()
        eventsFlow.tryEmit(
            Event.MediaUploadEvent.UploadSucceeded(
                TARGET,
                TEST_URI,
                mediaModel
            )
        )
        eventsFlow.tryEmit(Event.ProductUploadsCompleted(TARGET))
        verify(productImagesUploadWorker).enqueueWork(Work.UpdateProduct(TARGET, listOf(mediaModel)))
    }

    @Test
    fun `given there is no external observer, when multiple uploads finish, then start product update`() =
        testBlocking {
            val testUri2 = "file:///test2"
            mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI, testUri2))

            val mediaModel = MediaTestUtils.createRemoteTestMedia()
                .fileName("test")
                .url("url")
                .uploadDate(DateTimeUtils.iso8601FromDate(Date()))
                .postId(REMOTE_PRODUCT_ID)
                .build()
            eventsFlow.tryEmit(
                Event.MediaUploadEvent.UploadSucceeded(
                    TARGET,
                    TEST_URI,
                    mediaModel
                )
            )
            eventsFlow.tryEmit(
                Event.MediaUploadEvent.UploadSucceeded(
                    TARGET,
                    testUri2,
                    mediaModel
                )
            )
            eventsFlow.tryEmit(Event.ProductUploadsCompleted(TARGET))

            verify(productImagesUploadWorker)
                .enqueueWork(Work.UpdateProduct(TARGET, listOf(mediaModel, mediaModel)))
        }

    @Test
    fun `given there is external observer, when an upload fails, then skip handler's notification`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val job = launch { mediaFileUploadHandler.observeSuccessfulUploads(REMOTE_PRODUCT_ID).collect() }

        val mediaModel = MediaTestUtils.createRemoteTestMedia()
            .postId(REMOTE_PRODUCT_ID)
            .build()

        eventsFlow.tryEmit(
            Event.MediaUploadEvent.UploadFailed(
                TARGET,
                TEST_URI,
                MediaFilesRepository.MediaUploadException(
                    media = mediaModel,
                    errorMessage = "error",
                    errorType = MediaErrorType.GENERIC_ERROR
                )
            )
        )

        verify(notificationHandler, never()).postUploadFailureNotification(any(), any())

        job.cancel()
    }

    @Test
    fun `given there is no external observer, when an upload fails, then show notification`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(REMOTE_PRODUCT_ID, listOf(TEST_URI))

        val mediaModel = MediaTestUtils.createRemoteTestMedia()
            .postId(REMOTE_PRODUCT_ID)
            .build()
        eventsFlow.tryEmit(
            Event.MediaUploadEvent.UploadFailed(
                TARGET,
                TEST_URI,
                MediaFilesRepository.MediaUploadException(
                    media = mediaModel,
                    errorMessage = "error",
                    errorType = MediaErrorType.GENERIC_ERROR
                )
            )
        )

        val errorData = ProductImageUploadData(
            target = TARGET,
            localUri = TEST_URI,
            uploadStatus = UploadStatus.Failed(
                media = mediaModel,
                mediaErrorMessage = "error",
                mediaErrorType = MediaErrorType.GENERIC_ERROR
            )
        )

        verify(notificationHandler).postUploadFailureNotification(anyOrNull(), eq(listOf(errorData)))
    }

    @Test
    fun `when uploads complete in two stores, then only notify about the selected store's product`() = testBlocking {
        val otherTarget = ProductUploadTarget(OTHER_LOCAL_SITE_ID, REMOTE_PRODUCT_ID + 1)

        val changedProducts = mediaFileUploadHandler.observeProductImageChanges().runAndCaptureValues {
            eventsFlow.tryEmit(Event.ProductUploadsCompleted(otherTarget))
            eventsFlow.tryEmit(Event.ProductUploadsCompleted(TARGET))
        }

        assertThat(changedProducts).containsExactly(REMOTE_PRODUCT_ID)
    }

    @Test
    fun `when assigning uploads to created product, then update the id for the successful ones`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(ProductDetailViewModel.DEFAULT_ADD_NEW_PRODUCT_ID, listOf(TEST_URI))
        val mediaModel = MediaTestUtils.createRemoteTestMedia()
            .fileName("test")
            .url("url")
            .uploadDate(DateTimeUtils.iso8601FromDate(Date()))
            .build()
        eventsFlow.tryEmit(
            Event.MediaUploadEvent.UploadSucceeded(
                ProductUploadTarget(LOCAL_SITE_ID, ProductDetailViewModel.DEFAULT_ADD_NEW_PRODUCT_ID),
                TEST_URI,
                mediaModel
            )
        )

        mediaFileUploadHandler.assignUploadsToCreatedProduct(REMOTE_PRODUCT_ID)

        val uploadedMedia = mediaFileUploadHandler.observeSuccessfulUploads(REMOTE_PRODUCT_ID).first()
        assertThat(uploadedMedia).isEqualTo(mediaModel)
    }

    @Test
    fun `when assigning uploads to created product, then cancel and reschedule ongoing ones`() = testBlocking {
        mediaFileUploadHandler.enqueueUpload(ProductDetailViewModel.DEFAULT_ADD_NEW_PRODUCT_ID, listOf(TEST_URI))

        mediaFileUploadHandler.assignUploadsToCreatedProduct(REMOTE_PRODUCT_ID)

        verify(productImagesUploadWorker)
            .cancelUpload(ProductUploadTarget(LOCAL_SITE_ID, ProductDetailViewModel.DEFAULT_ADD_NEW_PRODUCT_ID))
        verify(productImagesUploadWorker).enqueueWork(Work.FetchMedia(TARGET, TEST_URI))
        val currentUploads = mediaFileUploadHandler.observeCurrentUploads(REMOTE_PRODUCT_ID).first()
        assertThat(currentUploads).isEqualTo(listOf(TEST_URI))
    }
}
