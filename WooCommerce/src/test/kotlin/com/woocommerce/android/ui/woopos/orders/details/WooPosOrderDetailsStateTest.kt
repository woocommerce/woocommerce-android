package com.woocommerce.android.ui.woopos.orders.details

import com.woocommerce.android.ui.woopos.orders.OrderStatusColorKey
import com.woocommerce.android.ui.woopos.orders.PosOrderStatus
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.LineItemRow
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.LineItemsState
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.RefundsState
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.TotalsBreakdown
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosOrderDetailsStateTest {
    @Test
    fun `given loaded line items, when image urls requested, then only items with a photo are mapped by item id`() {
        // GIVEN
        val state = loadedState(
            LineItemsState.Loaded(
                listOf(
                    lineItemRow(id = 1L, imageUrl = "https://example.com/belt.png"),
                    lineItemRow(id = 2L, imageUrl = null),
                )
            )
        )

        // WHEN
        val imageUrls = state.itemImageUrls()

        // THEN
        assertThat(imageUrls).isEqualTo(mapOf(1L to "https://example.com/belt.png"))
    }

    @Test
    fun `given line items are loading, when image urls requested, then map is empty`() {
        // GIVEN
        val state = loadedState(LineItemsState.Loading)

        // WHEN
        val imageUrls = state.itemImageUrls()

        // THEN
        assertThat(imageUrls).isEmpty()
    }

    @Test
    fun `given order is not loaded, when image urls requested, then map is empty`() {
        assertThat(WooPosOrderDetailsState.Loading.itemImageUrls()).isEmpty()
    }

    private fun loadedState(lineItems: LineItemsState): WooPosOrderDetailsState {
        val details = Details(
            id = 1L,
            number = "#1",
            dateTime = "Dec 21, 2026",
            customerEmail = null,
            status = PosOrderStatus(text = "Completed", colorKey = OrderStatusColorKey.COMPLETED),
            lineItems = lineItems,
            breakdown = TotalsBreakdown(
                products = "$55.00",
                customAmounts = null,
                discount = null,
                discountCode = null,
                taxes = "$0.00",
                shipping = null,
                refundsState = RefundsState.Loaded(emptyList()),
                netPayment = null,
            ),
            total = "$55.00",
            totalPaid = "$55.00",
            paymentMethodTitle = null,
        )
        return WooPosOrderDetailsState.Loaded(
            details = details,
            dialogState = WooPosOrderDetailsState.DialogState.Hidden,
        )
    }

    private fun lineItemRow(id: Long, imageUrl: String?) = LineItemRow(
        id = id,
        name = "Belt",
        attributesDescription = null,
        qtyAndUnitPrice = "1 x $55.00",
        lineTotal = "$55.00",
        imageUrl = imageUrl,
    )
}
