package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import androidx.lifecycle.ViewModel
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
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
    val sessionState = accessSession.state
    fun webAuthenticationGuard(): () -> Boolean = accessSession.webAuthenticationGuard()
}

internal fun WooPosAccessSession.canReuseAppWebAuthentication(): Boolean =
    allows(WooPosCapability.MANAGE_STORE_SETTINGS)

internal fun WooPosAccessSession.webAuthenticationGuard(): () -> Boolean {
    if (!isEnabled) return { !isEnabled && canReuseAppWebAuthentication() }
    val scope = approvalScope()
    return { scope != null && scope == approvalScope() && canReuseAppWebAuthentication() }
}
