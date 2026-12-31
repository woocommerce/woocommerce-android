package com.woocommerce.android.util

import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.plugin.SitePluginModel
import org.wordpress.android.fluxc.model.plugin.findPlugin
import org.wordpress.android.fluxc.store.WooCommerceStore
import javax.inject.Inject

class FetchActiveWCPluginVersion @Inject constructor(
    private val wooCommerceStore: WooCommerceStore,
    private val selectedSite: SelectedSite,
) {
    suspend operator fun invoke(): String? = selectedSite.getOrNull()?.let { invoke(it) }

    suspend operator fun invoke(site: SiteModel): String? = withContext(Dispatchers.IO) {
        val fetchSitePluginsResult = wooCommerceStore.fetchSitePlugins(site)

        if (fetchSitePluginsResult.isError) {
            return@withContext null
        }
        val wooPluginInfo = fetchSitePluginsResult.model.getWooPlugin()

        return@withContext wooPluginInfo?.version
    }

    private fun List<SitePluginModel>?.getWooPlugin(): SitePluginModel? =
        this?.findPlugin(WooCommerceStore.WooPlugin.WOO_CORE.pluginName)?.takeIf { it.isActive }
}
