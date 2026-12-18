package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress

internal sealed interface WooPosCheckoutButtons {
    data object TapToPayFirst : WooPosCheckoutButtons
    data object TapToPayStarting : WooPosCheckoutButtons
    data class CashAndOther(val buttonsState: PaymentButtonsState) : WooPosCheckoutButtons
    data object CardReaderFirst : WooPosCheckoutButtons
    data object CardReaderAndCash : WooPosCheckoutButtons
    data object CashOnly : WooPosCheckoutButtons
    data object CardPaymentsUnavailable : WooPosCheckoutButtons
    data object Hidden : WooPosCheckoutButtons
}

internal fun WooPosTotalsViewState.Checkout.isTapToPayHeroVisible(): Boolean =
    readerStatus is ReaderStatus.Disconnected &&
        isTapToPayAvailable &&
        tapToPayProgress != TapToPayProgress.SdkActive

internal fun buildCheckoutButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons {
    val hasOtherMethods = state.isTapToPayAvailable || state.hasScanOrMarkAsPaid()
    return when (state.readerStatus) {
        ReaderStatus.Unavailable -> WooPosCheckoutButtons.CardPaymentsUnavailable
        is ReaderStatus.CheckingOrder -> WooPosCheckoutButtons.Hidden
        is ReaderStatus.Preparing,
        is ReaderStatus.ReadyForPayment -> if (hasOtherMethods) {
            WooPosCheckoutButtons.CashAndOther(state.paymentButtonsState)
        } else {
            WooPosCheckoutButtons.CashOnly
        }
        is ReaderStatus.Disconnected -> buildDisconnectedButtons(state)
    }
}

private fun buildDisconnectedButtons(state: WooPosTotalsViewState.Checkout): WooPosCheckoutButtons = when {
    state.tapToPayProgress == TapToPayProgress.SdkActive -> WooPosCheckoutButtons.Hidden
    state.tapToPayProgress == TapToPayProgress.Preparing -> WooPosCheckoutButtons.TapToPayStarting
    state.isTapToPayHeroVisible() -> WooPosCheckoutButtons.TapToPayFirst
    state.hasScanOrMarkAsPaid() -> WooPosCheckoutButtons.CardReaderFirst
    else -> WooPosCheckoutButtons.CardReaderAndCash
}

private fun WooPosTotalsViewState.Checkout.hasScanOrMarkAsPaid(): Boolean =
    isScanToPayEnabled || isMarkOrderAsPaidEnabled
