package com.woocommerce.android.ui.payments.cardreader.payment

import com.woocommerce.android.cardreader.payments.PaymentInfo
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.math.BigDecimal

class TerminalPaymentIntentConfigTest {
    @Test
    fun `given Canada, when calculating application fee, then flat 15 cents returned`() {
        val fee = TerminalPaymentIntentConfig.calculateApplicationFeeInCents(
            countryCode = "CA",
            orderTotal = BigDecimal("18.00"),
            currencyCode = "CAD",
        )

        assertThat(fee).isEqualTo(15L)
    }

    @Test
    fun `given Australia, when calculating application fee, then percentage plus flat fee returned`() {
        val fee = TerminalPaymentIntentConfig.calculateApplicationFeeInCents(
            countryCode = "AU",
            orderTotal = BigDecimal("18.00"),
            currencyCode = "AUD",
        )

        assertThat(fee).isEqualTo(41L)
    }

    @Test
    fun `given negative fraction digits currency, when calculating application fee, then zero fraction digits used`() {
        val fee = TerminalPaymentIntentConfig.calculateApplicationFeeInCents(
            countryCode = "AU",
            orderTotal = BigDecimal("100.00"),
            currencyCode = "XTS",
        )

        assertThat(fee).isEqualTo(12L)
    }

    @Test
    fun `given unsupported country, when calculating application fee, then null returned`() {
        val fee = TerminalPaymentIntentConfig.calculateApplicationFeeInCents(
            countryCode = "US",
            orderTotal = BigDecimal("18.00"),
            currencyCode = "USD",
        )

        assertThat(fee).isNull()
    }

    @Test
    fun `given Canada or Australia, when resolving capture method, then manual preferred returned`() {
        assertThat(TerminalPaymentIntentConfig.cardPresentCaptureMethod("CA"))
            .isEqualTo(PaymentInfo.CardPresentCaptureMethod.MANUAL_PREFERRED)
        assertThat(TerminalPaymentIntentConfig.cardPresentCaptureMethod("AU"))
            .isEqualTo(PaymentInfo.CardPresentCaptureMethod.MANUAL_PREFERRED)
    }

    @Test
    fun `given unsupported country, when resolving capture method, then null returned`() {
        assertThat(TerminalPaymentIntentConfig.cardPresentCaptureMethod("US")).isNull()
    }

    @Test
    fun `given Canada with WCPay and preparation support or Australia with WCPay, when resolving terminal preparation, then country-specific value returned`() {
        assertThat(
            TerminalPaymentIntentConfig.terminalPaymentPreparation(
                countryCode = "CA",
                isWooPaymentsPreferred = true,
                isTerminalPaymentPreparationSupportedInCanada = true,
            )
        )
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC)
        assertThat(
            TerminalPaymentIntentConfig.terminalPaymentPreparation(
                countryCode = "AU",
                isWooPaymentsPreferred = true,
                isTerminalPaymentPreparationSupportedInCanada = false,
            )
        )
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.AUSTRALIA_CARD_PRESENT)
    }

    @Test
    fun `given unsupported country, when resolving terminal preparation, then none returned`() {
        assertThat(
            TerminalPaymentIntentConfig.terminalPaymentPreparation(
                countryCode = "US",
                isWooPaymentsPreferred = true,
                isTerminalPaymentPreparationSupportedInCanada = false,
            )
        )
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given non-WooPayments gateway, when resolving terminal preparation, then none returned`() {
        assertThat(
            TerminalPaymentIntentConfig.terminalPaymentPreparation(
                countryCode = "AU",
                isWooPaymentsPreferred = false,
                isTerminalPaymentPreparationSupportedInCanada = true,
            )
        )
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given Canada without preparation support, when resolving terminal preparation, then none returned`() {
        assertThat(
            TerminalPaymentIntentConfig.terminalPaymentPreparation(
                countryCode = "CA",
                isWooPaymentsPreferred = true,
                isTerminalPaymentPreparationSupportedInCanada = false,
            )
        )
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }
}
