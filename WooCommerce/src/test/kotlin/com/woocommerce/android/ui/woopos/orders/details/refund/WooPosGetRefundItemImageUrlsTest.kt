package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel.WooPosProductImage
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.generateWooPosProduct
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosGetRefundItemImageUrlsTest {
    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val getProductById: WooPosGetProductById = mock()
    private val sut = WooPosGetRefundItemImageUrls(getProductById)

    @Test
    fun `given several units and a product with no photo, when invoked, then photos are mapped by order item`() =
        runTest {
            // GIVEN
            val withPhoto = generateWooPosProduct(
                productId = 10L,
                images = listOf(
                    WooPosProductImage(id = 1L, url = "https://example.com/belt.png", name = "Belt", alt = null)
                ),
            )
            val withoutPhoto = generateWooPosProduct(productId = 20L)
            whenever(getProductById(10L)).thenReturn(withPhoto)
            whenever(getProductById(20L)).thenReturn(withoutPhoto)

            // WHEN
            val result = sut(
                listOf(
                    item(orderItemId = 1L, productId = 10L, rowIndex = 0),
                    item(orderItemId = 1L, productId = 10L, rowIndex = 1),
                    item(orderItemId = 2L, productId = 20L),
                )
            )

            // THEN
            assertThat(result).isEqualTo(mapOf(1L to "https://example.com/belt.png"))
            verify(getProductById).invoke(10L)
        }

    @Test
    fun `given a custom amount, when invoked, then no product is requested`() = runTest {
        // WHEN
        val result = sut(listOf(item(orderItemId = 1L, productId = 0L).copy(isLumpSum = true)))

        // THEN
        assertThat(result).isEmpty()
        verify(getProductById, never()).invoke(any())
    }

    private fun item(orderItemId: Long, productId: Long, rowIndex: Int = 0) = WooPosRefundableItem(
        orderItemId = orderItemId,
        productId = productId,
        variationId = 0,
        name = "Belt",
        unitPrice = BigDecimal.TEN,
        unitTax = BigDecimal.ZERO,
        formattedUnitPrice = "$10.00",
        formattedUnitTax = "$0.00",
        rowIndex = rowIndex,
    )
}
