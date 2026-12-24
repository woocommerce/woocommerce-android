package com.woocommerce.android.ui.woopos.featureflags

import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource.SyncStrategy
import com.woocommerce.android.ui.woopos.localcatalog.WooPosIsLocalCatalogSupported
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import javax.inject.Inject

/**
 * Parked carts restore products from the local catalog, so they are offered only while it is the active products
 * source. A supported store can still fall back to the remote source for the session (for example when the catalog
 * file is blocked), so both checks are needed. [WooPosIsLocalCatalogSupported] includes the local catalog M1 flag.
 */
class WooPosParkedCartsEnabled @Inject constructor(
    private val featureFlagRepository: FeatureFlagRepository,
    private val isLocalCatalogSupported: WooPosIsLocalCatalogSupported,
    private val productsDataSource: WooPosProductsDataSource,
) {
    suspend operator fun invoke(): Boolean =
        featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_PARKED_CARTS) &&
            productsDataSource.getCurrentSyncStrategyOrNull() == SyncStrategy.LOCAL_CATALOG_FILE &&
            isLocalCatalogSupported()
}
