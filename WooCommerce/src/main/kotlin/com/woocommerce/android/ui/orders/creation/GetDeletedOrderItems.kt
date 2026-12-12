package com.woocommerce.android.ui.orders.creation

import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.wordpress.android.fluxc.store.WCProductStore
import org.wordpress.android.fluxc.store.WCProductStore.FetchSingleProductPayload
import org.wordpress.android.fluxc.store.WCProductStore.ProductErrorType
import javax.inject.Inject

class GetDeletedOrderItems @Inject constructor(
    private val productStore: WCProductStore,
    private val selectedSite: SelectedSite,
) {
    suspend operator fun invoke(items: List<Order.Item>): List<Order.Item> = coroutineScope {
        items.map { item -> async { item.takeIf { it.isDeleted() } } }.awaitAll().filterNotNull()
    }

    private suspend fun Order.Item.isDeleted(): Boolean {
        val site = selectedSite.get()
        val error = if (isVariation) {
            productStore.fetchSingleVariation(site, productId, variationId).error
        } else {
            productStore.fetchSingleProduct(FetchSingleProductPayload(site, productId)).error
        }
        return error?.type == ProductErrorType.INVALID_PRODUCT_ID
    }
}
