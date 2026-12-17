package com.woocommerce.android.ui.common.webview

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewViewModel.UrlComparisonMode.EQUALITY
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewViewModel.UrlComparisonMode.PARTIAL
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewViewModel.UrlComparisonMode.STARTS_WITH
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ExitWithResult
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import org.wordpress.android.fluxc.network.UserAgent
import javax.inject.Inject

@HiltViewModel
class AuthenticatedWebViewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    val webViewAuthenticator: WebViewAuthenticator,
    val userAgent: UserAgent,
    private val analyticsTracker: AnalyticsTrackerWrapper,
) : ScopedViewModel(savedStateHandle) {
    private val navArgs: AuthenticatedWebViewFragmentArgs by savedStateHandle.navArgs()
    private var isExiting = false

    val viewState = navArgs.let {
        ViewState(
            urlToLoad = it.urlToLoad,
            title = it.title,
            displayMode = it.displayMode,
            captureBackButton = it.captureBackButton,
            clearCache = it.clearCache,
            storeUrlToShare = it.storeUrlToShare,
        )
    }

    fun onUrlLoaded(url: String) {
        fun String.matchesUrl(url: String) = when (navArgs.urlComparisonMode) {
            PARTIAL -> url.contains(this, ignoreCase = true)
            EQUALITY -> equals(url, ignoreCase = true)
            STARTS_WITH -> url.startsWith(this, ignoreCase = true)
        }

        if (navArgs.urlsToTriggerExit?.any { it.matchesUrl(url) } == true && !isExiting) {
            isExiting = true
            triggerEvent(ExitWithResult(Unit))
        }
    }

    fun onClose() {
        triggerEvent(Exit)
    }

    fun onShareStoreClicked() {
        val storeUrl = viewState.storeUrlToShare ?: return
        analyticsTracker.track(AnalyticsEvent.VIEW_STORE_SHARE_BUTTON_TAPPED)
        triggerEvent(ShareStore(storeUrl))
    }

    data class ViewState(
        val urlToLoad: String,
        val title: String?,
        val displayMode: DisplayMode,
        val captureBackButton: Boolean,
        val clearCache: Boolean = false,
        val storeUrlToShare: String? = null,
    )

    data class ShareStore(val storeUrl: String) : MultiLiveEvent.Event()

    enum class UrlComparisonMode {
        PARTIAL, EQUALITY, STARTS_WITH
    }

    enum class DisplayMode {
        REGULAR, MODAL, TASK
    }
}
