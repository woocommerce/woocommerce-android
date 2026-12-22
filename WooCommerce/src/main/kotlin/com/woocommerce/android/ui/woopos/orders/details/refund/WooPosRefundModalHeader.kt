package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundState.Content.RefundStep

internal fun WooPosRefundState.refundModalHeader(
    title: String,
    back: WooPosModalHeader.Action,
    close: WooPosModalHeader.Action,
): WooPosModalHeader = when (this) {
    is WooPosRefundState.Content ->
        if (step.isNonCancelable()) {
            WooPosModalHeader.StepTitle(title)
        } else {
            WooPosModalHeader.Back(back, title = title)
        }
    is WooPosRefundState.Error,
    is WooPosRefundState.RefundSuccess -> WooPosModalHeader.Close(close, title = title)
    is WooPosRefundState.Loading,
    is WooPosRefundState.NoRefundableItems -> WooPosModalHeader.Back(back, title = title)
}

@Composable
internal fun WooPosRefundState.refundTitle(): String = when (this) {
    is WooPosRefundState.Loading,
    is WooPosRefundState.NoRefundableItems -> stringResource(R.string.woopos_orders_select_items_to_refund)
    is WooPosRefundState.Content -> when (step) {
        RefundStep.SelectItems -> stringResource(R.string.woopos_orders_select_items_to_refund)
        RefundStep.ReviewRefund -> stringResource(R.string.woopos_orders_review_refund)
        RefundStep.ConfirmRefund,
        RefundStep.Processing -> stringResource(R.string.woopos_orders_confirm_refund_title, formattedTotal)
        RefundStep.PreparingReader -> stringResource(R.string.woopos_refund_reader_preparing_title)
        RefundStep.ReaderDisconnected -> stringResource(R.string.woopos_refund_reader_not_connected_title)
        is RefundStep.ReadyForRefund -> stringResource(R.string.woopos_refund_reader_ready_title)
        RefundStep.ProcessingRefund,
        RefundStep.NotifyingStore -> stringResource(R.string.woopos_refund_reader_processing_title)
    }
    is WooPosRefundState.Error -> stringResource(title)
    is WooPosRefundState.RefundSuccess -> stringResource(R.string.woopos_orders_refund_complete)
}

internal fun WooPosRefundState.refundStepKey(): Any = when (this) {
    is WooPosRefundState.Content -> when (step) {
        RefundStep.Processing -> RefundStep.ConfirmRefund::class
        RefundStep.NotifyingStore -> RefundStep.ProcessingRefund::class
        else -> step::class
    }
    else -> this::class
}

internal fun WooPosRefundState.isReaderRefundInProgress(): Boolean =
    this is WooPosRefundState.Content &&
        (step == RefundStep.ProcessingRefund || step == RefundStep.NotifyingStore)
