package org.wordpress.android.fluxc.model.order

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.order.AdditionalCheckoutFields.Field

class AdditionalCheckoutFieldsTest {
    @Test
    fun `given a full payload, when fromJson, then all groups are parsed`() {
        val json = """
            {
              "billing": [{"id": "ns/floor", "label": "Floor", "type": "select", "value": "First", "raw_value": "1"}],
              "shipping": [{"id": "ns/floor", "label": "Floor", "type": "select", "value": "Ground", "raw_value": "0"}],
              "contact": [{"id": "ns/gift", "label": "Gift wrap", "type": "checkbox", "value": "Yes", "raw_value": true}],
              "order": [{"id": "ns/notes", "label": "Delivery notes", "type": "text", "value": "Leave at door"}]
            }
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result).isEqualTo(
            AdditionalCheckoutFields(
                billing = listOf(Field(id = "ns/floor", label = "Floor", type = "select", value = "First")),
                shipping = listOf(Field(id = "ns/floor", label = "Floor", type = "select", value = "Ground")),
                contact = listOf(Field(id = "ns/gift", label = "Gift wrap", type = "checkbox", value = "Yes")),
                order = listOf(Field(id = "ns/notes", label = "Delivery notes", type = "text", value = "Leave at door")),
            )
        )
    }

    @Test
    fun `given an empty object, when fromJson, then all groups are empty`() {
        val result = AdditionalCheckoutFields.fromJson("{}")

        assertThat(result).isEqualTo(
            AdditionalCheckoutFields(
                billing = emptyList(),
                shipping = emptyList(),
                contact = emptyList(),
                order = emptyList(),
            )
        )
    }

    @Test
    fun `given empty groups, when fromJson, then all groups are empty`() {
        val result = AdditionalCheckoutFields.fromJson(
            """{"billing": [], "shipping": [], "contact": [], "order": []}"""
        )

        assertThat(result?.billing).isEmpty()
        assertThat(result?.shipping).isEmpty()
        assertThat(result?.contact).isEmpty()
        assertThat(result?.order).isEmpty()
    }

    @Test
    fun `given a group is an object, when fromJson, then its values are used as items`() {
        val json = """
            {"order": {"0": {"label": "First", "value": "A"}, "2": {"label": "Second", "value": "B"}}}
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.order?.map { it.label }).containsExactly("First", "Second")
        assertThat(result?.order?.map { it.value }).containsExactly("A", "B")
    }

    @Test
    fun `given a group is null or a string, when fromJson, then that group is empty and others still parse`() {
        val json = """
            {"billing": null, "shipping": "oops", "contact": 5, "order": [{"label": "Notes", "value": "Hi"}]}
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.billing).isEmpty()
        assertThat(result?.shipping).isEmpty()
        assertThat(result?.contact).isEmpty()
        assertThat(result?.order?.single()?.value).isEqualTo("Hi")
    }

    @Test
    fun `given an item is not an object, when fromJson, then only that item is dropped`() {
        val json = """
            {"order": [{"label": "First", "value": "A"}, "oops", 3, null, [], {"label": "Second", "value": "B"}]}
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.order?.map { it.label }).containsExactly("First", "Second")
    }

    @Test
    fun `given value is a number, when fromJson, then value is kept as text`() {
        val result = AdditionalCheckoutFields.fromJson("""{"order": [{"label": "Count", "value": 12.5}]}""")

        assertThat(result?.order?.single()?.value).isEqualTo("12.5")
    }

    @Test
    fun `given value is a boolean, null or an object, when fromJson, then value is null and the item is kept`() {
        val json = """
            {"order": [
              {"label": "Bool", "value": true},
              {"label": "Null", "value": null},
              {"label": "Object", "value": {"a": 1}},
              {"label": "Array", "value": ["a"]}
            ]}
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.order?.map { it.label }).containsExactly("Bool", "Null", "Object", "Array")
        assertThat(result?.order?.map { it.value }).containsOnlyNulls()
    }

    @Test
    fun `given label is a number or an object, when fromJson, then label is text or null`() {
        val json = """{"order": [{"label": 7, "value": "A"}, {"label": {"x": 1}, "value": "B"}]}"""

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.order?.map { it.label }).containsExactly("7", null)
    }

    @Test
    fun `given id and type are not strings, when fromJson, then they are null`() {
        val result = AdditionalCheckoutFields.fromJson(
            """{"order": [{"id": 3, "type": false, "label": "Notes", "value": "Hi"}]}"""
        )

        assertThat(result?.order?.single()).isEqualTo(Field(id = null, label = "Notes", type = null, value = "Hi"))
    }

    @Test
    fun `given raw_value is a string, a boolean or an array, when fromJson, then the item still parses`() {
        val json = """
            {"order": [
              {"label": "S", "value": "Yes", "raw_value": "1"},
              {"label": "B", "value": "No", "raw_value": false},
              {"label": "A", "value": "Red, Blue", "raw_value": ["red", "blue"]}
            ]}
        """.trimIndent()

        val result = AdditionalCheckoutFields.fromJson(json)

        assertThat(result?.order?.map { it.value }).containsExactly("Yes", "No", "Red, Blue")
    }

    @Test
    fun `given an unknown type, when fromJson, then the type is kept as is`() {
        val result = AdditionalCheckoutFields.fromJson(
            """{"contact": [{"type": "color-picker", "label": "Color", "value": "Red"}]}"""
        )

        assertThat(result?.contact?.single()?.type).isEqualTo("color-picker")
    }

    @Test
    fun `given the root is an array, when fromJson, then null is returned`() {
        assertThat(AdditionalCheckoutFields.fromJson("[]")).isNull()
    }

    @Test
    fun `given an empty string, when fromJson, then null is returned`() {
        assertThat(AdditionalCheckoutFields.fromJson("")).isNull()
    }

    @Test
    fun `given the null literal, when fromJson, then null is returned`() {
        assertThat(AdditionalCheckoutFields.fromJson("null")).isNull()
    }

    @Test
    fun `given broken json, when fromJson, then null is returned`() {
        assertThat(AdditionalCheckoutFields.fromJson("""{"order": [{"label": """)).isNull()
    }
}
