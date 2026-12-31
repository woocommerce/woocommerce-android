package com.woocommerce.android.media

import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.annotations.action.Action
import org.wordpress.android.fluxc.media.MediaTestUtils
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.MediaStore.UploadMediaPayload

@OptIn(ExperimentalCoroutinesApi::class)
class MediaFilesRepositoryTest : BaseUnitTest() {
    private val dispatcher: Dispatcher = mock()
    private val sut = MediaFilesRepository(
        dispatcher = dispatcher,
        context = mock(),
        selectedSite = mock(),
        mediaStore = mock(),
        dispatchers = coroutinesTestRule.testDispatchers,
        resourceProvider = mock(),
        mediaPickerUtils = mock()
    )

    @Test
    fun `given a store is passed, when uploading media, then upload it to that store`() = testBlocking {
        val site = SiteModel().apply { id = 2 }

        val job = launch { sut.uploadMedia(MediaTestUtils.createRemoteTestMedia().build(), site).collect() }

        val action = argumentCaptor<Action<*>>()
        verify(dispatcher).dispatch(action.capture())
        assertThat((action.firstValue.payload as UploadMediaPayload).site).isEqualTo(site)
        job.cancel()
    }
}
