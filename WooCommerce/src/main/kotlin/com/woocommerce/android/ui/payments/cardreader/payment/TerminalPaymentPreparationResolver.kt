package com.woocommerce.android.ui.payments.cardreader.payment

import com.woocommerce.android.AppPrefs
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.extensions.isVersionAtLeast
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import org.wordpress.android.fluxc.model.SiteModel

class TerminalPaymentPreparationResolver(
    private val appPrefs: AppPrefs = AppPrefs,
) {
    fun resolve(
        countryCode: String,
        site: SiteModel,
    ): PaymentInfo.TerminalPaymentPreparation {
        val isWooPaymentsPreferred = appPrefs.getCardReaderPreferredPlugin(
            localSiteId = site.id,
            remoteSiteId = site.siteId,
            selfHostedSiteId = site.selfHostedSiteId,
        ) == PluginType.WOOCOMMERCE_PAYMENTS
        return TerminalPaymentIntentConfig.terminalPaymentPreparation(
            countryCode = countryCode,
            isWooPaymentsPreferred = isWooPaymentsPreferred,
            isTerminalPaymentPreparationSupportedInCanada = isTerminalPaymentPreparationSupported(site),
        )
    }

    private fun isTerminalPaymentPreparationSupported(site: SiteModel): Boolean =
        appPrefs.getCardReaderPreferredPluginVersion(
            localSiteId = site.id,
            remoteSiteId = site.siteId,
            selfHostedSiteId = site.selfHostedSiteId,
            preferredPlugin = PluginType.WOOCOMMERCE_PAYMENTS,
        )?.isVersionAtLeast(WCPAY_TERMINAL_PAYMENT_PREPARATION_VERSION) ?: false

    private companion object {
        const val WCPAY_TERMINAL_PAYMENT_PREPARATION_VERSION = "10.8.0"
    }
}
