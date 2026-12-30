package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentButtonsState
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.ReaderStatus
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.TapToPayProgress
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.Totals
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosCheckoutButtonsTest {
    private val disconnected = ReaderStatus.Disconnected("title")
    private val readyForPayment = ReaderStatus.ReadyForPayment("ready", "tap")

    @Test
    fun `given TTP available and reader disconnected, when building buttons, then Tap to Pay comes first`() {
        val buttons = buildCheckoutButtons(checkout(readerStatus = disconnected, isTapToPayAvailable = true))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayFirst)
    }

    @Test
    fun `given TTP preparing, when building buttons, then Tap to Pay is starting`() {
        val buttons = buildCheckoutButtons(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                tapToPayProgress = TapToPayProgress.Preparing,
            )
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayStarting)
    }

    @Test
    fun `given TTP SDK active, when building buttons, then buttons are hidden`() {
        val buttons = buildCheckoutButtons(
            checkout(
                readerStatus = disconnected,
                isTapToPayAvailable = true,
                tapToPayProgress = TapToPayProgress.SdkActive,
            )
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.Hidden)
    }

    @Test
    fun `given reader preparing, when building buttons, then Cash and Other stay available`() {
        val buttons = buildCheckoutButtons(
            checkout(readerStatus = ReaderStatus.Preparing("title", "subtitle"), isTapToPayAvailable = true)
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given reader checking order, when building buttons, then buttons are hidden`() {
        val buttons = buildCheckoutButtons(
            checkout(readerStatus = ReaderStatus.CheckingOrder("title", "subtitle"))
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.Hidden)
    }

    @Test
    fun `given TTP available and reader disconnected, when checking hero, then hero is shown`() {
        val state = checkout(readerStatus = disconnected, isTapToPayAvailable = true)

        assertThat(state.isTapToPayHeroVisible()).isTrue()
    }

    @Test
    fun `given TTP available and reader connected, when building buttons, then Cash and Other`() {
        val buttons = buildCheckoutButtons(checkout(readerStatus = readyForPayment, isTapToPayAvailable = true))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP unavailable, reader disconnected and other methods on, when building buttons, then card reader first`() {
        val buttons = buildCheckoutButtons(checkout(readerStatus = disconnected))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CardReaderFirst)
    }

    @Test
    fun `given TTP unavailable, reader disconnected and no other methods, when building buttons, then card reader and cash`() {
        val buttons = buildCheckoutButtons(
            checkout(readerStatus = disconnected, isScanToPayEnabled = false, isMarkOrderAsPaidEnabled = false)
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CardReaderAndCash)
    }

    @Test
    fun `given TTP unavailable, reader connected and other methods on, when building buttons, then Cash and Other`() {
        val buttons = buildCheckoutButtons(checkout(readerStatus = readyForPayment))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashAndOther(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP unavailable, reader connected and no other methods, when building buttons, then cash only`() {
        val buttons = buildCheckoutButtons(
            checkout(readerStatus = readyForPayment, isScanToPayEnabled = false, isMarkOrderAsPaidEnabled = false)
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashOnly(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given card payments unavailable, when building buttons, then card payments unavailable`() {
        val buttons = buildCheckoutButtons(
            checkout(readerStatus = ReaderStatus.Unavailable, isTapToPayAvailable = true)
        )

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CardPaymentsUnavailable)
    }

    @Test
    fun `given nothing connected and no other methods, when building buttons, then Tap to Pay, card reader and cash`() {
        // WHEN
        val buttons = buildCheckoutButtons(cardOptionsOnly(disconnected))

        // THEN
        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayCardReaderAndCash)
    }

    @Test
    fun `given TTP preparing and no other methods, when building buttons, then all three buttons are starting`() {
        // WHEN
        val buttons = buildCheckoutButtons(cardOptionsOnly(disconnected, TapToPayProgress.Preparing))

        // THEN
        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayCardReaderAndCashStarting)
    }

    @Test
    fun `given TTP SDK active and no other methods, when building buttons, then Tap to Pay is active`() {
        // WHEN
        val buttons = buildCheckoutButtons(cardOptionsOnly(disconnected, TapToPayProgress.SdkActive))

        // THEN
        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayActive)
    }

    @Test
    fun `given reader connected and no other methods, when building buttons, then Tap to Pay and cash`() {
        // GIVEN
        val preparing = ReaderStatus.Preparing("title", "subtitle")

        // WHEN
        val buttons = listOf(preparing, readyForPayment).map { buildCheckoutButtons(cardOptionsOnly(it)) }

        // THEN
        assertThat(buttons).containsOnly(WooPosCheckoutButtons.TapToPayAndCash(PaymentButtonsState.Enabled))
    }

    private fun cardOptionsOnly(readerStatus: ReaderStatus, tapToPayProgress: TapToPayProgress? = null) = checkout(
        readerStatus = readerStatus,
        isTapToPayAvailable = true,
        isScanToPayEnabled = false,
        isMarkOrderAsPaidEnabled = false,
        tapToPayProgress = tapToPayProgress,
    )

    private fun checkout(
        readerStatus: ReaderStatus,
        isTapToPayAvailable: Boolean = false,
        isScanToPayEnabled: Boolean = true,
        isMarkOrderAsPaidEnabled: Boolean = true,
        tapToPayProgress: TapToPayProgress? = null,
    ) = WooPosTotalsViewState.Checkout(
        totals = Totals.Hidden,
        readerStatus = readerStatus,
        isTapToPayAvailable = isTapToPayAvailable,
        isScanToPayEnabled = isScanToPayEnabled,
        isMarkOrderAsPaidEnabled = isMarkOrderAsPaidEnabled,
        tapToPayProgress = tapToPayProgress,
    )
}
