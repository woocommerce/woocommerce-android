package com.woocommerce.android.ui.orders.details

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.order.AdditionalCheckoutFields as FluxCAdditionalCheckoutFields

class AdditionalCheckoutFieldsTest {
    @Test
    fun `given billing and shipping fields, when toAppModel, then each group keeps its own fields`() {
        val fields = fluxCFields(
            billing = listOf(field("Floor", "First")),
            shipping = listOf(field("Floor", "Ground")),
        )

        val result = fields.toAppModel()

        assertThat(result.billing).containsExactly(AdditionalCheckoutField("Floor", "First"))
        assertThat(result.shipping).containsExactly(AdditionalCheckoutField("Floor", "Ground"))
    }

    @Test
    fun `given contact and order fields, when toAppModel, then other has contact fields before order fields`() {
        val fields = fluxCFields(
            contact = listOf(field("Gift wrap", "Yes")),
            order = listOf(field("Delivery notes", "Leave at door")),
        )

        val result = fields.toAppModel()

        assertThat(result.other).containsExactly(
            AdditionalCheckoutField("Gift wrap", "Yes"),
            AdditionalCheckoutField("Delivery notes", "Leave at door"),
        )
    }

    @Test
    fun `given items with missing or blank label or value, when toAppModel, then those items are dropped`() {
        val fields = fluxCFields(
            billing = listOf(
                field(label = null, value = "First"),
                field(label = "  ", value = "First"),
                field(label = "Floor", value = null),
                field(label = "Floor", value = " "),
                field(label = "Company", value = "Acme"),
            ),
        )

        val result = fields.toAppModel()

        assertThat(result.billing).containsExactly(AdditionalCheckoutField("Company", "Acme"))
    }

    @Test
    fun `given label and value with surrounding spaces, when toAppModel, then they are trimmed`() {
        val fields = fluxCFields(order = listOf(field(" Delivery notes ", " Leave at door ")))

        val result = fields.toAppModel()

        assertThat(result.other).containsExactly(AdditionalCheckoutField("Delivery notes", "Leave at door"))
    }

    @Test
    fun `given all groups are empty, when toAppModel, then the result is empty`() {
        val result = fluxCFields().toAppModel()

        assertThat(result.isEmpty).isTrue()
    }

    @Test
    fun `given only blank items, when toAppModel, then the result is empty`() {
        val fields = fluxCFields(
            billing = listOf(field("Floor", "")),
            contact = listOf(field("", "Yes")),
        )

        val result = fields.toAppModel()

        assertThat(result.isEmpty).isTrue()
    }

    @Test
    fun `given an order field only, when toAppModel, then the result is not empty`() {
        val fields = fluxCFields(order = listOf(field("Delivery notes", "Leave at door")))

        val result = fields.toAppModel()

        assertThat(result.isEmpty).isFalse()
    }

    private fun fluxCFields(
        billing: List<FluxCAdditionalCheckoutFields.Field> = emptyList(),
        shipping: List<FluxCAdditionalCheckoutFields.Field> = emptyList(),
        contact: List<FluxCAdditionalCheckoutFields.Field> = emptyList(),
        order: List<FluxCAdditionalCheckoutFields.Field> = emptyList(),
    ) = FluxCAdditionalCheckoutFields(
        billing = billing,
        shipping = shipping,
        contact = contact,
        order = order,
    )

    private fun field(label: String?, value: String?) = FluxCAdditionalCheckoutFields.Field(
        id = "namespace/field",
        label = label,
        type = "text",
        value = value,
    )
}
