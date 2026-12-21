package com.woocommerce.android.ui.woopos.home

import androidx.compose.runtime.Composable
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionDialog
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureDialog
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptPrinterSetupDialog
import com.woocommerce.android.ui.woopos.scanningsetup.WooPosScanningSetupDialog
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.ReceiptPrinterSetupSource

@Composable
fun WooPosHomeDialogs(
    dialogState: WooPosHomeState.DialogState,
    onHomeUIEvent: (WooPosHomeUIEvent) -> Unit,
) {
    WooPosScanningSetupDialog(
        isVisible = dialogState is WooPosHomeState.DialogState.ScanningSetupDialog,
        onDismissRequest = {
            onHomeUIEvent(WooPosHomeUIEvent.DismissScanningSetupDialog)
        }
    )

    WooPosCardReaderConnectionDialog(
        isVisible = dialogState is WooPosHomeState.DialogState.CardReaderConnectionDialog,
        onDismiss = { onHomeUIEvent(WooPosHomeUIEvent.DismissCardReaderConnectionDialog) },
        onConnectionSuccess = { onHomeUIEvent(WooPosHomeUIEvent.DismissCardReaderConnectionDialog) }
    )

    if (dialogState is WooPosHomeState.DialogState.ReceiptPrinterSetupDialog) {
        WooPosReceiptPrinterSetupDialog(
            source = ReceiptPrinterSetupSource.PRINT_RECEIPT,
            onDismiss = { onHomeUIEvent(WooPosHomeUIEvent.DismissReceiptPrinterSetupDialog) },
            onConnectionSuccess = { onHomeUIEvent(WooPosHomeUIEvent.ReceiptPrinterConnected) }
        )
    }

    if (dialogState is WooPosHomeState.DialogState.PrintReceiptFailureDialog) {
        WooPosPrintReceiptFailureDialog(
            failure = dialogState.failure,
            onActionSelected = { onHomeUIEvent(WooPosHomeUIEvent.PrintReceiptFailureActionSelected(it)) },
            onDismiss = { onHomeUIEvent(WooPosHomeUIEvent.DismissPrintReceiptFailureDialog) },
        )
    }
}
