package com.woocommerce.android.ui.common.webview

import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewViewModel.ShareStore
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.wordpress.android.fluxc.network.UserAgent

@OptIn(ExperimentalCoroutinesApi::class)
class AuthenticatedWebViewViewModelTest : BaseUnitTest() {
    private val webViewAuthenticator: WebViewAuthenticator = mock()
    private val userAgent: UserAgent = mock()
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()

    private lateinit var viewModel: AuthenticatedWebViewViewModel

    private fun setup(storeUrlToShare: String? = STORE_URL) {
        viewModel = AuthenticatedWebViewViewModel(
            savedStateHandle = AuthenticatedWebViewFragmentArgs(
                urlToLoad = URL_TO_LOAD,
                storeUrlToShare = storeUrlToShare,
            ).toSavedStateHandle(),
            webViewAuthenticator = webViewAuthenticator,
            userAgent = userAgent,
            analyticsTracker = analyticsTracker,
        )
    }

    @Test
    fun `given no store url to share, when view model is created, then view state has no store url to share`() {
        // WHEN
        setup(storeUrlToShare = null)

        // THEN
        assertThat(viewModel.viewState.storeUrlToShare).isNull()
    }

    @Test
    fun `given a store url to share, when view model is created, then view state has the store url to share`() {
        // WHEN
        setup()

        // THEN
        assertThat(viewModel.viewState.storeUrlToShare).isEqualTo(STORE_URL)
    }

    @Test
    fun `given a store url to share, when onShareStoreClicked, then share button tapped event is tracked once`() {
        // GIVEN
        setup()

        // WHEN
        viewModel.onShareStoreClicked()

        // THEN
        verify(analyticsTracker, times(1)).track(AnalyticsEvent.VIEW_STORE_SHARE_BUTTON_TAPPED)
    }

    @Test
    fun `given a store url to share, when onShareStoreClicked, then ShareStore event is triggered with the url`() {
        // GIVEN
        setup()

        // WHEN
        val events = viewModel.event.runAndCaptureValues {
            viewModel.onShareStoreClicked()
        }

        // THEN
        assertThat(events.last()).isEqualTo(ShareStore(STORE_URL))
    }

    @Test
    fun `given no store url to share, when onShareStoreClicked, then nothing is tracked or triggered`() {
        // GIVEN
        setup(storeUrlToShare = null)

        // WHEN
        val events = viewModel.event.runAndCaptureValues {
            viewModel.onShareStoreClicked()
        }

        // THEN
        verify(analyticsTracker, never()).track(any(), any<Map<String, *>>())
        assertThat(events).isEmpty()
    }

    private companion object {
        const val URL_TO_LOAD = "https://example.com/shop"
        const val STORE_URL = "https://example.com"
    }
}
