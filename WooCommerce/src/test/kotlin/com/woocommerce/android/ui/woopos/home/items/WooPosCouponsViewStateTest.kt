package com.woocommerce.android.ui.woopos.home.items

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosCouponsViewStateTest {
    @Test
    fun `when coupons are loaded, then a coupon can be created`() {
        assertThat(WooPosCouponsViewState.Content(items = emptyList()).canCreateCoupon).isTrue()
    }

    @Test
    fun `when there are no coupons, then a coupon can be created`() {
        assertThat(WooPosCouponsViewState.Empty().canCreateCoupon).isTrue()
    }

    @Test
    fun `when coupons are loading, then a coupon cannot be created`() {
        assertThat(WooPosCouponsViewState.Loading().canCreateCoupon).isFalse()
    }

    @Test
    fun `when coupons failed to load, then a coupon cannot be created`() {
        assertThat(WooPosCouponsViewState.Error.GenericError().canCreateCoupon).isFalse()
    }

    @Test
    fun `when coupons are disabled, then a coupon cannot be created`() {
        assertThat(WooPosCouponsViewState.Error.CouponsDisabledError().canCreateCoupon).isFalse()
    }
}
