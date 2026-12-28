package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartState
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartStatus
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel.ItemClickedData
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.math.BigDecimal

class WooPosParkCartRequestTest {
    @Test
    fun `given two rows of same product and one variation, when building request, then snapshot has product qty 2 and variation qty 1 in order`() {
        // GIVEN
        val state = cartState(
            simple(itemNumber = 1, id = 10L, name = "Apples"),
            variation(itemNumber = 2, id = 30L, variationId = 31L, name = "Jam - Large"),
            simple(itemNumber = 3, id = 10L, name = "Apples"),
        )

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.snapshot.rows).containsExactly(
            WooPosParkedCartSnapshot.Row.Product(productId = 10L, name = "Apples", quantity = 2),
            WooPosParkedCartSnapshot.Row.Variation(
                productId = 30L,
                variationId = 31L,
                name = "Jam - Large",
                quantity = 1,
            ),
        )
        assertThat(request.itemCount).isEqualTo(3)
        assertThat(request.items).containsExactly(
            ItemClickedData.Product.Simple(10L),
            ItemClickedData.Product.Variation(productId = 30L, id = 31L),
            ItemClickedData.Product.Simple(10L),
        )
    }

    @Test
    fun `given loading and error rows, when building request, then they are excluded`() {
        // GIVEN
        val state = cartState(
            WooPosCartItemViewState.Loading(itemNumber = 1, name = "Loading"),
            simple(itemNumber = 2, id = 10L, name = "Apples"),
            WooPosCartItemViewState.Error(itemNumber = 3, name = "Error", message = "Not found"),
        )

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.snapshot.rows).containsExactly(
            WooPosParkedCartSnapshot.Row.Product(productId = 10L, name = "Apples", quantity = 1),
        )
        assertThat(request.itemCount).isEqualTo(1)
        assertThat(request.items).containsExactly(ItemClickedData.Product.Simple(10L))
    }

    @Test
    fun `given a row still loading, when building request, then canPark is false`() {
        // GIVEN
        val state = cartState(
            simple(itemNumber = 1, id = 10L, name = "Apples"),
            WooPosCartItemViewState.Loading(itemNumber = 2, name = "Loading"),
        )

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.canPark).isFalse()
    }

    @Test
    fun `given only a coupon, when building request, then canPark is false`() {
        // GIVEN
        val state = cartState(
            WooPosCartItemViewState.Coupon(itemNumber = 1, name = "save10", summary = "", id = 5L),
        )

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.canPark).isFalse()
        assertThat(request.isCartEmpty).isFalse()
        assertThat(request.itemCount).isEqualTo(0)
        assertThat(request.snapshot.rows).containsExactly(WooPosParkedCartSnapshot.Row.Coupon(code = "save10"))
    }

    @Test
    fun `given CHECKOUT status, when building request, then canPark is false`() {
        // GIVEN
        val state = cartState(simple(itemNumber = 1, id = 10L, name = "Apples"))
            .copy(cartStatus = WooPosCartStatus.CHECKOUT)

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.canPark).isFalse()
    }

    @Test
    fun `given custom amount 12_5, when building request, then amount is 12_5 string`() {
        // GIVEN
        val state = cartState(
            WooPosCartItemViewState.CustomAmount(
                itemNumber = 1,
                name = "Tip",
                amount = BigDecimal("12.5"),
                formattedAmount = "$12.50",
                isTaxable = true,
            )
        )

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.snapshot.rows).containsExactly(
            WooPosParkedCartSnapshot.Row.CustomAmount(name = "Tip", amount = "12.5", isTaxable = true)
        )
        assertThat(request.itemCount).isEqualTo(1)
        assertThat(request.canPark).isTrue()
    }

    @Test
    fun `given parking disabled, when building request, then canPark is false`() {
        // GIVEN
        val state = cartState(simple(itemNumber = 1, id = 10L, name = "Apples"))

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = false)

        // THEN
        assertThat(request.canPark).isFalse()
    }

    @Test
    fun `given empty cart, when building request, then isCartEmpty is true and canPark is false`() {
        // WHEN
        val request = WooPosCartState().toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.isCartEmpty).isTrue()
        assertThat(request.canPark).isFalse()
        assertThat(request.snapshot.rows).isEmpty()
        assertThat(request.items).isEmpty()
    }

    @Test
    fun `given held order, when building request, then request carries it`() {
        // GIVEN
        val heldOrder = WooPosHeldOrder(id = 55L, total = BigDecimal("9.99"))
        val state = cartState(simple(itemNumber = 1, id = 10L, name = "Apples")).copy(heldOrder = heldOrder)

        // WHEN
        val request = state.toParkCartRequest(isParkingEnabled = true)

        // THEN
        assertThat(request.heldOrder).isEqualTo(heldOrder)
    }

    private fun cartState(vararg items: WooPosCartItemViewState) = WooPosCartState(
        cartStatus = WooPosCartStatus.EDITABLE,
        body = WooPosCartState.Body.WithItems(items.toList()),
    )

    private fun simple(itemNumber: Int, id: Long, name: String) = WooPosCartItemViewState.Product.Simple(
        itemNumber = itemNumber,
        id = id,
        name = name,
        price = "$1.00",
        description = null,
        imageUrl = null,
    )

    private fun variation(itemNumber: Int, id: Long, variationId: Long, name: String) =
        WooPosCartItemViewState.Product.Variation(
            itemNumber = itemNumber,
            id = id,
            variationId = variationId,
            name = name,
            price = "$1.00",
            description = null,
            imageUrl = null,
        )
}
