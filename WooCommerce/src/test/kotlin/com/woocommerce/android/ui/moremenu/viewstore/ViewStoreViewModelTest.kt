package com.woocommerce.android.ui.moremenu.viewstore

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.moremenu.viewstore.ViewStoreViewModel.ShareStoreUrl
import com.woocommerce.android.ui.moremenu.viewstore.ViewStoreViewModel.ViewState
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.SiteStore.SiteVisibility

@OptIn(ExperimentalCoroutinesApi::class)
class ViewStoreViewModelTest : BaseUnitTest() {
    private val site = SiteModel().apply {
        displayName = STORE_NAME
        url = STORE_URL
    }
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn site
    }
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()

    private lateinit var viewModel: ViewStoreViewModel

    private fun setup(prepareSite: SiteModel.() -> Unit = {}) {
        site.prepareSite()
        viewModel = ViewStoreViewModel(
            savedStateHandle = SavedStateHandle(),
            selectedSite = selectedSite,
            analyticsTracker = analyticsTracker,
        )
    }

    @Test
    fun `given a self-hosted site, when view model is created, then state has the store and shows share`() {
        // WHEN
        setup { setIsWPComAtomic(false) }

        // THEN
        assertThat(viewModel.viewState).isEqualTo(
            ViewState(storeUrl = STORE_URL, title = STORE_NAME, isShareVisible = true)
        )
    }

    @Test
    fun `given a public atomic site, when view model is created, then share is shown`() {
        // WHEN
        setup {
            setIsWPComAtomic(true)
            publishedStatus = SiteVisibility.PUBLIC.value()
        }

        // THEN
        assertThat(viewModel.viewState.isShareVisible).isTrue()
    }

    @Test
    fun `given a private atomic site, when view model is created, then share is hidden`() {
        // WHEN
        setup {
            setIsWPComAtomic(true)
            publishedStatus = SiteVisibility.PRIVATE.value()
        }

        // THEN
        assertThat(viewModel.viewState.isShareVisible).isFalse()
    }

    @Test
    fun `given a site without a display name, when view model is created, then title is the site name`() {
        // WHEN
        setup {
            displayName = ""
            name = "Site name"
        }

        // THEN
        assertThat(viewModel.viewState.title).isEqualTo("Site name")
    }

    @Test
    fun `when share is clicked, then share button tapped event is tracked once`() {
        // GIVEN
        setup()

        // WHEN
        viewModel.onShareClicked()

        // THEN
        verify(analyticsTracker).track(AnalyticsEvent.VIEW_STORE_SHARE_BUTTON_TAPPED)
    }

    @Test
    fun `when share is clicked, then share event is triggered with the store url`() {
        // GIVEN
        setup()

        // WHEN
        val events = viewModel.event.runAndCaptureValues {
            viewModel.onShareClicked()
        }

        // THEN
        assertThat(events.last()).isEqualTo(ShareStoreUrl(STORE_URL))
    }

    @Test
    fun `when screen is closed, then exit event is triggered`() {
        // GIVEN
        setup()

        // WHEN
        val events = viewModel.event.runAndCaptureValues {
            viewModel.onClose()
        }

        // THEN
        assertThat(events.last()).isEqualTo(Exit)
    }

    private companion object {
        const val STORE_NAME = "My store"
        const val STORE_URL = "https://example.com"
    }
}
