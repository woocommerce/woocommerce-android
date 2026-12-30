package com.woocommerce.android.ui.orders.shippinglabels

import com.woocommerce.android.ui.orders.wooshippinglabels.refund.WooShippingLabelRefundFragment
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class ShippingLabelRefundResultKeyTest {
    @Test
    fun `when comparing refund result keys, then legacy and WooShipping screens use different keys`() {
        // Order details listens for both results with different payload types (Boolean vs Long),
        // so a shared key makes the Long handler receive the legacy Boolean and crash.
        assertThat(ShippingLabelRefundFragment.KEY_REFUND_SHIPPING_LABEL_RESULT)
            .isNotEqualTo(WooShippingLabelRefundFragment.KEY_REFUND_SHIPPING_LABEL_RESULT)
    }
}
