package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress

internal sealed interface WooPosCheckoutButtons {
    data object TapToPayFirst : WooPosCheckoutButtons
    data object TapToPayStarting : WooPosCheckoutButtons
    data object TapToPayAndCash : WooPosCheckoutButtons
    data object TapToPayAndCashStarting : WooPosCheckoutButtons
    data class CashAndOther(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data object CardReaderFirst : WooPosCheckoutButtons
    data object CardReaderAndCash : WooPosCheckoutButtons
    data class CashOnly(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data object CardPaymentsUnavailable : WooPosCheckoutButtons
    data object Hidden : WooPosCheckoutButtons
}

internal sealed interface WooPosCardSwitch {
    data class Visible(val method: WooPosPaymentMethod, val buttonsState: PaymentButtonsState) : WooPosCardSwitch
    data object Hidden : WooPosCardSwitch
}

internal fun WooPosTotalsViewState.Checkout.isTapToPayHeroVisible(): Boolean =
    readerStatus is ReaderStatus.Disconnected &&
        isTapToPayAvailable &&
        tapToPayProgress != TapToPayProgress.SdkActive

internal fun buildCardSwitch(state: WooPosTotalsViewState.Checkout): WooPosCardSwitch = when {
    !state.isTapToPayAvailable || state.hasScanOrMarkAsPaid() -> WooPosCardSwitch.Hidden
    state.tapToPayProgress == TapToPayProgress.SdkActive -> WooPosCardSwitch.Hidden
    state.isTapToPayHeroVisible() ->
        WooPosCardSwitch.Visible(WooPosPaymentMethod.CARD_READER, state.paymentButtonsState)
    state.readerStatus is ReaderStatus.Preparing || state.readerStatus is ReaderStatus.ReadyForPayment ->
        WooPosCardSwitch.Visible(WooPosPaymentMethod.TAP_TO_PAY, state.paymentButtonsState)
    else -> WooPosCardSwitch.Hidden
}

internal fun buildCheckoutButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons =
    when (state.readerStatus) {
        ReaderStatus.Unavailable -> WooPosCheckoutButtons.CardPaymentsUnavailable
        is ReaderStatus.CheckingOrder -> WooPosCheckoutButtons.Hidden
        is ReaderStatus.Preparing,
        is ReaderStatus.ReadyForPayment -> if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.CashAndOther(state.paymentButtonsState)
        } else {
            WooPosCheckoutButtons.CashOnly(state.paymentButtonsState)
        }
        is ReaderStatus.Disconnected -> buildDisconnectedButtons(state)
    }

private fun buildDisconnectedButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons = when {
    state.tapToPayProgress == TapToPayProgress.SdkActive -> WooPosCheckoutButtons.Hidden
    state.tapToPayProgress == TapToPayProgress.Preparing ->
        if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.TapToPayStarting
        } else {
            WooPosCheckoutButtons.TapToPayAndCashStarting
        }
    state.isTapToPayHeroVisible() ->
        if (state.hasScanOrMarkAsPaid()) {
            WooPosCheckoutButtons.TapToPayFirst
        } else {
            WooPosCheckoutButtons.TapToPayAndCash
        }
    state.hasScanOrMarkAsPaid() -> WooPosCheckoutButtons.CardReaderFirst
    else -> WooPosCheckoutButtons.CardReaderAndCash
}

private fun WooPosTotalsViewState.Checkout.hasScanOrMarkAsPaid(): Boolean =
    isScanToPayEnabled || isMarkOrderAsPaidEnabled
