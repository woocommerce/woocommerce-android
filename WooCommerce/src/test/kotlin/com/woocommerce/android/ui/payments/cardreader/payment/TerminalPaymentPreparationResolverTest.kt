package com.woocommerce.android.ui.payments.cardreader.payment

import com.woocommerce.android.AppPrefs
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

class TerminalPaymentPreparationResolverTest {
    private val appPrefs: AppPrefs = mock()
    private val site = SiteModel().apply {
        id = 1
        siteId = 2L
        selfHostedSiteId = 3L
    }

    private val sut = TerminalPaymentPreparationResolver(appPrefs)

    @Test
    fun `given AU site with unknown WooPayments version, when resolving, then AU preparation is returned`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = null)

        val result = sut.resolve(countryCode = "AU", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.AUSTRALIA_CARD_PRESENT)
    }

    @Test
    fun `given CA site with minimum WooPayments version, when resolving, then Canada preparation is returned`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "10.8.0")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC)
    }

    @Test
    fun `given CA site with newer WooPayments version, when resolving, then Canada preparation is returned`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "11.0.1")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC)
    }

    @Test
    fun `given CA site with 10_8_0 test build of WooPayments, when resolving, then Canada preparation is returned`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "10.8.0-test-1")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC)
    }

    @Test
    fun `given CA site with older WooPayments version, when resolving, then preparation is not needed`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "10.7.1")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given CA site with unknown WooPayments version, when resolving, then preparation is not needed`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = null)

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given CA site with malformed WooPayments version, when resolving, then preparation is not needed`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "trunk")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given CA site with Stripe extension, when resolving, then preparation is not needed`() {
        givenPreferredPlugin(PluginType.STRIPE_EXTENSION_GATEWAY, version = "10.8.0")

        val result = sut.resolve(countryCode = "CA", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    @Test
    fun `given US WooPayments site, when resolving, then preparation is not needed`() {
        givenPreferredPlugin(PluginType.WOOCOMMERCE_PAYMENTS, version = "10.8.0")

        val result = sut.resolve(countryCode = "US", site = site)

        assertThat(result).isEqualTo(PaymentInfo.TerminalPaymentPreparation.NONE)
    }

    private fun givenPreferredPlugin(pluginType: PluginType, version: String?) {
        whenever(appPrefs.getCardReaderPreferredPlugin(site.id, site.siteId, site.selfHostedSiteId))
            .thenReturn(pluginType)
        whenever(
            appPrefs.getCardReaderPreferredPluginVersion(site.id, site.siteId, site.selfHostedSiteId, pluginType)
        ).thenReturn(version)
    }
}
