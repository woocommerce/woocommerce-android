package com.woocommerce.android.ui.orders.details.views

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class OrderDetailCustomerInfoContentTest {
    private val emptyContent = OrderDetailCustomerInfoContent(
        hasBillingAddress = false,
        hasBillingContactInfo = false,
        hasBillingCheckoutFields = false,
        hasShippingAddress = false,
        hasShippingCheckoutFields = false,
        hasCustomerNote = false,
        isVirtualOrder = false,
    )

    @Test
    fun `given only billing checkout fields, when shouldHideCard in read-only, then card is shown`() {
        val content = emptyContent.copy(hasBillingCheckoutFields = true)

        val result = content.shouldHideCard(isReadOnly = true)

        assertThat(result).isFalse()
    }

    @Test
    fun `given virtual order with only shipping checkout fields, when shouldHideCard in read-only, then card is hidden`() {
        val content = emptyContent.copy(hasShippingCheckoutFields = true, isVirtualOrder = true)

        val result = content.shouldHideCard(isReadOnly = true)

        assertThat(result).isTrue()
    }

    @Test
    fun `given non-virtual order with only shipping checkout fields, when shouldHideCard in read-only, then card is shown`() {
        val content = emptyContent.copy(hasShippingCheckoutFields = true)

        val result = content.shouldHideCard(isReadOnly = true)

        assertThat(result).isFalse()
    }

    @Test
    fun `given all content empty, when shouldHideCard in read-only, then card is hidden`() {
        val result = emptyContent.shouldHideCard(isReadOnly = true)

        assertThat(result).isTrue()
    }

    @Test
    fun `given all content empty, when shouldHideCard in editable mode, then card is shown`() {
        val result = emptyContent.shouldHideCard(isReadOnly = false)

        assertThat(result).isFalse()
    }

    @Test
    fun `given virtual order with only shipping checkout fields, when hasShippingContent, then returns false`() {
        val content = emptyContent.copy(hasShippingCheckoutFields = true, isVirtualOrder = true)

        assertThat(content.hasShippingContent).isFalse()
    }

    @Test
    fun `given virtual order with shipping address, when hasShippingContent, then returns true`() {
        val content = emptyContent.copy(hasShippingAddress = true, isVirtualOrder = true)

        assertThat(content.hasShippingContent).isTrue()
    }

    @Test
    fun `given template with label before value, when filling slots, then label and value land in place`() {
        val result = fillTemplate("%1\$s: %2\$s", label = "VAT", value = "PL123")

        assertThat(result).isEqualTo("VAT: PL123")
    }

    @Test
    fun `given template with value before label, when filling slots, then label and value land in place`() {
        val result = fillTemplate("%2\$s (%1\$s)", label = "VAT", value = "PL123")

        assertThat(result).isEqualTo("PL123 (VAT)")
    }

    @Test
    fun `given template without value placeholder, when checkoutFieldTemplateSlots, then returns null`() {
        val result = checkoutFieldTemplateSlots("%1\$s")

        assertThat(result).isNull()
    }

    private fun fillTemplate(template: String, label: String, value: String): String {
        val slots = requireNotNull(checkoutFieldTemplateSlots(template))
        return StringBuilder(template).apply {
            slots.forEach { slot ->
                val replacement = when (slot.part) {
                    CheckoutFieldTemplatePart.LABEL -> label
                    CheckoutFieldTemplatePart.VALUE -> value
                }
                replace(slot.start, slot.end, replacement)
            }
        }.toString()
    }
}
