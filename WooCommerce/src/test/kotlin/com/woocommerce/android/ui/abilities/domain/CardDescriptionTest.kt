package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.woocommerce.android.ui.abilities.domain.CardDescription.Action
import com.woocommerce.android.ui.abilities.domain.CardDescription.Field
import com.woocommerce.android.ui.abilities.domain.CardDescription.ItemList
import com.woocommerce.android.ui.abilities.domain.CardDescription.Type
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class CardDescriptionTest {
    @Test
    fun `given a store with two descriptions, when parse, then returns only those categories`() {
        // WHEN
        val descriptions = CardDescription.parse(AbilitiesFixtures.categories())

        // THEN
        assertThat(descriptions).containsExactly(
            CardDescription(
                name = "mobile-poc-invoice",
                title = "Invoice",
                fields = listOf(
                    Field(
                        path = "extensions.invoice.status",
                        label = "Status",
                        type = Type.BADGE,
                        values = mapOf(
                            "issued" to "Issued",
                            "pending" to "Sent to tax authority",
                            "accepted" to "Accepted",
                            "cancelled" to "Cancelled",
                        ),
                    ),
                    Field("extensions.invoice.invoice_number", "Invoice number", Type.TEXT, null),
                    Field("extensions.invoice.issued_at", "Issued", Type.DATE, null),
                    Field("extensions.invoice.authority_reference", "Tax authority reference", Type.TEXT, null),
                ),
                lists = emptyList(),
                actions = listOf(
                    Action("mobile-poc/issue-invoice", "Issue invoice", whenEmpty = ACTIVE_NUMBER),
                    Action("mobile-poc/cancel-invoice", "Cancel invoice", whenSet = ACTIVE_NUMBER),
                ),
            ),
            CardDescription(
                name = "mobile-poc-tracking",
                title = "Shipment tracking",
                fields = emptyList(),
                lists = listOf(
                    ItemList(
                        path = "extensions.shipment_tracking.items",
                        titleKey = "tracking_number",
                        subtitleKey = "provider_name",
                        dateKey = "date_shipped",
                        linkKey = "tracking_link",
                        actions = listOf(
                            Action(
                                ability = "mobile-poc/delete-tracking",
                                label = "Delete tracking",
                                input = mapOf("tracking_id" to "tracking_id"),
                            ),
                        ),
                    ),
                ),
                actions = listOf(Action("mobile-poc/add-tracking", "Add tracking")),
            ),
        )
    }

    @Test
    fun `given an unknown or missing version, when parse, then ignores the description`() {
        assertThat(parse(""" "version": 2, "order": { "fields": [ $FIELD ] } """)).isEmpty()
        assertThat(parse(""" "order": { "fields": [ $FIELD ] } """)).isEmpty()
    }

    @Test
    fun `given an unknown type, when parse, then keeps the other fields`() {
        // WHEN
        val descriptions = parse(
            """
            "version": 1,
            "order": { "fields": [
                { "path": "a", "label": "Chart", "type": "chart" },
                { "path": "b", "label": "Odd", "type": {} },
                $FIELD
            ] }
            """
        )

        // THEN
        assertThat(descriptions.single().fields).containsExactly(Field("note", "Note", Type.TEXT, null))
    }

    @Test
    fun `given only an action, when parse, then keeps the description`() {
        // WHEN
        val descriptions = parse(""" "version": 1, "order": { "actions": [ $ACTION ] } """)

        // THEN
        assertThat(descriptions.single().actions).containsExactly(Action("gift/wrap", "Wrap"))
    }

    @Test
    fun `given broken actions, when parse, then skips them`() {
        // GIVEN
        val broken = listOf(
            """{ "ability": "gift/wrap" }""",
            """{ "label": "Wrap" }""",
            """{ "ability": "../../wc/v3/orders", "label": "Wrap" }""",
            """{ "ability": "gift/wrap", "label": "Wrap", "when_set": [ "note" ] }""",
            """{ "ability": "gift/wrap", "label": "Wrap", "when_empty": "" }""",
            """{ "ability": "gift/wrap", "label": "Wrap", "input": "note" }""",
            """{ "ability": "gift/wrap", "label": "Wrap", "input": { "note": {} } }""",
        )

        broken.forEach { action ->
            // WHEN
            val descriptions = parse(""" "version": 1, "order": { "actions": [ $action, $ACTION ] } """)

            // THEN
            assertThat(descriptions.single().actions)
                .describedAs(action)
                .containsExactly(Action("gift/wrap", "Wrap"))
        }
    }

    @Test
    fun `given nothing the app can show, when parse, then ignores the description`() {
        val orders = listOf(
            "{}",
            "[]",
            "null",
            """{ "fields": [] }""",
            """{ "fields": { "0": $FIELD } }""",
            """{ "fields": [ "note", null, { "label": "No path" }, { "path": "no.label" } ] }""",
            """{ "lists": [ { "path": "items" }, { "path": "items", "item": { "date": "no_title" } } ] }""",
            """{ "lists": [ { "item": { "title": "no_path" } } ] }""",
        )

        orders.forEach { order ->
            assertThat(parse(""" "version": 1, "order": $order """)).describedAs(order).isEmpty()
        }
    }

    private fun parse(wooMobile: String): List<CardDescription> {
        val category = """{ "slug": "gift", "label": "Gift", "meta": { "woo_mobile": { $wooMobile } } }"""
        return CardDescription.parse(JsonArray().apply { add(AbilitiesFixtures.json(category)) })
    }

    private companion object {
        const val ACTIVE_NUMBER = "extensions.invoice.active_number"
        const val ACTION = """{ "ability": "gift/wrap", "label": "Wrap" }"""
        const val FIELD = """{ "path": "note", "label": "Note" }"""
    }
}
