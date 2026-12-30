package com.woocommerce.android.ui.woopos.parkedcarts.list

import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.parkedcarts.SnapshotResult
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCart
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import java.util.Date

class WooPosParkedCartRowFormatterTest {
    private val resourceProvider: ResourceProvider = mock()
    private val formatPrice: WooPosFormatPrice = mock()
    private val relativeTimeFormatter: WooPosRelativeTimeFormatter = mock()

    private val now = Date(1_765_445_400_000L)
    private val parkedAt = Date(now.time - 25 * 60 * 1000L)

    private val formatter = WooPosParkedCartRowFormatter(
        resourceProvider = resourceProvider,
        formatPrice = formatPrice,
        relativeTimeFormatter = relativeTimeFormatter,
    )

    @Before
    fun setUp() {
        whenever(relativeTimeFormatter.format(parkedAt, now)).thenReturn("25 minutes ago")
        whenever(formatPrice(BigDecimal("12.50"), "USD")).thenReturn("$12.50")
        whenever(resourceProvider.getQuantityString(any(), any(), anyOrNull(), anyOrNull())).thenAnswer {
            val count = it.getArgument<Int>(0)
            if (count == 1) "1 item" else "$count items"
        }
        whenever(resourceProvider.getString(R.string.woopos_parked_carts_row_fallback_title)).thenReturn("Saved cart")
        whenever(resourceProvider.getString(eq(R.string.woopos_parked_carts_row_items_and_more), any(), any(), any()))
            .thenAnswer { "${it.getArgument<Any>(1)}, ${it.getArgument<Any>(2)} +${it.getArgument<Any>(3)} more" }
        // Mirrors the string resource, so the tests check the order the placeholders are filled in.
        whenever(resourceProvider.getString(eq(R.string.woopos_parked_carts_row_count_and_age), any(), any()))
            .thenAnswer { "%1\$s · %2\$s".format(*it.arguments.drop(1).toTypedArray()) }
    }

    @Test
    fun `given name, when formatted, then title is name and item names are on their own line`() {
        // GIVEN
        val cart = cart(name = "Sam", itemNames = listOf("Apples", "Jam"), itemCount = 3)

        // WHEN
        val row = formatter.format(cart, now)

        // THEN
        assertThat(row.id).isEqualTo(7L)
        assertThat(row.title).isEqualTo("Sam")
        assertThat(row.total).isEqualTo("$12.50")
        assertThat(row.itemNames).isEqualTo("Apples, Jam")
        assertThat(row.countAndAge).isEqualTo("3 items · 25 minutes ago")
    }

    @Test
    fun `given 4 items no name, when formatted, then title is Apples, Jam +2 more and no item names line`() {
        // GIVEN
        val cart = cart(itemNames = listOf("Apples", "Jam", "Bread", "Milk"), itemCount = 4)

        // WHEN
        val row = formatter.format(cart, now)

        // THEN
        assertThat(row.title).isEqualTo("Apples, Jam +2 more")
        assertThat(row.itemNames).isNull()
        assertThat(row.countAndAge).isEqualTo("4 items · 25 minutes ago")
    }

    @Test
    fun `given 2 items no name, when formatted, then title is Apples, Jam`() {
        // WHEN
        val row = formatter.format(cart(itemNames = listOf("Apples", "Jam"), itemCount = 2), now)

        // THEN
        assertThat(row.title).isEqualTo("Apples, Jam")
    }

    @Test
    fun `given 1 item, when formatted, then title is Apples and count is singular`() {
        // WHEN
        val row = formatter.format(cart(itemNames = listOf("Apples"), itemCount = 1), now)

        // THEN
        assertThat(row.title).isEqualTo("Apples")
        assertThat(row.countAndAge).isEqualTo("1 item · 25 minutes ago")
    }

    @Test
    fun `given 0 items, when formatted, then title is Saved cart`() {
        // WHEN
        val row = formatter.format(cart(itemNames = emptyList(), itemCount = 0), now)

        // THEN
        assertThat(row.title).isEqualTo("Saved cart")
        assertThat(row.itemNames).isNull()
        assertThat(row.countAndAge).isEqualTo("0 items · 25 minutes ago")
    }

    @Test
    fun `given name and no items, when formatted, then no item names line`() {
        // WHEN
        val row = formatter.format(cart(name = "Sam", itemNames = emptyList(), itemCount = 0), now)

        // THEN
        assertThat(row.title).isEqualTo("Sam")
        assertThat(row.itemNames).isNull()
    }

    @Test
    fun `when formatted, then total is the formatted cart total`() {
        // WHEN
        val row = formatter.format(cart(itemNames = listOf("Denim jacket", "Scarf"), itemCount = 3), now)

        // THEN
        assertThat(row.total).isEqualTo("$12.50")
    }

    private fun cart(name: String? = null, itemNames: List<String>, itemCount: Int) = WooPosParkedCart(
        id = 7L,
        name = name,
        parkedAt = parkedAt,
        total = "12.50",
        currency = "USD",
        itemNames = itemNames,
        itemCount = itemCount,
        snapshot = SnapshotResult.Missing,
    )
}
