package com.woocommerce.android.ui.woopos.settings.details.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalViewModel
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.rememberIsAppPinned
import com.woocommerce.android.util.ChromeCustomTabUtils

@Composable
internal fun WooPosSettingsSecurityRoute(
    state: WooPosSettingsSecurityState,
    onShowPINEditor: (WooPosLocalRole, Boolean) -> Unit,
    onShowAppPinningGuide: () -> Unit,
    viewModel: WooPosSettingsSecurityViewModel = hiltViewModel(),
    approval: WooPosApprovalViewModel = hiltViewModel(key = SECURITY_APPROVAL_VIEW_MODEL_KEY),
    pinEditor: WooPosSettingsSecurityPINSetupViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val openEditor: (WooPosLocalRole, Boolean) -> Unit = { role, changingPIN ->
        pinEditor.start(role, changingPIN)
        onShowPINEditor(role, changingPIN)
    }
    LifecycleResumeEffect(viewModel) {
        val visit = viewModel.onSecurityOpened()
        onPauseOrDispose { visit.cancel() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { approval.dismiss() }
    DisposableEffect(approval) { onDispose { approval.dismiss() } }
    WooPosSettingsSecurityScreen(
        state = state,
        onLearnMore = {
            viewModel.onLearnMoreClicked()?.let { url ->
                ChromeCustomTabUtils.launchUrl(context, url, enableSlideAnimation = true)
            }
        },
        onSetUpPIN = { openEditor(it, false) },
        onChangePIN = { role ->
            val action = viewModel.approvalForPINChange(role)
            if (action != null) {
                approval.requestFreshApproval(action) {
                    openEditor(role, true)
                    true
                }
            } else {
                openEditor(role, true)
            }
        },
        onDeleteCashierPIN = viewModel::deleteCashierPIN,
        onBackgroundLockChanged = viewModel::updateBackgroundLock,
        onAfterSaleLockChanged = viewModel::updateAfterSaleLock,
        onInactivityTimeoutChanged = viewModel::updateInactivityTimeout,
        isAppPinned = state is WooPosSettingsSecurityState.Protected && rememberIsAppPinned(),
        onSetUpAppPinning = onShowAppPinningGuide,
        onProtectionTurnedOff = {
            approval.requestFreshApproval(WooPosApprovalAction.DisablePINProtection, viewModel::removeProtection)
        },
    )
}

internal const val SECURITY_APPROVAL_VIEW_MODEL_KEY = "security_approval"
