package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class WooPosAnalyticsTrackerTest {
    @Test
    fun `when an event is enqueued without suspension, then its native values and common POS context reach the sink`() {
        // GIVEN
        val wrapper: AnalyticsTrackerWrapper = mock()
        val common: WooPosAnalyticsCommonPropertiesProvider = mock {
            on { commonProperties }.thenReturn(mapOf("device_type" to "tablet", "entry_point" to "pos_tab"))
        }
        val tracker = WooPosAnalyticsTracker(wrapper, common)
        val event = Event.UnlockSuccess(WooPosLocalRole.CASHIER, WooPosLockPreferences())

        // WHEN
        tracker.enqueue(event)

        // THEN
        val properties = argumentCaptor<Map<String, Any>>()
        verify(wrapper).track(eq(event), properties.capture())
        assertThat(properties.firstValue).containsEntry("lock_on_background", true)
        assertThat(properties.firstValue).containsEntry("lock_after_sale", false)
        assertThat(properties.firstValue).containsEntry("device_type", "tablet")
        assertThat(properties.firstValue).containsEntry("entry_point", "pos_tab")
    }
}
