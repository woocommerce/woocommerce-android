package com.woocommerce.android.ui.subscriptions

import com.woocommerce.android.tools.SelectedSite
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.store.WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS
import javax.inject.Inject

class IsEligibleForSubscriptions @Inject constructor(
    private val selectedSite: SelectedSite,
    private val wooCommerceStore: WooCommerceStore
) {
    suspend operator fun invoke(): Boolean = invoke(selectedSite.get())

    suspend operator fun invoke(site: SiteModel): Boolean =
        wooCommerceStore.getSitePlugins(site, listOf(WOO_SUBSCRIPTIONS))[WOO_SUBSCRIPTIONS]?.isActive == true
}
