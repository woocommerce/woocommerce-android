package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import kotlinx.coroutines.flow.map
import org.wordpress.android.fluxc.network.UserAgent

@Composable
internal fun WooPosSessionWebView(
    url: String,
    userAgent: UserAgent,
    authenticator: WebViewAuthenticator,
    session: WooPosAccessSession,
    modifier: Modifier = Modifier,
    captureBackPresses: Boolean = true,
    onUrlLoaded: (String) -> Unit = {},
) {
    val scopes = remember(session) { session.approvalScopeChanges.map { session.webScope() } }
    val scope by scopes.collectAsState(initial = session.webScope())
    val expected = scope
    if (expected == WooPosWebScope.Blocked || expected != session.webScope()) return

    key(session, expected) {
        val protected = expected is WooPosWebScope.Protected
        val canAuthenticate = remember(session, expected) { session.webAuthenticationGuard() }
        val onCurrentUrlLoaded: (String) -> Unit = { if (expected == session.webScope()) onUrlLoaded(it) }
        if (protected && !canAuthenticate()) {
            WooPosTheme {
                WooPosIsolatedWebView(url, userAgent, modifier, captureBackPresses, onCurrentUrlLoaded)
            }
        } else {
            WCWebView(
                url = url,
                userAgent = userAgent,
                modifier = modifier,
                onUrlLoaded = onCurrentUrlLoaded,
                captureBackPresses = captureBackPresses,
                disablePopups = protected,
                authenticator = authenticator,
                canAuthenticate = canAuthenticate,
                onRelease = { if (protected) it.destroy() },
            )
        }
    }
}

internal fun WooPosAccessSession.webScope(): WooPosWebScope =
    if (!isEnabled && canReuseAppWebAuthentication()) {
        WooPosWebScope.Unprotected
    } else {
        approvalScope()?.let { WooPosWebScope.Protected(it) } ?: WooPosWebScope.Blocked
    }

internal fun WooPosAccessSession.canReuseAppWebAuthentication(): Boolean =
    allows(WooPosCapability.MANAGE_STORE_SETTINGS)

internal fun WooPosAccessSession.webAuthenticationGuard(): () -> Boolean {
    if (!isEnabled) return { !isEnabled && canReuseAppWebAuthentication() }
    val scope = approvalScope()
    return { scope != null && allows(WooPosCapability.MANAGE_STORE_SETTINGS, scope) }
}

internal sealed interface WooPosWebScope {
    data object Blocked : WooPosWebScope
    data object Unprotected : WooPosWebScope
    data class Protected(val operator: WooPosAccessSession.ApprovalScope) : WooPosWebScope
}
