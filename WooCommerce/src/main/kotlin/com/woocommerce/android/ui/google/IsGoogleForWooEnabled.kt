package com.woocommerce.android.ui.google

import com.google.gson.Gson
import com.woocommerce.android.extensions.isVersionAtLeast
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.WCSSRModelCachingFetcher
import org.wordpress.android.fluxc.model.plugin.findPlugin
import org.wordpress.android.fluxc.network.rest.wpcom.wc.system.WCSystemPluginResponse.SystemPluginModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.system.toDomainModel
import org.wordpress.android.fluxc.store.WooCommerceStore.WooPlugin.GOOGLE_ADS
import javax.inject.Inject

class IsGoogleForWooEnabled @Inject constructor(
    private val selectedSite: SelectedSite,
    private val googleRepository: GoogleRepository,
    private val ssrFetcher: WCSSRModelCachingFetcher,
    private val gson: Gson
) {

    companion object {
        private const val GOOGLE_FOR_WOO_PLUGIN_MIN_VERSION = "2.7.7"
    }

    suspend operator fun invoke(): Boolean {
        val site = selectedSite.get()
        val result = ssrFetcher.load(site)

        if (!result.isError) {
            result.model?.let { ssr ->
                if (isGoogleForWooPluginEligible(site.id, ssr.activePlugins)) {
                    return googleRepository.isGoogleAdsAccountConnected()
                }
            }
        }
        return false
    }

    private fun isGoogleForWooPluginEligible(siteId: Int, activePlugins: String?): Boolean =
        gson.fromJson(activePlugins, Array<SystemPluginModel>::class.java)
            ?.map { it.toDomainModel(siteId) }
            ?.findPlugin(GOOGLE_ADS.pluginName)
            ?.version?.isVersionAtLeast(GOOGLE_FOR_WOO_PLUGIN_MIN_VERSION) == true
}
