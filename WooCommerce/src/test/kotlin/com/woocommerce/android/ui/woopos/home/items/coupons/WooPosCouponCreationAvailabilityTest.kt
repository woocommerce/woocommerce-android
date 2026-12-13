package com.woocommerce.android.ui.woopos.home.items.coupons

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosCouponCreationAvailabilityTest {
    private val availability = WooPosCouponCreationAvailability()

    @Test
    fun `when nothing is reported, then coupon creation is not available`() = runTest {
        // THEN
        assertThat(availability.isAvailable.first()).isFalse()
    }

    @Test
    fun `given coupons tab selected, when coupons list is not ready, then coupon creation is not available`() =
        runTest {
            // GIVEN
            availability.onCouponsTabSelectionChanged(isSelected = true)

            // WHEN
            availability.onCouponsListReadinessChanged(isReady = false)

            // THEN
            assertThat(availability.isAvailable.first()).isFalse()
        }

    @Test
    fun `given coupons list ready, when coupons tab is not selected, then coupon creation is not available`() =
        runTest {
            // GIVEN
            availability.onCouponsListReadinessChanged(isReady = true)

            // WHEN
            availability.onCouponsTabSelectionChanged(isSelected = false)

            // THEN
            assertThat(availability.isAvailable.first()).isFalse()
        }

    @Test
    fun `given coupons list ready, when coupons tab is selected, then coupon creation is available`() = runTest {
        // GIVEN
        availability.onCouponsListReadinessChanged(isReady = true)

        // WHEN
        availability.onCouponsTabSelectionChanged(isSelected = true)

        // THEN
        assertThat(availability.isAvailable.first()).isTrue()
    }
}
