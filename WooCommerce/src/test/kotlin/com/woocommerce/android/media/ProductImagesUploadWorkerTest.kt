package com.woocommerce.android.media

import com.woocommerce.android.media.MediaFilesRepository.MediaUploadException
import com.woocommerce.android.media.MediaFilesRepository.UploadResult
import com.woocommerce.android.media.MediaFilesRepository.UploadResult.UploadProgress
import com.woocommerce.android.media.MediaFilesRepository.UploadResult.UploadSuccess
import com.woocommerce.android.media.ProductImagesUploadWorker.Companion.DURATION_BEFORE_STOPPING_SERVICE
import com.woocommerce.android.media.ProductImagesUploadWorker.Event
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.MediaUploadEvent.FetchSucceeded
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.MediaUploadEvent.UploadFailed
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.MediaUploadEvent.UploadSucceeded
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.ProductUpdateEvent.ProductUpdateFailed
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.ProductUpdateEvent.ProductUpdateSucceeded
import com.woocommerce.android.media.ProductImagesUploadWorker.Event.ProductUploadsCompleted
import com.woocommerce.android.media.ProductImagesUploadWorker.Work
import com.woocommerce.android.model.ProductAggregate
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.ui.products.ProductTestUtils
import com.woocommerce.android.ui.products.details.ProductDetailRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.media.MediaTestUtils
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.MediaStore.MediaErrorType.GENERIC_ERROR
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.util.DateTimeUtils
import java.util.Date

@ExperimentalCoroutinesApi
class ProductImagesUploadWorkerTest : BaseUnitTest() {
    companion object {
        private const val REMOTE_PRODUCT_ID = 1L
        private const val LOCAL_SITE_ID_A = 1
        private const val LOCAL_SITE_ID_B = 2
        private val TARGET = ProductUploadTarget(LOCAL_SITE_ID_A, REMOTE_PRODUCT_ID)
        private val TARGET_IN_STORE_B = ProductUploadTarget(LOCAL_SITE_ID_B, REMOTE_PRODUCT_ID)
        private const val TEST_URI = "test"
        private val FETCHED_MEDIA = MediaTestUtils.createRemoteTestMedia().build()
        private val UPLOADED_MEDIA = MediaTestUtils.createRemoteTestMedia()
            .fileName("")
            .url("")
            .uploadDate(DateTimeUtils.iso8601FromDate(Date()))
            .build()
    }

    private val siteA = SiteModel().apply { id = LOCAL_SITE_ID_A }
    private val siteB = SiteModel().apply { id = LOCAL_SITE_ID_B }
    private val notificationHandler: ProductImagesNotificationHandler = mock()
    private val productImagesServiceWrapper: ProductImagesServiceWrapper = mock()
    private lateinit var worker: ProductImagesUploadWorker
    private val mediaFilesRepository: MediaFilesRepository = mock {
        on { getLocalMedia(TEST_URI, siteA) } doReturn FETCHED_MEDIA
        on { uploadMedia(any(), any(), any()) } doReturn flowOf(UploadResult.UploadSuccess(UPLOADED_MEDIA))
    }
    private val productDetailRepository: ProductDetailRepository = mock()
    private val siteStore: SiteStore = mock {
        on { getSiteByLocalId(LOCAL_SITE_ID_A) } doReturn siteA
    }

    @Before
    fun setup() {
        worker = ProductImagesUploadWorker(
            mediaFilesRepository = mediaFilesRepository,
            productDetailRepository = productDetailRepository,
            productImagesServiceWrapper = productImagesServiceWrapper,
            notificationHandler = notificationHandler,
            siteStore = siteStore,
            appCoroutineScope = TestScope(coroutinesTestRule.testDispatcher)
        )
    }

    @Test
    fun `when there is pending work, then start service`() = testBlocking {
        worker.enqueueWork(Work.FetchMedia(TARGET, TEST_URI))

        verify(productImagesServiceWrapper).startService()
    }

    @Test
    fun `when there is no pending work, then stop service`() = testBlocking {
        worker.enqueueWork(Work.FetchMedia(TARGET, TEST_URI))

        advanceUntilIdle()
        verify(productImagesServiceWrapper).stopService()
    }

    @Test
    fun `when work is added before time expiration, then don't stop service`() = testBlocking {
        worker.enqueueWork(Work.FetchMedia(TARGET, TEST_URI))

        advanceTimeBy(DURATION_BEFORE_STOPPING_SERVICE / 2)

        // Enqueue more work
        worker.enqueueWork(Work.FetchMedia(TARGET, "test uri 2"))

        advanceTimeBy(DURATION_BEFORE_STOPPING_SERVICE / 2)

        verify(productImagesServiceWrapper, never()).stopService()
    }

    @Test
    fun `when fetch media work is enqueued, then handle it`() = testBlocking {
        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }
        worker.enqueueWork(Work.FetchMedia(TARGET, TEST_URI))

        verify(mediaFilesRepository).getLocalMedia(TEST_URI, siteA)
        assertThat(eventsList[0]).isEqualTo(FetchSucceeded(TARGET, TEST_URI, FETCHED_MEDIA))
        job.cancel()
    }

    @Test
    fun `when media upload is requested, then handle it`() = testBlocking {
        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }
        worker.enqueueWork(
            Work.UploadMedia(TARGET, TEST_URI, MediaTestUtils.createRemoteTestMedia().build())
        )

        advanceUntilIdle()
        verify(mediaFilesRepository).uploadMedia(any(), eq(siteA), any())
        assertThat(eventsList[0]).isEqualTo(UploadSucceeded(TARGET, TEST_URI, UPLOADED_MEDIA))
        job.cancel()
    }

    @Test
    fun `when media upload progress changes, then update notification`() = testBlocking {
        whenever(mediaFilesRepository.uploadMedia(any(), any(), any()))
            .thenReturn(flowOf(UploadProgress(0.5f), UploadSuccess(MediaTestUtils.createRemoteTestMedia().build())))

        worker.enqueueWork(
            Work.UploadMedia(TARGET, TEST_URI, MediaTestUtils.createRemoteTestMedia().build())
        )
        advanceUntilIdle()

        verify(notificationHandler).setProgress(0.5f)
    }

    @Test
    fun `when media upload fails for an image, then send an event`() = testBlocking {
        val error = MediaUploadException(
            errorType = GENERIC_ERROR,
            errorMessage = ""
        )
        whenever(mediaFilesRepository.uploadMedia(any(), any(), any()))
            .thenReturn(flowOf(UploadResult.UploadFailure(error)))

        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }
        worker.enqueueWork(
            Work.UploadMedia(TARGET, TEST_URI, MediaTestUtils.createRemoteTestMedia().build())
        )

        advanceUntilIdle()
        assertThat(eventsList).contains(UploadFailed(TARGET, TEST_URI, error))
        job.cancel()
    }

    @Test
    fun `when media upload finishes for a product, then send an event`() = testBlocking {
        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }
        worker.enqueueWork(
            Work.UploadMedia(TARGET, TEST_URI, MediaTestUtils.createRemoteTestMedia().build())
        )

        advanceUntilIdle()
        assertThat(eventsList).contains(ProductUploadsCompleted(TARGET))
        job.cancel()
    }

    @Test
    fun `when update product is requested, then fetch product`() = testBlocking {
        val product = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID)
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(product)

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        verify(productDetailRepository).fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)
    }

    @Test
    fun `when fetching product fails, then retry three times`() = testBlocking {
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(null)

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        verify(productDetailRepository, times(ProductImagesUploadWorker.PRODUCT_UPDATE_RETRIES))
            .fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)
    }

    @Test
    fun `when fetching product fails, then send an event`() = testBlocking {
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(null)

        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        assertThat(eventsList.last()).isEqualTo(ProductUpdateFailed(TARGET, null))
        job.cancel()
    }

    @Test
    fun `when update product is requested, then update product`() = testBlocking {
        val product = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID)
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(product)

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        verify(productDetailRepository)
            .updateProduct(
                siteA,
                ProductAggregate(product.copy(images = product.images + UPLOADED_MEDIA.toAppModel()), null)
            )
    }

    @Test
    fun `when update product succeeds, then send an event`() = testBlocking {
        val product = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID)
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(product)
        whenever(productDetailRepository.updateProduct(eq(siteA), any<ProductAggregate>())).thenReturn(Pair(true, null))

        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        assertThat(eventsList.last()).isEqualTo(ProductUpdateSucceeded(TARGET, product, 1))
        job.cancel()
    }

    @Test
    fun `when update product fails, then retry three times`() = testBlocking {
        val product = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID)
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(product)
        whenever(productDetailRepository.updateProduct(eq(siteA), any<ProductAggregate>()))
            .thenReturn(Pair(false, null))

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        val updatedProduct = product.copy(images = product.images + UPLOADED_MEDIA.toAppModel())
        verify(productDetailRepository, times(ProductImagesUploadWorker.PRODUCT_UPDATE_RETRIES))
            .updateProduct(siteA, ProductAggregate(updatedProduct, null))
    }

    @Test
    fun `when update product fails, then send an event`() = testBlocking {
        val product = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID)
        whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(product)
        whenever(productDetailRepository.updateProduct(eq(siteA), any<ProductAggregate>()))
            .thenReturn(Pair(false, null))

        val eventsList = mutableListOf<Event>()
        val job = launch {
            worker.events.toList(eventsList)
        }

        worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))

        assertThat(eventsList.last()).isEqualTo(ProductUpdateFailed(TARGET, product))
        job.cancel()
    }

    @Test
    fun `given two stores have the same product ID, when updating both products, then update each in its own store`() =
        testBlocking {
            val productA = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID).copy(name = "A")
            val productB = ProductTestUtils.generateProduct(REMOTE_PRODUCT_ID).copy(name = "B")
            whenever(siteStore.getSiteByLocalId(LOCAL_SITE_ID_B)).thenReturn(siteB)
            whenever(productDetailRepository.fetchAndGetProduct(siteA, REMOTE_PRODUCT_ID)).thenReturn(productA)
            whenever(productDetailRepository.fetchAndGetProduct(siteB, REMOTE_PRODUCT_ID)).thenReturn(productB)
            whenever(productDetailRepository.updateProduct(any(), any<ProductAggregate>())).thenReturn(Pair(true, null))

            worker.enqueueWork(Work.UpdateProduct(TARGET, listOf(UPLOADED_MEDIA)))
            worker.enqueueWork(Work.UpdateProduct(TARGET_IN_STORE_B, listOf(UPLOADED_MEDIA)))
            advanceUntilIdle()

            val image = UPLOADED_MEDIA.toAppModel()
            verify(productDetailRepository)
                .updateProduct(siteA, ProductAggregate(productA.copy(images = productA.images + image), null))
            verify(productDetailRepository)
                .updateProduct(siteB, ProductAggregate(productB.copy(images = productB.images + image), null))
        }

    @Test
    fun `given two stores have the same product ID, when cancelling one upload, then continue the other`() =
        testBlocking {
            whenever(siteStore.getSiteByLocalId(LOCAL_SITE_ID_B)).thenReturn(siteB)
            whenever(mediaFilesRepository.getLocalMedia(TEST_URI, siteB)).thenReturn(FETCHED_MEDIA)
            whenever(mediaFilesRepository.uploadMedia(any(), eq(siteA), any())).thenReturn(flow { awaitCancellation() })
            val eventsList = mutableListOf<Event>()
            val job = launch {
                worker.events.toList(eventsList)
            }
            listOf(TARGET, TARGET_IN_STORE_B).forEach {
                worker.enqueueWork(Work.FetchMedia(it, TEST_URI))
                worker.enqueueWork(Work.UploadMedia(it, TEST_URI, FETCHED_MEDIA))
            }

            worker.cancelUpload(TARGET)
            advanceUntilIdle()

            assertThat(eventsList).contains(UploadSucceeded(TARGET_IN_STORE_B, TEST_URI, UPLOADED_MEDIA))
            job.cancel()
        }

    @Test
    fun `given the store of a queued upload no longer exists, when the upload runs, then skip it`() = testBlocking {
        whenever(siteStore.getSiteByLocalId(LOCAL_SITE_ID_A)).thenReturn(null)

        worker.enqueueWork(Work.FetchMedia(TARGET, TEST_URI))
        advanceUntilIdle()

        verify(mediaFilesRepository, never()).getLocalMedia(any(), any())
        verify(productImagesServiceWrapper).stopService()
    }
}
