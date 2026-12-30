package com.woocommerce.android.ui.orders.details

import org.wordpress.android.fluxc.model.order.AdditionalCheckoutFields as FluxCAdditionalCheckoutFields

data class AdditionalCheckoutFields(
    val billing: List<AdditionalCheckoutField>,
    val shipping: List<AdditionalCheckoutField>,
    val other: List<AdditionalCheckoutField>
) {
    val isEmpty: Boolean
        get() = billing.isEmpty() && shipping.isEmpty() && other.isEmpty()
}

data class AdditionalCheckoutField(
    val label: String,
    val value: String
)

fun FluxCAdditionalCheckoutFields.toAppModel() = AdditionalCheckoutFields(
    billing = billing.toAppFields(),
    shipping = shipping.toAppFields(),
    other = (contact + order).toAppFields()
)

private fun List<FluxCAdditionalCheckoutFields.Field>.toAppFields(): List<AdditionalCheckoutField> =
    mapNotNull { field ->
        val label = field.label?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val value = field.value?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        AdditionalCheckoutField(label = label, value = value)
    }
