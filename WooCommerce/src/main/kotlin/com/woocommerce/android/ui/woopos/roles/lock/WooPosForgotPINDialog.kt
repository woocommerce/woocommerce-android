package com.woocommerce.android.ui.woopos.roles.lock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINRecoveryActions

@Composable
internal fun WooPosForgotPINDialog(
    state: WooPosForgotPINState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
) {
    val isSigningOut = state == WooPosForgotPINState.SIGNING_OUT
    val onCancel = { onUIEvent(WooPosLockScreenUIEvent.ForgotPINCancelled) }
    WooPosDialogWrapper(
        isVisible = state != WooPosForgotPINState.HIDDEN,
        dialogBackgroundContentDescription = stringResource(R.string.woopos_roles_dialog_background),
        header = WooPosModalHeader.Close(
            WooPosModalHeader.Action(onClick = onCancel, enabled = !isSigningOut),
            title = null,
        ),
        onDismissRequest = onCancel,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(R.string.woopos_forgot_pin_reset_pins_title),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
            WooPosText(
                text = stringResource(R.string.woopos_forgot_pin_reset_pins_message),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (state == WooPosForgotPINState.FAILED) {
                Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
                WooPosText(
                    text = stringResource(R.string.woopos_forgot_pin_log_out_failed),
                    style = WooPosTypography.BodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
            WooPosPINRecoveryActions(
                primary = { modifier ->
                    WooPosButton(
                        text = stringResource(R.string.woopos_forgot_pin_reset_pins_action),
                        state = if (isSigningOut) WooPosButtonState.LOADING else WooPosButtonState.ENABLED,
                        onClick = { onUIEvent(WooPosLockScreenUIEvent.SignOutConfirmed) },
                        modifier = modifier,
                    )
                },
                secondary = { modifier ->
                    WooPosOutlinedButton(
                        text = stringResource(R.string.cancel),
                        state = if (isSigningOut) WooPosButtonState.DISABLED else WooPosButtonState.ENABLED,
                        onClick = onCancel,
                        modifier = modifier,
                    )
                },
            )
        }
    }
}

@WooPosPreview
@Composable
fun WooPosForgotPINDialogPreview() {
    WooPosTheme {
        WooPosForgotPINDialog(state = WooPosForgotPINState.CONFIRMING, onUIEvent = {})
    }
}

@WooPosPreview
@Composable
fun WooPosForgotPINDialogFailedPreview() {
    WooPosTheme {
        WooPosForgotPINDialog(state = WooPosForgotPINState.FAILED, onUIEvent = {})
    }
}
