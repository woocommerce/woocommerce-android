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

internal data class WooPosOtherPaymentMethodRow(
    val method: WooPosPaymentMethod,
    val availability: Availability,
) {
    enum class Availability {
        Enabled,
        AlreadySelected,
    }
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
        is ReaderStatus.Preparing,
        is ReaderStatus.CheckingOrder -> WooPosPhoneCheckoutButtons.Hidden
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

internal fun buildPhoneOtherPaymentMethodRows(
    state: WooPosTotalsViewState.Checkout,
): List<WooPosOtherPaymentMethodRow> = buildList {
    val readerStatus = state.readerStatus
    val isReaderConnected = readerStatus.isReaderConnected()
    val isCardPaymentPossible = readerStatus !is ReaderStatus.Unavailable
    if (isCardPaymentPossible && state.isTapToPayAvailable) {
        val isTapToPaySelected = !isReaderConnected && state.selectedCardRail == CardPaymentRail.TapToPay
        add(WooPosOtherPaymentMethodRow(WooPosPaymentMethod.TAP_TO_PAY, availability(isTapToPaySelected)))
    }
    if (isCardPaymentPossible && (state.isTapToPayAvailable || isReaderConnected)) {
        add(WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, availability(isReaderConnected)))
    }
    if (state.isScanToPayEnabled) {
        add(
            WooPosOtherPaymentMethodRow(
                WooPosPaymentMethod.SCAN_TO_PAY,
                WooPosOtherPaymentMethodRow.Availability.Enabled
            )
        )
    }
    if (state.isMarkOrderAsPaidEnabled) {
        add(
            WooPosOtherPaymentMethodRow(
                WooPosPaymentMethod.MARK_ORDER_AS_PAID,
                WooPosOtherPaymentMethodRow.Availability.Enabled,
            )
        )
    }
}

private fun availability(isAlreadySelected: Boolean) = if (isAlreadySelected) {
    WooPosOtherPaymentMethodRow.Availability.AlreadySelected
} else {
    WooPosOtherPaymentMethodRow.Availability.Enabled
}

private fun WooPosTotalsViewState.Checkout.hasScanOrMarkAsPaid(): Boolean =
    isScanToPayEnabled || isMarkOrderAsPaidEnabled
