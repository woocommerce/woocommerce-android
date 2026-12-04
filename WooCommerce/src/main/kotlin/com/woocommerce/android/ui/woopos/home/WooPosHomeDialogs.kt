package com.woocommerce.android.ui.woopos.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.ui.woopos.cardreader.connection.WooPosCardReaderConnectionDialog
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosExitConfirmationDialog
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureDialog
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosReceiptPrinterSetupDialog
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminderDialog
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

    WooPosExitConfirmationDialog(
        isVisible = dialogState is WooPosHomeState.DialogState.ExitConfirmationDialog,
        title = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.title),
        message = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.message),
        dismissButtonText = stringResource(id = WooPosHomeState.DialogState.ExitConfirmationDialog.confirmButton),
        onDismissRequest = { onHomeUIEvent(WooPosHomeUIEvent.ExitConfirmationDialogDismissed) },
        onExit = { onHomeUIEvent(WooPosHomeUIEvent.ExitPosClicked) }
    )

    if (dialogState is WooPosHomeState.DialogState.CardReaderConnectionDialog) {
        WooPosCardReaderConnectionDialog(
            onDismiss = { onHomeUIEvent(WooPosHomeUIEvent.DismissCardReaderConnectionDialog) },
            onConnectionSuccess = { onHomeUIEvent(WooPosHomeUIEvent.DismissCardReaderConnectionDialog) }
        )
    }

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

    val isPINResetReminderVisible = dialogState is WooPosHomeState.DialogState.PINResetReminderDialog
    if (isPINResetReminderVisible) {
        // The reminder shows once: it is acknowledged when presented, however it is then closed.
        LaunchedEffect(Unit) { onHomeUIEvent(WooPosHomeUIEvent.PINResetReminderShown) }
    }
    WooPosPINResetReminderDialog(
        isVisible = isPINResetReminderVisible,
        onDismissRequest = { onHomeUIEvent(WooPosHomeUIEvent.PINResetReminderDismissed) },
        onConfirm = { onHomeUIEvent(WooPosHomeUIEvent.PINResetReminderConfirmed) },
    )
}
