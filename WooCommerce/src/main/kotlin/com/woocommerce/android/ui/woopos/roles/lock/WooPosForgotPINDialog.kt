package com.woocommerce.android.ui.woopos.roles.lock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
internal fun WooPosForgotPINDialog(
    state: WooPosForgotPINState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
) {
    val isSigningOut = state == WooPosForgotPINState.SIGNING_OUT
    WooPosDialogWrapper(
        isVisible = state != WooPosForgotPINState.HIDDEN,
        dialogBackgroundContentDescription = stringResource(R.string.woopos_roles_dialog_background),
        onDismissRequest = { onUIEvent(WooPosLockScreenUIEvent.ForgotPINCancelled) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(R.string.woopos_forgot_pin_title),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
            WooPosText(
                text = stringResource(R.string.woopos_forgot_pin_message),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (state == WooPosForgotPINState.FAILED) {
                Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
                WooPosText(
                    text = stringResource(R.string.woopos_forgot_pin_sign_out_failed),
                    style = WooPosTypography.BodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))
            WooPosButton(
                text = stringResource(R.string.woopos_forgot_pin_sign_out),
                state = if (isSigningOut) WooPosButtonState.LOADING else WooPosButtonState.ENABLED,
                onClick = { onUIEvent(WooPosLockScreenUIEvent.SignOutConfirmed) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                state = if (isSigningOut) WooPosButtonState.DISABLED else WooPosButtonState.ENABLED,
                onClick = { onUIEvent(WooPosLockScreenUIEvent.ForgotPINCancelled) },
                modifier = Modifier.fillMaxWidth(),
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
