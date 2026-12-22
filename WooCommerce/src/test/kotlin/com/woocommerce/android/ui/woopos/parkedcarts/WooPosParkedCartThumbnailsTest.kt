package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.ui.woopos.common.data.WooPosVariation
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel
import com.woocommerce.android.ui.woopos.home.items.products.WooPosCatalogItems
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsInDbDataSource
import com.woocommerce.android.ui.woopos.util.generateWooPosProduct
import com.woocommerce.android.ui.woopos.util.generateWooPosVariation
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.Date

class WooPosParkedCartThumbnailsTest {
    private val catalog: WooPosProductsInDbDataSource = mock()
    private val thumbnails = WooPosParkedCartThumbnails(catalog)

    @Test
    fun `given one product, when looking up, then returns its image`() = runTest {
        // GIVEN
        givenCatalog(products = listOf(product(1L, "https://a.test/p1.jpg")))

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/p1.jpg")))
    }

    @Test
    fun `given coupons and custom amounts, when looking up, then uses the product rows in cart order`() =
        runTest {
            // GIVEN
            givenCatalog(products = listOf(product(1L, "https://a.test/p1.jpg"), product(2L, "https://a.test/p2.jpg")))
            val cart = cart(
                10L,
                WooPosParkedCartSnapshot.Row.Coupon("SAVE"),
                WooPosParkedCartSnapshot.Row.CustomAmount("Tip", "1.00", true),
                productRow(2L),
                productRow(1L),
            )

            // WHEN
            val result = thumbnails(listOf(cart))

            // THEN
            assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/p2.jpg", "https://a.test/p1.jpg")))
            verify(catalog).getProductsAndVariationsByIds(setOf(2L, 1L), emptySet())
        }

    @Test
    fun `given variation with its own image, when looking up, then returns the variation image`() = runTest {
        // GIVEN
        givenCatalog(
            products = listOf(product(2L, "https://a.test/parent.jpg")),
            variations = listOf(variation(3L, "https://a.test/v3.jpg")),
        )

        // WHEN
        val result = thumbnails(listOf(cart(10L, variationRow(2L, 3L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/v3.jpg")))
    }

    @Test
    fun `given variation without an image, when looking up, then returns the parent product image`() = runTest {
        // GIVEN
        givenCatalog(
            products = listOf(product(2L, "https://a.test/parent.jpg")),
            variations = listOf(variation(3L, null)),
        )

        // WHEN
        val result = thumbnails(listOf(cart(10L, variationRow(2L, 3L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/parent.jpg")))
    }

    @Test
    fun `given variation missing from the catalog, when looking up, then returns the parent product image`() =
        runTest {
            // GIVEN
            givenCatalog(products = listOf(product(2L, "https://a.test/parent.jpg")))

            // WHEN
            val result = thumbnails(listOf(cart(10L, variationRow(2L, 3L))))

            // THEN
            assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/parent.jpg")))
        }

    @Test
    fun `given product missing from the catalog, when looking up, then the cart shows a placeholder`() = runTest {
        // GIVEN
        givenCatalog()

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf(null)))
    }

    @Test
    fun `given product without an image, when looking up, then the cart shows a placeholder`() = runTest {
        // GIVEN
        givenCatalog(products = listOf(product(1L, null)))

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf(null)))
    }

    @Test
    fun `given more than four products with images, when looking up, then returns the first four`() = runTest {
        // GIVEN
        givenCatalog(products = (1L..5L).map { product(it, "https://a.test/p$it.jpg") })

        // WHEN
        val result = thumbnails(listOf(cart(10L, *(1L..5L).map { productRow(it) }.toTypedArray())))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to (1L..4L).map { "https://a.test/p$it.jpg" }))
    }

    @Test
    fun `given some products without images, when looking up, then images come before placeholders`() = runTest {
        // GIVEN
        givenCatalog(
            products = listOf(
                product(1L, null),
                product(2L, "https://a.test/p2.jpg"),
                product(3L, null),
                product(4L, "https://a.test/p4.jpg"),
            )
        )

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L), productRow(2L), productRow(3L), productRow(4L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/p2.jpg", "https://a.test/p4.jpg", null, null)))
    }

    @Test
    fun `given no product has an image, when looking up, then returns placeholders up to four`() = runTest {
        // GIVEN
        givenCatalog()

        // WHEN
        val result = thumbnails(listOf(cart(10L, *(1L..5L).map { productRow(it) }.toTypedArray())))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf(null, null, null, null)))
    }

    @Test
    fun `given two rows share an image, when looking up, then shows it once`() = runTest {
        // GIVEN
        givenCatalog(
            products = listOf(product(2L, "https://a.test/parent.jpg")),
            variations = listOf(variation(3L, null), variation(4L, null)),
        )

        // WHEN
        val result = thumbnails(listOf(cart(10L, variationRow(2L, 3L), variationRow(2L, 4L))))

        // THEN
        assertThat(result).isEqualTo(mapOf(10L to listOf("https://a.test/parent.jpg", null)))
    }

    @Test
    fun `given the lookup fails, when looking up, then no cart has an image`() = runTest {
        // GIVEN
        whenever(catalog.getProductsAndVariationsByIds(any(), any())).thenReturn(Result.failure(Exception("boom")))

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L))))

        // THEN
        assertThat(result).isEmpty()
    }

    @Test
    fun `given the lookup throws, when looking up, then no cart has an image`() = runTest {
        // GIVEN
        whenever(catalog.getProductsAndVariationsByIds(any(), any())).thenThrow(IllegalStateException("boom"))

        // WHEN
        val result = thumbnails(listOf(cart(10L, productRow(1L))))

        // THEN
        assertThat(result).isEmpty()
    }

    @Test
    fun `given several carts, when looking up, then queries the catalog once for all product rows`() = runTest {
        // GIVEN
        givenCatalog(
            products = listOf(product(1L, "https://a.test/p1.jpg"), product(2L, "https://a.test/parent.jpg")),
            variations = listOf(variation(3L, "https://a.test/v3.jpg")),
        )
        val carts = listOf(
            cart(10L, productRow(1L), productRow(5L)),
            cart(11L, variationRow(2L, 3L)),
            cart(12L, productRow(1L)),
        )

        // WHEN
        val result = thumbnails(carts)

        // THEN
        assertThat(result).isEqualTo(
            mapOf(
                10L to listOf("https://a.test/p1.jpg", null),
                11L to listOf("https://a.test/v3.jpg"),
                12L to listOf("https://a.test/p1.jpg"),
            )
        )
        verify(catalog, times(1)).getProductsAndVariationsByIds(setOf(1L, 5L, 2L), setOf(3L))
    }

    @Test
    fun `given no cart has a product row, when looking up, then the catalog is not queried`() = runTest {
        // GIVEN
        val carts = listOf(
            cart(10L, WooPosParkedCartSnapshot.Row.Coupon("SAVE")),
            cart(11L, WooPosParkedCartSnapshot.Row.CustomAmount("Tip", "1.00", true)),
            cart(12L).copy(snapshot = SnapshotResult.Unreadable),
        )

        // WHEN
        val result = thumbnails(carts)

        // THEN
        assertThat(result).isEmpty()
        verifyNoInteractions(catalog)
    }

    private suspend fun givenCatalog(
        products: List<WooPosProductModel> = emptyList(),
        variations: List<WooPosVariation> = emptyList(),
    ) {
        whenever(catalog.getProductsAndVariationsByIds(any(), any()))
            .thenReturn(Result.success(WooPosCatalogItems(products, variations)))
    }

    private fun product(id: Long, imageUrl: String?): WooPosProductModel = generateWooPosProduct(
        productId = id,
        images = listOfNotNull(
            imageUrl?.let { WooPosProductModel.WooPosProductImage(id = id, url = it, name = "", alt = null) }
        )
    )

    private fun variation(id: Long, imageUrl: String?): WooPosVariation = generateWooPosVariation(
        remoteVariationId = id,
        image = imageUrl?.let { WooPosVariation.WooPosVariationImage(it) }
    )

    private fun productRow(productId: Long) = WooPosParkedCartSnapshot.Row.Product(productId, "Product", 1)

    private fun variationRow(productId: Long, variationId: Long) =
        WooPosParkedCartSnapshot.Row.Variation(productId, variationId, "Variation", 1)

    private fun cart(id: Long, vararg rows: WooPosParkedCartSnapshot.Row) = WooPosParkedCart(
        id = id,
        name = null,
        parkedAt = Date(0L),
        total = "1.00",
        currency = "USD",
        itemNames = emptyList(),
        itemCount = rows.size,
        snapshot = SnapshotResult.Success(WooPosParkedCartSnapshot(rows = rows.toList())),
    )
}
