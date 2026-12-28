package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class WooPosGetRefundItemImageUrls @Inject constructor(
    private val getProductById: WooPosGetProductById,
) {
    suspend operator fun invoke(items: List<WooPosRefundableItem>): Map<Long, String> = coroutineScope {
        items
            .filterNot { it.isLumpSum }
            .distinctBy { it.orderItemId }
            .map { item -> async { imageUrl(item)?.let { item.orderItemId to it } } }
            .awaitAll()
            .filterNotNull()
            .toMap()
    }

    private suspend fun imageUrl(item: WooPosRefundableItem): String? =
        withTimeoutOrNull(LOOKUP_TIMEOUT_MS) { getProductById(item.productId)?.firstImageUrl }

    private companion object {
        const val LOOKUP_TIMEOUT_MS = 2_000L
    }
}
