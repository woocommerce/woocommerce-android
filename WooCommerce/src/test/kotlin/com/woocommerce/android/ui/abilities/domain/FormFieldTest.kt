package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonObject
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class FormFieldTest {
    @Test
    fun `given the add tracking schema, when formFields, then returns a choice, a text and a date`() {
        // WHEN
        val fields = AbilitiesFixtures.ability("add-tracking").formFields(given = setOf("id")).orEmpty()

        // THEN
        val carrier = fields.first() as FormField.Choice
        assertThat(carrier.label).isEqualTo("Carrier")
        assertThat(carrier.options).hasSize(66).contains(FormField.Option("UPS", "UPS"))
        assertThat(carrier.default).isNull()
        assertThat(fields.drop(1)).containsExactly(
            FormField.Text("tracking_number", "Tracking number", isRequired = true),
            FormField.Date("date_shipped", "Date shipped", isRequired = true, default = "2026-12-08"),
        )
    }

    @Test
    fun `given the issue invoice schema, when formFields, then reads labels, defaults and limits`() {
        // WHEN
        val fields = AbilitiesFixtures.ability("issue-invoice").formFields(given = setOf("id"))

        // THEN
        assertThat(fields).containsExactly(
            FormField.Choice(
                key = "document_type",
                label = "Document type",
                isRequired = false,
                default = "invoice",
                options = listOf(FormField.Option("invoice", "Invoice"), FormField.Option("receipt", "Receipt")),
            ),
            FormField.Text("buyer_tax_id", "Buyer tax ID", isRequired = false, maxLength = 20),
            FormField.Text("note", "Note", isRequired = false, maxLength = 200),
        )
    }

    @Test
    fun `given every input is known, when formFields, then returns no fields`() {
        val ability = AbilitiesFixtures.ability("delete-tracking")

        assertThat(ability.formFields(given = setOf("id", "tracking_id"))).isEmpty()
    }

    @Test
    fun `given no input schema, when formFields, then returns no fields`() {
        val ability = AbilitiesFixtures.ability("delete-tracking").copy(inputSchema = null)

        assertThat(ability.formFields(given = setOf("id"))).isEmpty()
    }

    @Test
    fun `given an input the app can't show, when formFields, then returns null instead of a partial form`() {
        val unsupported = listOf(
            """{ "type": "integer", "title": "Parcels" }""",
            """{ "type": "boolean", "title": "Notify" }""",
            """{ "type": "array", "title": "Items" }""",
            """{ "type": "string", "title": "Pickup", "format": "date-time" }""",
            """{ "type": "string" }""",
            """{ "type": "string", "title": "Size", "enum": [] }""",
            """{ "type": "string", "title": "Size", "oneOf": [ { "enum": [ "s" ] } ] }""",
            "[]",
        )

        unsupported.forEach { assertThat(fields(it)).describedAs(it).isNull() }
    }

    @Test
    fun `given a required input without a schema, when formFields, then returns null`() {
        val schema = AbilitiesFixtures.json("""{ "required": [ "id", "note" ], "properties": {} }""")

        assertThat(ability(schema).formFields(given = setOf("id"))).isNull()
    }

    @Test
    fun `given a default that doesn't fit, when formFields, then ignores it`() {
        val fields = listOf(
            """{ "type": "string", "title": "Size", "enum": [ "s" ], "default": "xl" }""",
            """{ "type": [ "string", "null" ], "title": "Day", "format": "date", "default": "today" }""",
        ).map { fields(it)?.single() }

        assertThat(fields).hasSize(2).allMatch { it != null && it.default == null }
    }

    private fun fields(property: String): List<FormField>? = ability(
        AbilitiesFixtures.json(
            """{ "properties": { "id": { "type": "integer" }, "other": $property } }"""
        )
    ).formFields(given = setOf("id"))

    private fun ability(schema: JsonObject) =
        AbilitiesFixtures.ability("add-tracking").copy(inputSchema = schema)
}
