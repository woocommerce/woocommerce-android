package com.woocommerce.android.ui.woopos.home.toolbar

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosMenuAvailabilityTest {
    private val menuAvailability = WooPosMenuAvailability()

    @Test
    fun `when payment result is awaited and arrives, then menu is disabled only while waiting`() {
        assertThat(menuAvailability.isMenuEnabled.value).isTrue()

        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = true)
        assertThat(menuAvailability.isMenuEnabled.value).isFalse()

        menuAvailability.onAwaitingPaymentResultChanged(isAwaitingResult = false)
        assertThat(menuAvailability.isMenuEnabled.value).isTrue()
    }
}
