package com.woocommerce.android.ui.woopos.home.toolbar

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosMenuAvailabilityTest {
    private val menuAvailability = WooPosMenuAvailability()

    @Test
    fun `when payment capture starts and ends, then menu is disabled only while capturing`() {
        assertThat(menuAvailability.isMenuEnabled.value).isTrue()

        menuAvailability.onPaymentCapturingChanged(isCapturing = true)
        assertThat(menuAvailability.isMenuEnabled.value).isFalse()

        menuAvailability.onPaymentCapturingChanged(isCapturing = false)
        assertThat(menuAvailability.isMenuEnabled.value).isTrue()
    }
}
