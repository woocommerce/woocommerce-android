package com.woocommerce.android.ui.woopos.paymentsuccess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosStatusScreenLayout
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosSuccessCheckmark
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptButtonState
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureDialog
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptButtons
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptPrinterSetupDialog
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.ReceiptPrinterSetupSource

@Composable
fun WooPosPaymentSuccessScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
    viewModel: WooPosPaymentSuccessViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val printReceiptButtonState by viewModel.printReceiptButtonState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { event ->
            onNavigationEvent(event)
        }
    }

    BackHandler(enabled = true) {
        viewModel.onBackPressed()
    }

    PaymentSuccessContent(
        orderTotalText = state.orderTotalText,
        receiptSentMessage = state.receiptSentMessage,
        printReceiptButtonState = printReceiptButtonState,
        onDoneClicked = viewModel::onDoneClicked,
        onEmailReceiptClicked = viewModel::onEmailReceiptClicked,
        onPrintReceiptClicked = viewModel::onPrintReceiptClicked,
    )

    if (state.isReceiptPrinterSetupDialogVisible) {
        WooPosReceiptPrinterSetupDialog(
            source = ReceiptPrinterSetupSource.PRINT_RECEIPT,
            onDismiss = viewModel::onReceiptPrinterSetupDialogDismissed,
            onConnectionSuccess = viewModel::onReceiptPrinterConnected,
        )
    }

    state.printReceiptFailure?.let { failure ->
        WooPosPrintReceiptFailureDialog(
            failure = failure,
            onActionSelected = viewModel::onPrintReceiptFailureActionSelected,
            onDismiss = viewModel::onPrintReceiptFailureDialogDismissed,
        )
    }
}

@Composable
private fun PaymentSuccessContent(
    orderTotalText: String,
    receiptSentMessage: String?,
    printReceiptButtonState: WooPosPrintReceiptButtonState,
    onDoneClicked: () -> Unit,
    onEmailReceiptClicked: () -> Unit,
    onPrintReceiptClicked: () -> Unit,
) {
    WooPosStatusScreenLayout(
        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceBright),
        message = {
            Box(
                modifier = Modifier.size(WooPosStatusIconSize.FullScreen.value),
                contentAlignment = Alignment.Center,
            ) {
                WooPosSuccessCheckmark(
                    contentDescription = stringResource(R.string.woopos_payment_successful_label),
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
                text = orderTotalText,
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (receiptSentMessage != null) {
                Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
                WooPosText(
                    text = receiptSentMessage,
                    style = WooPosTypography.BodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
        buttons = {
            WooPosButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = onDoneClicked,
                text = stringResource(R.string.woopos_card_payment_done_button)
            )
            WooPosReceiptButtons(
                printReceiptButtonState = printReceiptButtonState,
                onEmailReceiptClicked = onEmailReceiptClicked,
                onPrintReceiptClicked = onPrintReceiptClicked,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@WooPosPreview
@Composable
fun PaymentSuccessScreenPreview() {
    WooPosTheme {
        PaymentSuccessContent(
            orderTotalText = "A card payment of $12.50 was successfully made.",
            receiptSentMessage = "A receipt has been sent to customer@example.com.",
            printReceiptButtonState = WooPosPrintReceiptButtonState.Idle,
            onDoneClicked = {},
            onEmailReceiptClicked = {},
            onPrintReceiptClicked = {},
        )
    }
}
