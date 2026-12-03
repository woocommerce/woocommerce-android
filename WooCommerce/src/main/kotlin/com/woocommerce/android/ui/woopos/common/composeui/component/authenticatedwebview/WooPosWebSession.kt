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
    if (scope == WooPosWebScope.Blocked) return

    key(session, scope) {
        val expected = scope
        val isCurrent = { expected == session.webScope() }
        if (!isCurrent()) return@key
        val canAuthenticate = remember(session, expected) { session.webAuthenticationGuard() }
        content(scope is WooPosWebScope.Protected, canAuthenticate, isCurrent)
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
