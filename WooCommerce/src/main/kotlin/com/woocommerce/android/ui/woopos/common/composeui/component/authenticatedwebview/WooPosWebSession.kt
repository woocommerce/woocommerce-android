package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import kotlinx.coroutines.flow.map

@Composable
internal fun WithWooPosWebSession(
    session: WooPosAccessSession?,
    content: @Composable (protected: Boolean, canAuthenticate: () -> Boolean, isCurrent: () -> Boolean) -> Unit,
) {
    if (session == null) {
        content(false, { true }, { true })
        return
    }

    val scopes = remember(session) { session.approvalScopeChanges.map { session.webScope() } }
    val scope by scopes.collectAsState(initial = session.webScope())
    val expected = scope
    if (expected == WooPosWebScope.Blocked || expected != session.webScope()) return

    key(session, expected) {
        val isCurrent = { expected == session.webScope() }
        val canAuthenticate = remember(session, expected) { session.webAuthenticationGuard() }
        content(expected is WooPosWebScope.Protected, canAuthenticate, isCurrent)
    }
}

internal fun WooPosAccessSession.webScope(): WooPosWebScope =
    if (!isEnabled && canReuseAppWebAuthentication()) {
        WooPosWebScope.Unprotected
    } else {
        approvalScope()?.let { WooPosWebScope.Protected(it) } ?: WooPosWebScope.Blocked
    }

internal sealed interface WooPosWebScope {
    data object Blocked : WooPosWebScope
    data object Unprotected : WooPosWebScope
    data class Protected(val operator: WooPosAccessSession.ApprovalScope) : WooPosWebScope
}
