package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundState.Content.RefundStep

internal enum class WooPosRefundScreenStep {
    SelectItems,
    Review,
    ReaderDisconnected,
    ReaderPreparing,
    ReaderReady,
    ReaderProcessing,
    Error,
    Success,
}

internal enum class WooPosRefundSlide { Forward, Back }

internal fun WooPosRefundState.screenStep(): WooPosRefundScreenStep = when (this) {
    is WooPosRefundState.Loading,
    is WooPosRefundState.NoRefundableItems -> WooPosRefundScreenStep.SelectItems
    is WooPosRefundState.Content -> when (step) {
        RefundStep.SelectItems -> WooPosRefundScreenStep.SelectItems
        RefundStep.ReviewRefund,
        RefundStep.ConfirmRefund,
        RefundStep.Processing -> WooPosRefundScreenStep.Review
        RefundStep.ReaderDisconnected -> WooPosRefundScreenStep.ReaderDisconnected
        RefundStep.PreparingReader -> WooPosRefundScreenStep.ReaderPreparing
        is RefundStep.ReadyForRefund -> WooPosRefundScreenStep.ReaderReady
        RefundStep.ProcessingRefund,
        RefundStep.NotifyingStore -> WooPosRefundScreenStep.ReaderProcessing
    }
    is WooPosRefundState.Error -> when (errorType) {
        WooPosRefundState.Error.ErrorType.Loading -> WooPosRefundScreenStep.SelectItems
        WooPosRefundState.Error.ErrorType.Processing,
        WooPosRefundState.Error.ErrorType.StoreNotUpdated -> WooPosRefundScreenStep.Error
    }
    is WooPosRefundState.RefundSuccess -> WooPosRefundScreenStep.Success
}

internal fun refundSlide(from: WooPosRefundScreenStep, to: WooPosRefundScreenStep): WooPosRefundSlide = when (to) {
    WooPosRefundScreenStep.SelectItems -> WooPosRefundSlide.Back
    WooPosRefundScreenStep.Review ->
        if (from == WooPosRefundScreenStep.SelectItems) WooPosRefundSlide.Forward else WooPosRefundSlide.Back
    WooPosRefundScreenStep.ReaderDisconnected,
    WooPosRefundScreenStep.ReaderPreparing,
    WooPosRefundScreenStep.ReaderReady,
    WooPosRefundScreenStep.ReaderProcessing,
    WooPosRefundScreenStep.Error,
    WooPosRefundScreenStep.Success -> WooPosRefundSlide.Forward
}
