package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import androidx.lifecycle.ViewModel
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import dagger.hilt.android.lifecycle.HiltViewModel
import org.wordpress.android.fluxc.network.UserAgent
import javax.inject.Inject

@HiltViewModel
class WooPosAuthenticatedWebViewViewModel @Inject constructor(
    val webViewAuthenticator: WebViewAuthenticator,
    val userAgent: UserAgent,
    private val accessSession: WooPosAccessSession,
) : ViewModel() {
    val requiresFreshSignIn: Boolean get() = accessSession.isEnabled
}
