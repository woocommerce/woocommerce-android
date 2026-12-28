package com.woocommerce.android.ui.woopos.parkedcarts

import com.google.gson.Gson
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.order.LineItem
import org.wordpress.android.fluxc.persistence.entity.OrderEntity
import java.time.Instant
import java.util.Date

class WooPosParkedCartTest {
    private val parkedMeta = meta(WooPosParkedCartMetaKey.PARKED, "1")

    private fun meta(key: String, value: String) = WCMetaData(id = 0L, key = key, value = value)

    private fun order(
        status: String = PARKED_CART_STATUS,
        lineItems: List<LineItem> = emptyList(),
        feeLines: String = ""
    ) = OrderEntity(
        localSiteId = LocalId(1),
        orderId = 7L,
        status = status,
        total = "10.00",
        currency = "USD",
        dateCreated = "2026-12-01T08:00:00Z",
        lineItems = Gson().toJson(lineItems),
        feeLines = feeLines
    )

    @Test
    fun `given no pos_parked meta, when mapping, then null`() = runTest {
        assertThat(WooPosParkedCart.from(order(), emptyList())).isNull()
    }

    @Test
    fun `given status pending, when mapping, then null`() = runTest {
        assertThat(WooPosParkedCart.from(order(status = "pending"), listOf(parkedMeta))).isNull()
    }

    @Test
    fun `given whitespace name, when mapping, then name is null`() = runTest {
        val cart = WooPosParkedCart.from(order(), listOf(parkedMeta, meta(WooPosParkedCartMetaKey.NAME, "   ")))

        assertThat(cart).isNotNull
        assertThat(cart!!.name).isNull()
    }

    @Test
    fun `given parked_at with fractional seconds, when mapping, then parsed`() = runTest {
        val cart = WooPosParkedCart.from(
            order(),
            listOf(parkedMeta, meta(WooPosParkedCartMetaKey.PARKED_AT, "2026-12-11T09:30:00.123Z"))
        )

        assertThat(cart!!.parkedAt).isEqualTo(Date.from(Instant.parse("2026-12-11T09:30:00.123Z")))
    }

    @Test
    fun `given missing parked_at, when mapping, then dateCreated`() = runTest {
        val cart = WooPosParkedCart.from(order(), listOf(parkedMeta))

        assertThat(cart!!.parkedAt).isEqualTo(Date.from(Instant.parse("2026-12-01T08:00:00Z")))
    }

    @Test
    fun `given 2 line items qty 2 and 1 and one custom amount row, when mapping, then itemCount 4`() = runTest {
        val snapshot = WooPosParkedCartSnapshot(
            rows = listOf(WooPosParkedCartSnapshot.Row.CustomAmount("Tip", "2.50", false))
        )
        val items = listOf(
            LineItem(name = "A", quantity = 2f),
            LineItem(name = "B", quantity = 1f)
        )

        val cart = WooPosParkedCart.from(
            order(lineItems = items),
            listOf(parkedMeta, meta(WooPosParkedCartMetaKey.CART, snapshot.encode()))
        )

        assertThat(cart!!.itemCount).isEqualTo(4)
        assertThat(cart.itemNames).containsExactly("A", "B")
    }
}
