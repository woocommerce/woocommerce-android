package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress

internal sealed interface WooPosCheckoutButtons {
    data object TapToPayFirst : WooPosCheckoutButtons
    data object TapToPayStarting : WooPosCheckoutButtons
    data object TapToPayCardReaderAndCash : WooPosCheckoutButtons
    data object TapToPayCardReaderAndCashStarting : WooPosCheckoutButtons
    data object TapToPayActive : WooPosCheckoutButtons
    data class TapToPayAndCash(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data class CashAndOther(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data object CardReaderFirst : WooPosCheckoutButtons
    data object CardReaderAndCash : WooPosCheckoutButtons
    data class CashOnly(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data object CardPaymentsUnavailable : WooPosCheckoutButtons
    data object Hidden : WooPosCheckoutButtons
}

internal fun WooPosTotalsViewState.Checkout.isTapToPayHeroVisible(): Boolean =
    readerStatus is ReaderStatus.Disconnected &&
        isTapToPayAvailable &&
        tapToPayProgress != TapToPayProgress.SdkActive

internal fun buildCheckoutButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons =
    when (state.readerStatus) {
        ReaderStatus.Unavailable -> WooPosCheckoutButtons.CardPaymentsUnavailable
        is ReaderStatus.CheckingOrder -> WooPosCheckoutButtons.Hidden
        is ReaderStatus.Preparing,
        is ReaderStatus.ReadyForPayment -> buildReaderConnectedButtons(state)
        is ReaderStatus.Disconnected -> buildDisconnectedButtons(state)
    }

private fun buildReaderConnectedButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons = when {
    state.hasScanOrMarkAsPaid() -> WooPosCheckoutButtons.CashAndOther(state.paymentButtonsState)
    state.isTapToPayAvailable -> WooPosCheckoutButtons.TapToPayAndCash(state.paymentButtonsState)
    else -> WooPosCheckoutButtons.CashOnly(state.paymentButtonsState)
}

private fun buildDisconnectedButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons = when {
    state.tapToPayProgress == TapToPayProgress.SdkActive ->
        if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.Hidden
        } else {
            WooPosCheckoutButtons.TapToPayActive
        }
    state.tapToPayProgress == TapToPayProgress.Preparing ->
        if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.TapToPayStarting
        } else {
            WooPosCheckoutButtons.TapToPayCardReaderAndCashStarting
        }
    state.isTapToPayHeroVisible() ->
        if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.TapToPayFirst
        } else {
            WooPosCheckoutButtons.TapToPayCardReaderAndCash
        }
    state.hasScanOrMarkAsPaid() -> WooPosCheckoutButtons.CardReaderFirst
    else -> WooPosCheckoutButtons.CardReaderAndCash
}

private fun WooPosTotalsViewState.Checkout.hasScanOrMarkAsPaid(): Boolean =
    isScanToPayEnabled || isMarkOrderAsPaidEnabled
