package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.model.Coupon
import com.woocommerce.android.ui.woopos.common.data.WooPosGetCouponByCode
import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetVariationById
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel
import com.woocommerce.android.ui.woopos.util.generateWooPosProduct
import com.woocommerce.android.ui.woopos.util.generateWooPosVariation
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.math.BigDecimal

class WooPosParkedCartResolverTest {
    private val product = generateWooPosProduct(productId = 1L, productName = "Prod")
    private val variation = generateWooPosVariation(remoteVariationId = 3L, remoteProductId = 2L)
    private val parent = generateWooPosProduct(
        productId = 2L,
        productName = "Parent",
        productType = WooPosProductModel.WooPosProductType.Variable
    )
    private val coupon = Coupon(
        1L,
        "SAVE",
        productIds = emptyList(),
        categoryIds = emptyList(),
        restrictions = Coupon.CouponRestrictions(
            excludedProductIds = emptyList(),
            excludedCategoryIds = emptyList(),
            restrictedEmails = emptyList()
        )
    )

    private val getProductById: WooPosGetProductById = mock()
    private val getVariationById: WooPosGetVariationById = mock()
    private val getCouponByCode: WooPosGetCouponByCode = mock()

    private val resolver = WooPosParkedCartResolver(getProductById, getVariationById, getCouponByCode)

    private fun snapshot(vararg rows: WooPosParkedCartSnapshot.Row) = WooPosParkedCartSnapshot(rows = rows.toList())

    @Test
    fun `given all items exist, when resolving, then rows in snapshot order`() = runTest {
        whenever(getProductById(1L)).thenReturn(product)
        whenever(getVariationById(2L, 3L)).thenReturn(variation)
        whenever(getProductById(2L)).thenReturn(parent)
        whenever(getCouponByCode("SAVE")).thenReturn(Result.success(coupon))

        val result = resolver.resolve(
            snapshot(
                WooPosParkedCartSnapshot.Row.Coupon("SAVE"),
                WooPosParkedCartSnapshot.Row.Variation(2L, 3L, "Var", 4),
                WooPosParkedCartSnapshot.Row.Product(1L, "Prod", 2),
                WooPosParkedCartSnapshot.Row.CustomAmount("Tip", "1.00", true)
            )
        )

        assertThat(result?.rows).containsExactly(
            WooPosResolvedCartRow.Coupon(coupon),
            WooPosResolvedCartRow.Variation(variation, parent, 4),
            WooPosResolvedCartRow.Product(product, 2),
            WooPosResolvedCartRow.CustomAmount("Tip", BigDecimal("1.00"), true)
        )
        assertThat(result?.missingCouponCodes).isEmpty()
    }

    @Test
    fun `given missing product, when resolving, then Unavailable with saved name and quantity`() = runTest {
        whenever(getProductById(1L)).thenReturn(null)

        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.Product(1L, "Prod", 3)))

        assertThat(result?.rows).containsExactly(WooPosResolvedCartRow.Unavailable("Prod", 3))
    }

    @Test
    fun `given missing variation, when resolving, then Unavailable`() = runTest {
        whenever(getVariationById(2L, 3L)).thenReturn(null)

        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.Variation(2L, 3L, "Var", 1)))

        assertThat(result?.rows).containsExactly(WooPosResolvedCartRow.Unavailable("Var", 1))
    }

    @Test
    fun `given missing coupon, when resolving, then dropped and code in missingCouponCodes`() = runTest {
        whenever(getCouponByCode("GONE")).thenReturn(Result.success(null))

        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.Coupon("GONE")))

        assertThat(result?.rows).isEmpty()
        assertThat(result?.missingCouponCodes).containsExactly("GONE")
    }

    @Test
    fun `given custom amount 2_50, when resolving, then BigDecimal 2_50`() = runTest {
        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.CustomAmount("Fee", "2.50", false)))

        assertThat(result?.rows).containsExactly(WooPosResolvedCartRow.CustomAmount("Fee", BigDecimal("2.50"), false))
    }

    @Test
    fun `given unparsable custom amount, when resolving, then resolve returns null`() = runTest {
        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.CustomAmount("Fee", "abc", false)))

        assertThat(result).isNull()
    }

    @Test
    fun `given variation found but parent product missing, when resolving, then Unavailable`() = runTest {
        whenever(getVariationById(2L, 3L)).thenReturn(variation)
        whenever(getProductById(2L)).thenReturn(null)

        val result = resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.Variation(2L, 3L, "Var", 2)))

        assertThat(result?.rows).containsExactly(WooPosResolvedCartRow.Unavailable("Var", 2))
    }

    @Test
    fun `given coupon lookup fails, when resolving, then throws IllegalStateException`() = runTest {
        whenever(getCouponByCode("SAVE")).thenReturn(Result.failure(Exception("offline")))

        val thrown = runCatching { resolver.resolve(snapshot(WooPosParkedCartSnapshot.Row.Coupon("SAVE"))) }
            .exceptionOrNull()

        assertThat(thrown).isInstanceOf(IllegalStateException::class.java)
    }
}
