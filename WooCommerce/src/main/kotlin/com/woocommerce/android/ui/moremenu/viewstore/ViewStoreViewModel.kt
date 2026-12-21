package com.woocommerce.android.ui.moremenu.viewstore

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.extensions.getSelectedSiteName
import com.woocommerce.android.extensions.isSitePublic
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ViewStoreViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    selectedSite: SelectedSite,
    private val analyticsTracker: AnalyticsTrackerWrapper,
) : ScopedViewModel(savedStateHandle) {
    val viewState = selectedSite.get().let { site ->
        ViewState(
            storeUrl = site.url,
            title = site.getSelectedSiteName(),
            isShareVisible = site.isSitePublic,
        )
    }

    fun onShareClicked() {
        analyticsTracker.track(AnalyticsEvent.VIEW_STORE_SHARE_BUTTON_TAPPED)
        triggerEvent(ShareStoreUrl(viewState.storeUrl))
    }

    fun onClose() {
        triggerEvent(Exit)
    }

    data class ViewState(
        val storeUrl: String,
        val title: String,
        val isShareVisible: Boolean,
    )

    data class ShareStoreUrl(val url: String) : MultiLiveEvent.Event()
}
