package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.ui.woopos.home.items.products.WooPosCatalogItems
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsInDbDataSource
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Finds images for each parked cart's products and variations in the local catalog, the same source the resolver
 * restores carts from.
 */
class WooPosParkedCartThumbnails @Inject constructor(
    private val catalog: WooPosProductsInDbDataSource,
) {
    /**
     * Returns up to four tiles by parked cart ID: product images first, in cart order and without repeats, then null
     * placeholders for the cart's other products. Carts without products are left out.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend operator fun invoke(carts: List<WooPosParkedCart>): Map<Long, List<String?>> {
        val productRows = carts.mapNotNull { cart ->
            val snapshot = (cart.snapshot as? SnapshotResult.Success)?.snapshot ?: return@mapNotNull null
            snapshot.rows.filter { it.isProductOrVariation }.takeIf { it.isNotEmpty() }?.let { cart.id to it }
        }.toMap()
        if (productRows.isEmpty()) return emptyMap()

        val productIds = mutableSetOf<Long>()
        val variationIds = mutableSetOf<Long>()
        productRows.values.flatten().forEach { row ->
            when (row) {
                is WooPosParkedCartSnapshot.Row.Product -> productIds += row.productId
                is WooPosParkedCartSnapshot.Row.Variation -> {
                    // The parent is fetched too, for its image when the variation has none.
                    productIds += row.productId
                    variationIds += row.variationId
                }
                is WooPosParkedCartSnapshot.Row.Coupon, is WooPosParkedCartSnapshot.Row.CustomAmount -> Unit
            }
        }

        // A thumbnail is decoration, so any failure only leaves the placeholder.
        val items = try {
            catalog.getProductsAndVariationsByIds(productIds, variationIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }.getOrElse {
            WooLog.e(WooLog.T.POS, "Failed to look up parked cart thumbnails: ${it.message}")
            return emptyMap()
        }
        return productRows.mapValues { (_, rows) ->
            val tileCount = minOf(rows.size, MAX_TILES)
            val images: List<String?> = rows.mapNotNull { imageUrl(it, items) }.distinct().take(tileCount)
            images + List(tileCount - images.size) { null }
        }
    }

    private fun imageUrl(row: WooPosParkedCartSnapshot.Row, items: WooPosCatalogItems): String? {
        fun productImage(id: Long) = items.products.firstOrNull { it.remoteId == id }?.firstImageUrl
        return when (row) {
            is WooPosParkedCartSnapshot.Row.Product -> productImage(row.productId)
            is WooPosParkedCartSnapshot.Row.Variation ->
                items.variations.firstOrNull { it.remoteVariationId == row.variationId }?.image?.source
                    ?.takeIf { it.isNotBlank() }
                    ?: productImage(row.productId)
            is WooPosParkedCartSnapshot.Row.Coupon, is WooPosParkedCartSnapshot.Row.CustomAmount -> null
        }?.takeIf { it.isNotBlank() }
    }

    private val WooPosParkedCartSnapshot.Row.isProductOrVariation: Boolean
        get() = this is WooPosParkedCartSnapshot.Row.Product || this is WooPosParkedCartSnapshot.Row.Variation

    private companion object {
        const val MAX_TILES = 4
    }
}
