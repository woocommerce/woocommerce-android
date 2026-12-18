package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundState.Content.RefundStep

internal fun WooPosRefundState.refundModalHeader(
    reviewTitle: String,
    back: WooPosModalHeader.Action,
    close: WooPosModalHeader.Action,
): WooPosModalHeader = when (this) {
    is WooPosRefundState.Content -> when (step) {
        RefundStep.ReviewRefund -> WooPosModalHeader.Back(back, title = reviewTitle)
        RefundStep.ConfirmRefund,
        RefundStep.PreparingReader,
        RefundStep.ReaderDisconnected,
        is RefundStep.ReadyForRefund ->
            if (step.isNonCancelable()) {
                WooPosModalHeader.None
            } else {
                WooPosModalHeader.Back(back, title = null)
            }
        RefundStep.SelectItems,
        RefundStep.Processing,
        RefundStep.ProcessingRefund,
        RefundStep.NotifyingStore -> WooPosModalHeader.None
    }
    is WooPosRefundState.Error,
    is WooPosRefundState.RefundSuccess -> WooPosModalHeader.Close(close, title = null)
    is WooPosRefundState.Loading,
    is WooPosRefundState.NoRefundableItems -> WooPosModalHeader.None
}
