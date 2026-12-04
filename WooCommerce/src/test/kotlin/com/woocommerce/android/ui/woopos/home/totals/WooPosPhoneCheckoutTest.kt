package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosOtherPaymentMethodRow.Availability
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.CardPaymentRail
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.Totals
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosPhoneCheckoutTest {
    private val disconnected = ReaderStatus.Disconnected("title", "subtitle", "cta")
    private val readyForPayment = ReaderStatus.ReadyForPayment("ready", "tap")

    @Test
    fun `given TTP available and reader disconnected, when building buttons, then Tap to Pay comes first`() {
        val buttons = buildPhoneCheckoutButtons(checkout(readerStatus = disconnected, isTapToPayAvailable = true))

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.TapToPayFirst)
    }

    @Test
    fun `given TTP preparing, when building buttons, then Tap to Pay is starting`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                tapToPayProgress = TapToPayProgress.Preparing,
            )
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.TapToPayStarting)
    }

    @Test
    fun `given TTP SDK active, when building buttons, then buttons are hidden`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                tapToPayProgress = TapToPayProgress.SdkActive,
            )
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.Hidden)
    }

    @Test
    fun `given TTP available and Bluetooth reader selected but disconnected, when building buttons, then Cash and Other`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                selectedCardRail = CardPaymentRail.BluetoothReader,
            )
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given reader preparing, when building buttons, then Cash and Other stay available`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(readerStatus = ReaderStatus.Preparing("title", "subtitle"), isTapToPayAvailable = true)
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given reader checking order, when building buttons, then buttons are hidden`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(readerStatus = ReaderStatus.CheckingOrder("title", "subtitle"))
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.Hidden)
    }

    @Test
    fun `given TTP available and reader disconnected, when checking hero, then hero is shown`() {
        val state = checkout(readerStatus = disconnected, isTapToPayAvailable = true)

        assertThat(state.isPhoneTapToPayHeroVisible()).isTrue()
    }

    @Test
    fun `given Bluetooth reader selected, when checking hero, then hero is hidden`() {
        val state = checkout(
            readerStatus = disconnected,
            isTapToPayAvailable = true,
            selectedCardRail = CardPaymentRail.BluetoothReader,
        )

        assertThat(state.isPhoneTapToPayHeroVisible()).isFalse()
    }

    @Test
    fun `given TTP available and reader connected, when building buttons, then Cash and Other`() {
        val buttons = buildPhoneCheckoutButtons(checkout(readerStatus = readyForPayment, isTapToPayAvailable = true))

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP unavailable, reader disconnected and other methods on, when building buttons, then card reader first`() {
        val buttons = buildPhoneCheckoutButtons(checkout(readerStatus = disconnected))

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CardReaderFirst)
    }

    @Test
    fun `given TTP unavailable, reader disconnected and no other methods, when building buttons, then card reader and cash`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(readerStatus = disconnected, isScanToPayEnabled = false, isMarkOrderAsPaidEnabled = false)
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CardReaderAndCash)
    }

    @Test
    fun `given TTP unavailable, reader connected and other methods on, when building buttons, then Cash and Other`() {
        val buttons = buildPhoneCheckoutButtons(checkout(readerStatus = readyForPayment))

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP unavailable, reader connected and no other methods, when building buttons, then cash only`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(readerStatus = readyForPayment, isScanToPayEnabled = false, isMarkOrderAsPaidEnabled = false)
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CashOnly)
    }

    @Test
    fun `given card payments unavailable, when building buttons, then card payments unavailable`() {
        val buttons = buildPhoneCheckoutButtons(
            checkout(readerStatus = ReaderStatus.Unavailable, isTapToPayAvailable = true)
        )

        assertThat(buttons).isEqualTo(WooPosPhoneCheckoutButtons.CardPaymentsUnavailable)
    }

    @Test
    fun `given TTP available and reader disconnected, when building rows, then Tap to Pay is already selected`() {
        val rows = buildPhoneOtherPaymentMethodRows(checkout(readerStatus = disconnected, isTapToPayAvailable = true))

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.TAP_TO_PAY, Availability.AlreadySelected),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    @Test
    fun `given Bluetooth reader selected but disconnected, when building rows, then both card rows are enabled`() {
        val rows = buildPhoneOtherPaymentMethodRows(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                selectedCardRail = CardPaymentRail.BluetoothReader,
            )
        )

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.TAP_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    @Test
    fun `given TTP available and reader connected, when building rows, then card reader is already selected`() {
        val rows =
            buildPhoneOtherPaymentMethodRows(checkout(readerStatus = readyForPayment, isTapToPayAvailable = true))

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.TAP_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, Availability.AlreadySelected),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    @Test
    fun `given TTP unavailable and reader disconnected, when building rows, then no card reader row`() {
        val rows = buildPhoneOtherPaymentMethodRows(checkout(readerStatus = disconnected))

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    @Test
    fun `given TTP unavailable and reader connected, when building rows, then card reader is already selected`() {
        val rows = buildPhoneOtherPaymentMethodRows(checkout(readerStatus = readyForPayment))

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.CARD_READER, Availability.AlreadySelected),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    @Test
    fun `given card payments unavailable, when building rows, then only scan to pay and mark as paid`() {
        val rows = buildPhoneOtherPaymentMethodRows(
            checkout(readerStatus = ReaderStatus.Unavailable, isTapToPayAvailable = true)
        )

        assertThat(rows).containsExactly(
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.SCAN_TO_PAY, Availability.Enabled),
            WooPosOtherPaymentMethodRow(WooPosPaymentMethod.MARK_ORDER_AS_PAID, Availability.Enabled),
        )
    }

    private fun checkout(
        readerStatus: ReaderStatus,
        isTapToPayAvailable: Boolean = false,
        isScanToPayEnabled: Boolean = true,
        isMarkOrderAsPaidEnabled: Boolean = true,
        tapToPayProgress: TapToPayProgress? = null,
        selectedCardRail: CardPaymentRail = CardPaymentRail.TapToPay,
    ) = WooPosTotalsViewState.Checkout(
        totals = Totals.Hidden,
        readerStatus = readerStatus,
        isTapToPayAvailable = isTapToPayAvailable,
        selectedCardRail = selectedCardRail,
        isScanToPayEnabled = isScanToPayEnabled,
        isMarkOrderAsPaidEnabled = isMarkOrderAsPaidEnabled,
        tapToPayProgress = tapToPayProgress,
    )
}
