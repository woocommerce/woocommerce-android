package com.woocommerce.android.ui.orders.details.views

internal data class OrderDetailCustomerInfoContent(
    val hasBillingAddress: Boolean,
    val hasBillingContactInfo: Boolean,
    val hasBillingCheckoutFields: Boolean,
    val hasShippingAddress: Boolean,
    val hasShippingCheckoutFields: Boolean,
    val hasCustomerNote: Boolean,
    val isVirtualOrder: Boolean,
) {
    val hasBillingContent: Boolean
        get() = hasBillingAddress || hasBillingContactInfo || hasBillingCheckoutFields

    // Virtual orders don't display the shipping section, so their shipping fields don't count
    val hasShippingContent: Boolean
        get() = hasShippingAddress || (!isVirtualOrder && hasShippingCheckoutFields)

    fun shouldHideCard(isReadOnly: Boolean): Boolean =
        isReadOnly && !hasBillingContent && !hasShippingContent && !hasCustomerNote
}

internal enum class CheckoutFieldTemplatePart { LABEL, VALUE }

internal data class CheckoutFieldTemplateSlot(
    val part: CheckoutFieldTemplatePart,
    val start: Int,
    val end: Int,
)

private const val LABEL_PLACEHOLDER = "%1${'$'}s"
private const val VALUE_PLACEHOLDER = "%2${'$'}s"

/**
 * Returns the label and value placeholder positions, last one first, so replacing them in that order keeps
 * the earlier positions valid. Returns null when the template is missing either placeholder.
 */
internal fun checkoutFieldTemplateSlots(template: String): List<CheckoutFieldTemplateSlot>? {
    val labelStart = template.indexOf(LABEL_PLACEHOLDER)
    val valueStart = template.indexOf(VALUE_PLACEHOLDER)
    if (labelStart < 0 || valueStart < 0) return null
    return listOf(
        CheckoutFieldTemplateSlot(CheckoutFieldTemplatePart.LABEL, labelStart, labelStart + LABEL_PLACEHOLDER.length),
        CheckoutFieldTemplateSlot(CheckoutFieldTemplatePart.VALUE, valueStart, valueStart + VALUE_PLACEHOLDER.length),
    ).sortedByDescending { it.start }
}
