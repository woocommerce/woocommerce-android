package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.CardPaymentRail
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress

internal sealed interface WooPosPhoneCheckoutButtons {
    data object TapToPayFirst : WooPosPhoneCheckoutButtons
    data object TapToPayStarting : WooPosPhoneCheckoutButtons
    data class CashAndOther(val buttonsState: PaymentButtonsState) : WooPosPhoneCheckoutButtons
    data object CardReaderFirst : WooPosPhoneCheckoutButtons
    data object CardReaderAndCash : WooPosPhoneCheckoutButtons
    data object CashOnly : WooPosPhoneCheckoutButtons
    data object CardPaymentsUnavailable : WooPosPhoneCheckoutButtons
    data object Hidden : WooPosPhoneCheckoutButtons
}

internal fun WooPosTotalsViewState.Checkout.isPhoneTapToPayHeroVisible(): Boolean =
    readerStatus is ReaderStatus.Disconnected &&
        isTapToPayAvailable &&
        selectedCardRail == CardPaymentRail.TapToPay &&
        tapToPayProgress != TapToPayProgress.SdkActive

internal fun buildPhoneCheckoutButtons(state: WooPosTotalsViewState.Checkout): WooPosPhoneCheckoutButtons {
    val hasOtherMethods = state.isTapToPayAvailable || state.hasScanOrMarkAsPaid()
    return when (state.readerStatus) {
        ReaderStatus.Unavailable -> WooPosPhoneCheckoutButtons.CardPaymentsUnavailable
        is ReaderStatus.CheckingOrder -> WooPosPhoneCheckoutButtons.Hidden
        is ReaderStatus.Preparing,
        is ReaderStatus.ReadyForPayment -> if (hasOtherMethods) {
            WooPosPhoneCheckoutButtons.CashAndOther(state.paymentButtonsState)
        } else {
            WooPosPhoneCheckoutButtons.CashOnly
        }
        is ReaderStatus.Disconnected -> buildDisconnectedButtons(state)
    }
}

private fun buildDisconnectedButtons(state: WooPosTotalsViewState.Checkout): WooPosPhoneCheckoutButtons = when {
    state.tapToPayProgress == TapToPayProgress.SdkActive -> WooPosPhoneCheckoutButtons.Hidden
    state.tapToPayProgress == TapToPayProgress.Preparing -> WooPosPhoneCheckoutButtons.TapToPayStarting
    state.isPhoneTapToPayHeroVisible() -> WooPosPhoneCheckoutButtons.TapToPayFirst
    state.isTapToPayAvailable -> WooPosPhoneCheckoutButtons.CashAndOther(state.paymentButtonsState)
    state.hasScanOrMarkAsPaid() -> WooPosPhoneCheckoutButtons.CardReaderFirst
    else -> WooPosPhoneCheckoutButtons.CardReaderAndCash
}

private fun WooPosTotalsViewState.Checkout.hasScanOrMarkAsPaid(): Boolean =
    isScanToPayEnabled || isMarkOrderAsPaidEnabled
