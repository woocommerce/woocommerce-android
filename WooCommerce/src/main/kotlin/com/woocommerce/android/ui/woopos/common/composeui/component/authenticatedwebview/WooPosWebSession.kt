package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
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
        if (!session.canOpenStorePages()) {
            WooPosTheme {
                WooPosErrorScreen(
                    modifier = modifier,
                    icon = ImageVector.vectorResource(R.drawable.ic_lock),
                    iconContentDescription = null,
                    message = stringResource(R.string.woopos_web_admin_required_title),
                    reason = stringResource(R.string.woopos_web_admin_required_message),
                    iconSize = WooPosStatusIconSize.Pane.value,
                )
            }
        } else {
            WCWebView(
                url = url,
                userAgent = userAgent,
                modifier = modifier,
                onUrlLoaded = { if (expected == session.webScope()) onUrlLoaded(it) },
                captureBackPresses = captureBackPresses,
                disablePopups = protected,
                authenticator = authenticator,
                onRelease = { if (protected) it.destroy() },
            )
        }
    }
}

internal fun WooPosAccessSession.webScope(): WooPosWebScope =
    if (!isEnabled && allows(WooPosCapability.MANAGE_STORE_SETTINGS)) {
        WooPosWebScope.Unprotected
    } else {
        approvalScope()?.let { WooPosWebScope.Protected(it) } ?: WooPosWebScope.Blocked
    }

internal fun WooPosAccessSession.canOpenStorePages(): Boolean = when (webScope()) {
    WooPosWebScope.Unprotected -> true
    is WooPosWebScope.Protected -> allows(WooPosCapability.MANAGE_STORE_SETTINGS)
    WooPosWebScope.Blocked -> false
}

internal sealed interface WooPosWebScope {
    data object Blocked : WooPosWebScope
    data object Unprotected : WooPosWebScope
    data class Protected(val operator: WooPosAccessSession.ApprovalScope) : WooPosWebScope
}
