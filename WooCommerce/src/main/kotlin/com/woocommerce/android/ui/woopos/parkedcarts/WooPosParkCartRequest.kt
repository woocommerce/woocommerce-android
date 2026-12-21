package com.woocommerce.android.ui.woopos.parkedcarts

import android.os.Parcelable
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartState
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartStatus
import com.woocommerce.android.ui.woopos.home.cart.toItemClickedDataList
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel.ItemClickedData
import kotlinx.parcelize.Parcelize
import java.math.BigDecimal

/**
 * The order checkout created for the current cart. Like on iOS, it belongs to that cart only, so the cart drops it
 * as soon as a row is added or removed.
 */
@Parcelize
data class WooPosHeldOrder(val id: Long, val total: BigDecimal) : Parcelable

@Parcelize
data class WooPosParkCartRequest(
    val items: List<ItemClickedData>,
    val snapshot: WooPosParkedCartSnapshot,
    val itemCount: Int,
    val heldOrder: WooPosHeldOrder?,
    val isCartEmpty: Boolean,
    val canPark: Boolean,
) : Parcelable

fun WooPosCartState.toParkCartRequest(isParkingEnabled: Boolean): WooPosParkCartRequest {
    val cartItems = (body as? WooPosCartState.Body.WithItems)?.itemsInCart.orEmpty()
    val parkableItems = cartItems.filter {
        it is WooPosCartItemViewState.Product || it is WooPosCartItemViewState.CustomAmount
    }
    return WooPosParkCartRequest(
        items = toItemClickedDataList(),
        snapshot = WooPosParkedCartSnapshot(rows = cartItems.toSnapshotRows()),
        itemCount = parkableItems.size,
        heldOrder = heldOrder,
        isCartEmpty = cartItems.isEmpty(),
        // A row still loading is not in the snapshot yet, and parking clears the cart, so it would be lost.
        canPark = isParkingEnabled &&
            cartStatus == WooPosCartStatus.EDITABLE &&
            parkableItems.isNotEmpty() &&
            cartItems.none { it is WooPosCartItemViewState.Loading },
    )
}

/**
 * The request the cart publishes once it is back to editable after checkout: only [canPark] changes. A request exists
 * only while parking is enabled, so the rule in [toParkCartRequest] reduces to having a parkable row.
 */
fun WooPosParkCartRequest.afterLeavingCheckout(): WooPosParkCartRequest = copy(canPark = itemCount > 0)

// The cart keeps one row per unit, while the snapshot stores quantities, so units of the same product or variation
// are grouped into the row where that product first appears.
private fun List<WooPosCartItemViewState>.toSnapshotRows(): List<WooPosParkedCartSnapshot.Row> {
    val rows = mutableListOf<WooPosParkedCartSnapshot.Row>()
    val productRowIndexes = mutableMapOf<Pair<Long, Long?>, Int>()
    forEach { item ->
        when (item) {
            is WooPosCartItemViewState.Product.Simple -> rows.addOrIncrement(productRowIndexes, item.id to null) {
                WooPosParkedCartSnapshot.Row.Product(productId = item.id, name = item.name, quantity = 1)
            }

            is WooPosCartItemViewState.Product.Variation ->
                rows.addOrIncrement(productRowIndexes, item.id to item.variationId) {
                    WooPosParkedCartSnapshot.Row.Variation(
                        productId = item.id,
                        variationId = item.variationId,
                        name = item.name,
                        quantity = 1,
                    )
                }

            is WooPosCartItemViewState.Coupon -> rows.add(WooPosParkedCartSnapshot.Row.Coupon(code = item.name))
            is WooPosCartItemViewState.CustomAmount -> rows.add(
                WooPosParkedCartSnapshot.Row.CustomAmount(
                    name = item.name,
                    amount = item.amount.toPlainString(),
                    isTaxable = item.isTaxable,
                )
            )

            is WooPosCartItemViewState.Loading,
            is WooPosCartItemViewState.Error -> Unit
        }
    }
    return rows
}

private fun MutableList<WooPosParkedCartSnapshot.Row>.addOrIncrement(
    indexes: MutableMap<Pair<Long, Long?>, Int>,
    key: Pair<Long, Long?>,
    newRow: () -> WooPosParkedCartSnapshot.Row,
) {
    val index = indexes[key]
    if (index == null) {
        indexes[key] = size
        add(newRow())
        return
    }
    this[index] = when (val row = this[index]) {
        is WooPosParkedCartSnapshot.Row.Product -> row.copy(quantity = row.quantity + 1)
        is WooPosParkedCartSnapshot.Row.Variation -> row.copy(quantity = row.quantity + 1)
        else -> row
    }
}
