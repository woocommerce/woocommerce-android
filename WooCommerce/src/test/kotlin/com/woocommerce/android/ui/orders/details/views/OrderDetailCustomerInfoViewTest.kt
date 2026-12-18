package com.woocommerce.android.ui.orders.details.views

import android.view.ContextThemeWrapper
import android.view.View
import android.widget.TextView
import com.woocommerce.android.R
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class OrderDetailCustomerInfoViewTest {
    private val view by lazy {
        OrderDetailCustomerInfoView(ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Woo))
    }

    @Test
    fun `given virtual order was bound, when rebound as non-virtual with shipping field, then shipping field is visible`() {
        val order = OrderTestUtils.generateTestOrder()
        view.updateAdditionalCheckoutFields(
            billing = emptyList(),
            shipping = listOf(AdditionalCheckoutField(label = "Gate code", value = "42"))
        )
        view.updateCustomerInfo(order = order, isVirtualOrder = true, isReadOnly = false)

        view.updateCustomerInfo(order = order, isVirtualOrder = false, isReadOnly = false)

        val shippingSection = view.findViewById<View>(R.id.customerInfo_shippingSection)
        val shippingFields = view.findViewById<TextView>(R.id.customerInfo_shippingCheckoutFields)
        assertThat(shippingSection.visibility).isEqualTo(View.VISIBLE)
        assertThat(shippingFields.visibility).isEqualTo(View.VISIBLE)
        assertThat(shippingFields.text.toString()).contains("Gate code").contains("42")
    }

    @Test
    fun `when the view is inflated, then the shipping checkout fields are outside the tappable shipping address`() {
        val shippingAddressSection = view.findViewById<View>(R.id.customerInfo_shippingAddressSection)
        val shippingFields = view.findViewById<View>(R.id.customerInfo_shippingCheckoutFields)

        assertThat(shippingFields.isDescendantOf(shippingAddressSection)).isFalse()
        assertThat(shippingFields.isDescendantOf(view.findViewById(R.id.customerInfo_shippingSection))).isTrue()
    }

    @Test
    fun `when the view is inflated, then the billing checkout fields are outside the tappable billing address`() {
        val billingAddressSection = view.findViewById<View>(R.id.customerInfo_billingAddressSection)
        val billingFields = view.findViewById<View>(R.id.customerInfo_billingCheckoutFields)

        assertThat(billingFields.isDescendantOf(billingAddressSection)).isFalse()
    }

    private fun View.isDescendantOf(ancestor: View): Boolean =
        generateSequence(parent) { it.parent }.any { it === ancestor }
}
