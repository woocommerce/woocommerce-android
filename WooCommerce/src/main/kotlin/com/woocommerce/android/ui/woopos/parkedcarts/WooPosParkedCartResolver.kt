package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.ui.woopos.common.data.WooPosGetCouponByCode
import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetVariationById
import com.woocommerce.android.ui.woopos.common.data.WooPosVariation
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel
import java.math.BigDecimal
import javax.inject.Inject
import com.woocommerce.android.model.Coupon as CouponModel

sealed class WooPosResolvedCartRow {
    data class Product(val product: WooPosProductModel, val quantity: Int) : WooPosResolvedCartRow()
    data class Variation(
        val variation: WooPosVariation,
        val product: WooPosProductModel,
        val quantity: Int
    ) : WooPosResolvedCartRow()
    data class Coupon(val coupon: CouponModel) : WooPosResolvedCartRow()
    data class CustomAmount(val name: String, val amount: BigDecimal, val isTaxable: Boolean) : WooPosResolvedCartRow()
    data class Unavailable(val name: String, val quantity: Int) : WooPosResolvedCartRow()
}

data class WooPosResolvedParkedCart(
    val rows: List<WooPosResolvedCartRow>,
    val missingCouponCodes: List<String>
)

class WooPosParkedCartResolver @Inject constructor(
    private val getProductById: WooPosGetProductById,
    private val getVariationById: WooPosGetVariationById,
    private val getCouponByCode: WooPosGetCouponByCode,
) {
    /**
     * Returns null when the snapshot holds a value that cannot be restored, such as an unparsable custom amount.
     * Throws [IllegalStateException] when a lookup fails, so the cart is not resumed with items missing.
     */
    suspend fun resolve(snapshot: WooPosParkedCartSnapshot): WooPosResolvedParkedCart? {
        val rows = mutableListOf<WooPosResolvedCartRow>()
        val missingCouponCodes = mutableListOf<String>()

        for (row in snapshot.rows) {
            when (row) {
                is WooPosParkedCartSnapshot.Row.Product -> {
                    val product = getProductById(row.productId)
                    rows += if (product != null) {
                        WooPosResolvedCartRow.Product(product, row.quantity)
                    } else {
                        WooPosResolvedCartRow.Unavailable(row.name, row.quantity)
                    }
                }

                is WooPosParkedCartSnapshot.Row.Variation -> {
                    val variation = getVariationById(row.productId, row.variationId)
                    val parent = getProductById(row.productId)
                    rows += if (variation != null && parent != null) {
                        WooPosResolvedCartRow.Variation(variation, parent, row.quantity)
                    } else {
                        WooPosResolvedCartRow.Unavailable(row.name, row.quantity)
                    }
                }

                is WooPosParkedCartSnapshot.Row.Coupon -> {
                    val coupon = getCouponByCode(row.code).getOrElse {
                        throw IllegalStateException("Looking up a saved cart's coupon failed", it)
                    }
                    if (coupon != null) rows += WooPosResolvedCartRow.Coupon(coupon) else missingCouponCodes += row.code
                }

                is WooPosParkedCartSnapshot.Row.CustomAmount -> {
                    val amount = row.amount.toBigDecimalOrNull() ?: return null
                    rows += WooPosResolvedCartRow.CustomAmount(row.name, amount, row.isTaxable)
                }
            }
        }
        return WooPosResolvedParkedCart(rows, missingCouponCodes)
    }
}
