package com.woocommerce.android.ui.google

import com.woocommerce.android.extensions.isVersionAtLeast
import com.woocommerce.android.tools.SelectedSite
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.store.WooCommerceStore.WooPlugin.GOOGLE_ADS
import org.wordpress.android.fluxc.store.matches
import javax.inject.Inject

/**
 * Whether the Google for WooCommerce plugin is active at a supported version and connected to a Google Ads account.
 *
 * The plugin check reads the site plugins stored by [com.woocommerce.android.SiteObserver] on launch and site switch.
 */
class IsGoogleForWooEnabled @Inject constructor(
    private val selectedSite: SelectedSite,
    private val googleRepository: GoogleRepository,
    private val wooCommerceStore: WooCommerceStore
) {

    companion object {
        private const val GOOGLE_FOR_WOO_PLUGIN_MIN_VERSION = "2.7.7"
    }

    suspend operator fun invoke(): Boolean {
        val isPluginEligible = wooCommerceStore.getSitePlugins(selectedSite.get()).any {
            it.isActive && it.matches(GOOGLE_ADS) && it.version.isVersionAtLeast(GOOGLE_FOR_WOO_PLUGIN_MIN_VERSION)
        }

        return isPluginEligible && googleRepository.isGoogleAdsAccountConnected()
    }
}
