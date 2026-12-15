package com.woocommerce.android.ui.woopos.parkedcarts

import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.persistence.entity.OrderEntity
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Date
import kotlin.math.roundToInt

data class WooPosParkedCart(
    val id: Long,
    val name: String?,
    val parkedAt: Date,
    val total: String,
    val currency: String,
    val itemNames: List<String>,
    val itemCount: Int,
    val snapshot: SnapshotResult
) {
    companion object {
        /**
         * Returns null when the order is not a parked cart: status is not checkout-draft or `pos_parked` is not "1".
         */
        suspend fun from(order: OrderEntity, meta: List<WCMetaData>): WooPosParkedCart? {
            fun metaValue(key: String) = meta.firstOrNull { it.key == key }?.valueAsString

            if (order.status != PARKED_CART_STATUS || metaValue(WooPosParkedCartMetaKey.PARKED) != "1") return null

            val snapshot = WooPosParkedCartSnapshot.decode(metaValue(WooPosParkedCartMetaKey.CART))
            // A readable snapshot tells custom amounts apart from fees added by a plugin
            val customAmountCount = if (snapshot is SnapshotResult.Success) {
                snapshot.snapshot.rows.count { it is WooPosParkedCartSnapshot.Row.CustomAmount }
            } else {
                order.getFeeLineList().size
            }
            val lineItems = order.getLineItemList()

            return WooPosParkedCart(
                id = order.orderId,
                name = metaValue(WooPosParkedCartMetaKey.NAME)?.trim()?.takeIf { it.isNotEmpty() },
                parkedAt = metaValue(WooPosParkedCartMetaKey.PARKED_AT)?.let(::parseDate)
                    ?: parseDate(order.dateCreated)
                    ?: Date(),
                total = order.total,
                currency = order.currency,
                itemNames = lineItems.mapNotNull { it.name },
                itemCount = lineItems.sumOf { (it.quantity ?: 0f).roundToInt() } + customAmountCount,
                snapshot = snapshot
            )
        }

        private fun parseDate(value: String): Date? = try {
            Date.from(Instant.parse(value))
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
