package com.woocommerce.android.ui.woopos.roles.forgotpin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
fun WooPosPINResetReminderDialog(
    isVisible: Boolean,
    onShown: () -> Unit,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    WooPosDialogWrapper(
        isVisible = isVisible,
        dialogBackgroundContentDescription = stringResource(R.string.woopos_roles_dialog_background),
        header = WooPosModalHeader.Close(WooPosModalHeader.Action(onDismissRequest), title = null),
        onDismissRequest = onDismissRequest,
    ) {
        LaunchedEffect(isVisible) { if (isVisible) onShown() }
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(R.string.woopos_pin_reset_reminder_access_control_title),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
            WooPosText(
                text = stringResource(R.string.woopos_pin_reset_reminder_access_control_message),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
            WooPosPINRecoveryActions(
                primary = { modifier ->
                    WooPosButton(
                        text = stringResource(R.string.woopos_pin_reset_reminder_access_control_action),
                        onClick = onConfirm,
                        modifier = modifier,
                    )
                },
                secondary = { modifier ->
                    WooPosOutlinedButton(
                        text = stringResource(R.string.woopos_pin_reset_reminder_later),
                        onClick = onDismissRequest,
                        modifier = modifier,
                    )
                },
            )
        }
    }
}

@WooPosPreview
@Composable
fun WooPosPINResetReminderDialogPreview() {
    WooPosTheme {
        WooPosPINResetReminderDialog(isVisible = true, onShown = {}, onDismissRequest = {}, onConfirm = {})
    }
}
