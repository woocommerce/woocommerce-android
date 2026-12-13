package com.woocommerce.android.ui.woopos.home.totals.payment.success

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WOO_POS_SUCCESS_CHECKMARK_SIZE
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosStatusScreenLayout
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosSuccessCheckmark
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptButtonState
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptButtons
import com.woocommerce.android.ui.woopos.util.WooPosTestTags

@Composable
fun WooPosPaymentSuccessScreen(
    state: WooPosTotalsViewState.PaymentSuccess,
    printReceiptButtonState: WooPosPrintReceiptButtonState,
    onReceiptClicked: () -> Unit,
    onPrintReceiptClicked: () -> Unit,
    onNewTransactionClicked: () -> Unit,
    onBackPressed: () -> Unit,
) {
    BackHandler(onBack = onBackPressed)

    WooPosStatusScreenLayout(
        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceBright),
        message = {
            Box(
                modifier = Modifier.size(WOO_POS_SUCCESS_CHECKMARK_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                WooPosSuccessCheckmark(
                    contentDescription = stringResource(R.string.woopos_payment_successful_label),
                    modifier = Modifier.testTag(WooPosTestTags.SUCCESS_CHECKMARK_ICON),
                )
            }
            Spacer(modifier = Modifier.height(WooPosSpacing.XXXLarge.value))
            WooPosText(
                text = stringResource(R.string.woopos_payment_successful_label),
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(WooPosSpacing.Small.value))
            WooPosText(
                text = state.orderTotalText,
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        },
        buttons = {
            WooPosButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(WooPosTestTags.NEW_ORDER_BUTTON),
                onClick = onNewTransactionClicked,
                text = stringResource(R.string.woopos_new_order_button)
            )
            val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
            WooPosReceiptButtons(
                printReceiptButtonState = printReceiptButtonState,
                onEmailReceiptClicked = onReceiptClicked,
                onPrintReceiptClicked = onPrintReceiptClicked,
                modifier = Modifier.fillMaxWidth(),
                textStyle = if (isPhone) WooPosTypography.BodyMedium else WooPosTypography.BodyLarge,
            )
        },
    )
}

@WooPosPreview
@Composable
fun WooPosPaymentSuccessScreenPreview() {
    WooPosTheme {
        WooPosPaymentSuccessScreen(
            state = WooPosTotalsViewState.PaymentSuccess(
                orderTotalText = "A payment of 13.18 was successfully made",
            ),
            printReceiptButtonState = WooPosPrintReceiptButtonState.Idle,
            onReceiptClicked = {},
            onPrintReceiptClicked = {},
            onNewTransactionClicked = {},
            onBackPressed = {},
        )
    }
}
