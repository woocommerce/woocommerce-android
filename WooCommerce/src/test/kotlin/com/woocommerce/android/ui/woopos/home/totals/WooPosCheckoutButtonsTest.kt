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
    fun `given TTP available, reader disconnected and no other methods, when building buttons, then Tap to Pay and cash`() {
        val buttons = buildCheckoutButtons(cardOptionsOnly(disconnected))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayAndCash)
    }

    @Test
    fun `given TTP preparing and no other methods, when building buttons, then Tap to Pay and cash are starting`() {
        val buttons = buildCheckoutButtons(cardOptionsOnly(disconnected, TapToPayProgress.Preparing))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.TapToPayAndCashStarting)
    }

    @Test
    fun `given TTP available, reader connected and no other methods, when building buttons, then cash only`() {
        val buttons = buildCheckoutButtons(cardOptionsOnly(readyForPayment))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashOnly(PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP preparing, reader connected and no other methods, when building buttons, then cash is disabled`() {
        val buttons = buildCheckoutButtons(cardOptionsOnly(readyForPayment, TapToPayProgress.Preparing))

        assertThat(buttons).isEqualTo(WooPosCheckoutButtons.CashOnly(PaymentButtonsState.Disabled))
    }

    @Test
    fun `given TTP preparing and reader connected, when building card switch, then Tap to Pay is disabled`() {
        val cardSwitch = buildCardSwitch(cardOptionsOnly(readyForPayment, TapToPayProgress.Preparing))

        assertThat(cardSwitch).isEqualTo(
            WooPosCardSwitch.Visible(WooPosPaymentMethod.TAP_TO_PAY, PaymentButtonsState.Disabled)
        )
    }

    @Test
    fun `given TTP available and no other methods, when building card switch, then it offers the other card option`() {
        val preparing = ReaderStatus.Preparing("title", "subtitle")

        assertThat(buildCardSwitch(cardOptionsOnly(disconnected)))
            .isEqualTo(WooPosCardSwitch.Visible(WooPosPaymentMethod.CARD_READER, PaymentButtonsState.Enabled))
        assertThat(buildCardSwitch(cardOptionsOnly(readyForPayment)))
            .isEqualTo(WooPosCardSwitch.Visible(WooPosPaymentMethod.TAP_TO_PAY, PaymentButtonsState.Enabled))
        assertThat(buildCardSwitch(cardOptionsOnly(preparing)))
            .isEqualTo(WooPosCardSwitch.Visible(WooPosPaymentMethod.TAP_TO_PAY, PaymentButtonsState.Enabled))
    }

    @Test
    fun `given TTP preparing, when building card switch, then it is disabled`() {
        val cardSwitch = buildCardSwitch(cardOptionsOnly(disconnected, TapToPayProgress.Preparing))

        assertThat(cardSwitch)
            .isEqualTo(WooPosCardSwitch.Visible(WooPosPaymentMethod.CARD_READER, PaymentButtonsState.Disabled))
    }

    @Test
    fun `given no card option to switch to, when building card switch, then it is hidden`() {
        val hidden = listOf(
            cardOptionsOnly(disconnected, TapToPayProgress.SdkActive),
            cardOptionsOnly(ReaderStatus.Preparing("title", "subtitle"), TapToPayProgress.SdkActive),
            cardOptionsOnly(readyForPayment, TapToPayProgress.SdkActive),
            cardOptionsOnly(ReaderStatus.CheckingOrder("title", "subtitle")),
            cardOptionsOnly(ReaderStatus.Unavailable),
            checkout(disconnected, isScanToPayEnabled = false, isMarkOrderAsPaidEnabled = false),
        )

        assertThat(hidden.map(::buildCardSwitch)).containsOnly(WooPosCardSwitch.Hidden)
    }

    @Test
    fun `given scan to pay or mark as paid on, when building card switch, then it is hidden`() {
        val scanOnly = checkout(disconnected, isTapToPayAvailable = true, isMarkOrderAsPaidEnabled = false)
        val markOnly = checkout(readyForPayment, isTapToPayAvailable = true, isScanToPayEnabled = false)

        assertThat(listOf(scanOnly, markOnly).map(::buildCardSwitch)).containsOnly(WooPosCardSwitch.Hidden)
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
