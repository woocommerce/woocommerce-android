package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonObject
import com.woocommerce.android.ui.abilities.domain.CardDescription.Action
import com.woocommerce.android.ui.abilities.domain.CardDescription.Field
import com.woocommerce.android.ui.abilities.domain.CardDescription.ItemList
import com.woocommerce.android.ui.abilities.domain.CardDescription.Type
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class OrderCardTest {
    private val descriptions = CardDescription.parse(AbilitiesFixtures.categories())

    @Test
    fun `given an order with an invoice and tracking, when toCard, then shows only the described values`() {
        // GIVEN
        val order = AbilitiesFixtures.orderWithInvoiceAndTracking().firstOrder()

        // WHEN
        val cards = descriptions.map { it.toCard(order, ZoneOffset.UTC) }

        // THEN
        assertThat(cards).containsExactly(AbilitiesFixtures.INVOICE_CARD, AbilitiesFixtures.TRACKING_CARD)
    }

    @Test
    fun `given an order without an invoice or tracking, when toCard, then shows only the available actions`() {
        // GIVEN
        val order = AbilitiesFixtures.orderWithoutInvoiceOrTracking().firstOrder()

        // WHEN
        val cards = descriptions.map { it.toCard(order) }

        // THEN
        assertThat(cards.map { it?.actions }).containsExactly(
            listOf(AbilitiesFixtures.ISSUE_INVOICE),
            listOf(AbilitiesFixtures.ADD_TRACKING),
        )
        assertThat(cards).allMatch { it?.rows?.isEmpty() == true && it.items.isEmpty() }
    }

    @Test
    fun `given a condition, when toCard, then shows the action only when it is met`() {
        // GIVEN
        val empty = listOf("null", "[]", "{}", "false", """" """")
        val set = listOf("0", "true", "[ 1 ]", """"1"""")
        val whenEmpty = Action("gift/wrap", "Wrap", whenEmpty = "gift.status")
        val whenSet = Action("gift/unwrap", "Unwrap", whenSet = "gift.status")

        // THEN
        empty.forEach { assertThat(availableActions(it, whenEmpty, whenSet)).describedAs(it).containsExactly("Wrap") }
        set.forEach { assertThat(availableActions(it, whenEmpty, whenSet)).describedAs(it).containsExactly("Unwrap") }
    }

    @Test
    fun `given an item without the mapped value, when toCard, then hides the action on that item only`() {
        // GIVEN
        val order = AbilitiesFixtures.json("""{ "items": [ { "number": "A1", "key": 7 }, { "number": "A2" } ] }""")
        val list = ItemList(
            path = "items",
            titleKey = "number",
            subtitleKey = null,
            dateKey = null,
            linkKey = null,
            actions = listOf(Action("gift/remove", "Remove", input = mapOf("gift_id" to "key"))),
        )

        // WHEN
        val card = CardDescription("gift", "Gift", fields = emptyList(), lists = listOf(list)).toCard(order)

        // THEN
        assertThat(card?.items?.map { it.actions }).containsExactly(
            listOf(OrderCard.Action("gift/remove", "Remove", mapOf("gift_id" to "7"), itemTitle = "A1")),
            emptyList(),
        )
    }

    @Test
    fun `given an order without the described values or actions, when toCard, then returns no card`() {
        // GIVEN
        val orders = listOf(
            AbilitiesFixtures.orderWithoutInvoiceOrTracking().firstOrder(),
            AbilitiesFixtures.orderWithFeatureOff().firstOrder(),
            AbilitiesFixtures.json("""{ "extensions": { "invoice": [], "shipment_tracking": { "items": {} } } }"""),
            AbilitiesFixtures.json("""{ "extensions": { "invoice": { "status": null, "invoice_number": " " } } }"""),
        )

        // WHEN
        val cards = orders.flatMap { order ->
            descriptions.mapNotNull { it.copy(actions = emptyList()).toCard(order) }
        }

        // THEN
        assertThat(cards).isEmpty()
    }

    @Test
    fun `given a badge with labels, when toCard, then hides a value without a label`() {
        // GIVEN
        val field = Field("status", "Status", Type.BADGE, values = mapOf("issued" to "Issued"))

        // THEN
        assertThat(rows(field, """{ "status": "issued" }""")).containsExactly(OrderCard.Row.Badge("Status", "Issued"))
        assertThat(rows(field, """{ "status": "not_issued" }""")).isEmpty()
    }

    @Test
    fun `given a plain date, when toCard, then keeps the day in every time zone`() {
        TIME_ZONES.forEach { zone ->
            assertThat(rows(DATE_FIELD, """{ "date": "2026-12-03" }""", zone))
                .describedAs(zone.id)
                .containsExactly(OrderCard.Row.Date("Date", LocalDate.of(2026, 12, 3)))
        }
    }

    @Test
    fun `given a date with a time, when toCard, then uses the day in the given time zone`() {
        // WHEN
        val days = TIME_ZONES.flatMap { rows(DATE_FIELD, """{ "date": "2026-12-03T11:00:00+00:00" }""", it) }

        // THEN
        assertThat(days).containsExactly(
            OrderCard.Row.Date("Date", LocalDate.of(2026, 12, 2)),
            OrderCard.Row.Date("Date", LocalDate.of(2026, 12, 4)),
        )
    }

    @Test
    fun `given a value that is not a date, when toCard, then hides the row`() {
        assertThat(rows(DATE_FIELD, """{ "date": "next week" }""")).isEmpty()
    }

    @Test
    fun `given incomplete items, when toCard, then keeps what can be shown`() {
        // GIVEN
        val order = AbilitiesFixtures.json(
            """
            { "items": [
                { "number": "A1", "by": "", "on": "soon", "url": "javascript:alert(1)" },
                { "by": "UPS" },
                "text",
                { "number": 42, "url": "http://example.com" }
            ] }
            """
        )
        val list = ItemList("items", titleKey = "number", subtitleKey = "by", dateKey = "on", linkKey = "url")

        // WHEN
        val card = CardDescription("gift", "Gift", fields = emptyList(), lists = listOf(list)).toCard(order)

        // THEN
        assertThat(card?.items).containsExactly(
            OrderCard.Item("A1", subtitle = null, date = null, link = null),
            OrderCard.Item("42", subtitle = null, date = null, link = "http://example.com"),
        )
    }

    private fun rows(field: Field, order: String, zone: ZoneId = ZoneOffset.UTC): List<OrderCard.Row> =
        CardDescription("gift", "Gift", fields = listOf(field), lists = emptyList())
            .toCard(AbilitiesFixtures.json(order), zone)
            ?.rows
            .orEmpty()

    private fun availableActions(status: String, vararg actions: Action): List<String> =
        CardDescription("gift", "Gift", fields = emptyList(), lists = emptyList(), actions = actions.toList())
            .toCard(AbilitiesFixtures.json("""{ "gift": { "status": $status } }"""))
            ?.actions
            .orEmpty()
            .map { it.label }

    private fun JsonObject.firstOrder() = getAsJsonArray("orders").first().asJsonObject

    private companion object {
        val DATE_FIELD = Field("date", "Date", Type.DATE, values = null)
        val TIME_ZONES = listOf(ZoneOffset.ofHours(-12), ZoneOffset.ofHours(14))
    }
}
