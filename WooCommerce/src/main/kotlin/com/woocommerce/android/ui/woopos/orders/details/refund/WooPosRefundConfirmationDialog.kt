package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WOO_POS_DIALOG_DURATION_MS
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeight
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalSize
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import kotlinx.coroutines.delay
import java.math.BigDecimal

@Composable
internal fun WooPosRefundConfirmationDialog(
    state: WooPosRefundState,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val current = state as? WooPosRefundState.Content
    val isVisible = state.isConfirmationVisible()
    val shown = remember { mutableStateOf(current) }
    if (isVisible || shown.value == null) shown.value = current
    val content = shown.value ?: return

    val isSubmitting = content.step == WooPosRefundState.Content.RefundStep.Processing
    val title = stringResource(R.string.woopos_orders_confirm_refund_title, content.formattedTotal)
    val guardedState by rememberTapGuardedButtonState(isVisible)

    WooPosDialogWrapper(
        isVisible = isVisible,
        dialogBackgroundContentDescription = if (isSubmitting) {
            title
        } else {
            stringResource(R.string.woopos_dialog_exit_confirmation_background_content_description)
        },
        size = WooPosModalSize.Medium,
        height = WooPosModalHeight.Hug,
        header = WooPosModalHeader.Title(title),
        onDismissRequest = onDismissRequest,
    ) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(isVisible) {
            if (isVisible) focusRequester.requestFocus()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .focusable()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosText(
                text = stringResource(
                    R.string.woopos_orders_confirm_refund_message,
                    content.formattedTotal,
                    content.paymentMethod
                ),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))
            WooPosButton(
                text = stringResource(R.string.woopos_orders_yes_proceed),
                onClick = onConfirm,
                state = if (isSubmitting) WooPosButtonState.LOADING else guardedState,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
            WooPosOutlinedButton(
                text = stringResource(R.string.cancel),
                onClick = onDismissRequest,
                state = if (isSubmitting) WooPosButtonState.DISABLED else guardedState,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun rememberTapGuardedButtonState(isDialogVisible: Boolean): State<WooPosButtonState> {
    val buttonState = remember { mutableStateOf<WooPosButtonState>(WooPosButtonState.DISABLED) }
    LaunchedEffect(isDialogVisible) {
        if (!isDialogVisible) return@LaunchedEffect
        buttonState.value = WooPosButtonState.DISABLED
        delay(WOO_POS_DIALOG_DURATION_MS.toLong())
        buttonState.value = WooPosButtonState.ENABLED
    }
    return buttonState
}

@WooPosPreview
@Composable
fun WooPosRefundConfirmationDialogPreview() {
    WooPosTheme {
        WooPosRefundConfirmationDialog(
            state = WooPosRefundState.Content(
                orderId = 123,
                orderNumber = "#123",
                currency = "USD",
                refundableItems = emptyList(),
                itemImageUrls = emptyMap(),
                selectedItemIds = emptySet(),
                allItemsSelected = true,
                itemsCount = 3,
                subtotal = BigDecimal("57.00"),
                taxes = BigDecimal("5.65"),
                total = BigDecimal("62.65"),
                formattedSubtotal = "$57.00",
                formattedTaxes = "$5.65",
                formattedTotal = "$62.65",
                paymentMethod = "payment card ••••1456",
                step = WooPosRefundState.Content.RefundStep.ConfirmRefund
            ),
            onConfirm = {},
            onDismissRequest = {},
        )
    }
}
