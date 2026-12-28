package com.woocommerce.android.model

import android.os.Parcelable
import com.woocommerce.android.ui.products.ProductHelper
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.model.refunds.WCRefundModel.WCRefundFeeLine
import org.wordpress.android.fluxc.model.refunds.WCRefundModel.WCRefundItem
import org.wordpress.android.fluxc.model.refunds.WCRefundModel.WCRefundShippingLine
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import java.util.Date

@Parcelize
data class Refund(
    val id: Long,
    val dateCreated: Date,
    val amount: BigDecimal,
    val reason: String?,
    val automaticGatewayRefund: Boolean,
    val items: List<Item>,
    val shippingLines: List<ShippingLine>,
    val feeLines: List<FeeLine>,
    val dateCreatedGmt: Date? = null,
) : Parcelable {
    @Parcelize
    data class Item(
        val productId: Long,
        val quantity: Int,
        val id: Long = 0,
        val name: String = "",
        val variationId: Long = 0,
        val subtotal: BigDecimal = BigDecimal.ZERO,
        val total: BigDecimal = BigDecimal.ZERO,
        val totalTax: BigDecimal = BigDecimal.ZERO,
        val sku: String = "",
        val price: BigDecimal = BigDecimal.ZERO,
        val orderItemId: Long = 0,
        val taxes: List<Order.LineTaxEntry> = emptyList(),
    ) : Parcelable {
        @IgnoredOnParcel
        val uniqueId: Long = ProductHelper.productOrVariationId(productId, variationId)
    }

    @Parcelize
    data class ShippingLine(
        val itemId: Long,
        val methodId: String,
        val methodTitle: String,
        val totalTax: BigDecimal,
        val total: BigDecimal
    ) : Parcelable

    @Parcelize
    data class FeeLine(
        val id: Long,
        val name: String,
        val totalTax: BigDecimal,
        val total: BigDecimal,
    ) : Parcelable

    fun getRefundMethod(
        paymentMethodTitle: String,
        isCashPayment: Boolean,
        defaultValue: String
    ): String {
        return when {
            paymentMethodTitle.isBlank() -> defaultValue
            automaticGatewayRefund || isCashPayment -> paymentMethodTitle
            else -> "$defaultValue - $paymentMethodTitle"
        }
    }
}

fun WCRefundModel.toAppModel(): Refund {
    return Refund(
        id,
        dateCreated,
        amount,
        reason,
        automaticGatewayRefund,
        items.map { it.toAppModel() },
        shippingLineItems.map { it.toAppModel() },
        feeLineItems.map { it.toAppModel() },
        dateCreatedGmt,
    )
}

fun WCRefundItem.toAppModel(): Refund.Item {
    return Refund.Item(
        productId ?: -1,
        -quantity, // WCRefundItem.quantity is NEGATIVE
        itemId,
        name ?: "",
        variationId ?: -1,
        -subtotal, // WCRefundItem.subtotal is NEGATIVE
        -(total ?: BigDecimal.ZERO), // WCRefundItem.total is NEGATIVE
        -totalTax, // WCRefundItem.totalTax is NEGATIVE
        sku ?: "",
        price ?: BigDecimal.ZERO,
        metaData.refundedItemId(),
        taxes.orEmpty().mapNotNull { tax ->
            val rateId = tax.rateId ?: return@mapNotNull null
            Order.LineTaxEntry(rateId, -(tax.total ?: BigDecimal.ZERO)) // WCLineTaxEntry.total is NEGATIVE
        }
    )
}

private const val REFUNDED_ITEM_ID_KEY = "_refunded_item_id"

private fun List<WCMetaData>?.refundedItemId(): Long =
    this?.firstOrNull { it.key == REFUNDED_ITEM_ID_KEY }?.value?.stringValue?.toLongOrNull() ?: -1

fun WCRefundShippingLine.toAppModel(): Refund.ShippingLine {
    return Refund.ShippingLine(
        itemId = metaData.refundedItemId(),
        methodId = methodId ?: "",
        methodTitle = methodTitle ?: "",
        totalTax = -totalTax, // WCRefundShippineLine.totalTax is NEGATIVE
        total = (total) // WCREfundShippingLine.total is NEGATIVE
    )
}

fun WCRefundFeeLine.toAppModel(): Refund.FeeLine {
    return Refund.FeeLine(
        id = metaData.refundedItemId(),
        name = name,
        totalTax = -totalTax, // WCRefundFeeLine.totalTax is NEGATIVE
        total = (total), // WCRefundFeeLine.total is NEGATIVE
    )
}

fun List<Refund>.getRefundedShippingLines(): List<Refund.ShippingLine> =
    flatMap { it.shippingLines }.groupBy { it.itemId }.flatMap { (itemId, shippingLines) ->
        when {
            itemId <= 0 -> shippingLines
            else -> listOf(
                shippingLines.first().copy(
                    total = shippingLines.sumOf { it.total },
                    totalTax = shippingLines.sumOf { it.totalTax }
                )
            )
        }
    }

fun List<Refund>.getNonRefundedProducts(
    products: List<Order.Item>
): List<Order.Item> {
    val leftoverProducts = getMaxRefundQuantities(products).filter { it.value > 0 }
    return products
        .filter { leftoverProducts.contains(it.itemId) }
        .map {
            val newQuantity = leftoverProducts[it.itemId]
            if (newQuantity == it.quantity) return@map it
            val quantity = it.quantity.toBigDecimal()
            val individualProductTax = if (quantity > BigDecimal.ZERO) {
                it.totalTax.divide(quantity, 2, HALF_UP)
            } else {
                BigDecimal.ZERO
            }

            it.copy(
                quantity = newQuantity ?: error("Missing product"),
                total = it.price.times(newQuantity.toBigDecimal()),
                totalTax = individualProductTax.times(newQuantity.toBigDecimal())
            )
        }
}

/*
 * Calculates the max quantity for each item by subtracting the number of already-refunded items
 */
fun List<Refund>.getMaxRefundQuantities(
    products: List<Order.Item>
): Map<Long, Float> {
    return products.mapNotNull { product ->
        val refundedQuantity = refundedItemsOf(product).sumOf { it.quantity }

        val quantityLeftToRefund = product.quantity - refundedQuantity

        if (quantityLeftToRefund > 0) {
            product.itemId to quantityLeftToRefund
        } else {
            null
        }
    }.toMap()
}

/**
 * Refunded items are tied to their order line through `_refunded_item_id`. Refunds without it can only be matched
 * by product, which can't tell apart two lines of the same product.
 */
fun List<Refund>.refundedItemsOf(orderItem: Order.Item): List<Refund.Item> =
    flatMap { it.items }.filter { refundedItem ->
        if (refundedItem.orderItemId > 0) {
            refundedItem.orderItemId == orderItem.itemId
        } else {
            refundedItem.productId == orderItem.productId
        }
    }
