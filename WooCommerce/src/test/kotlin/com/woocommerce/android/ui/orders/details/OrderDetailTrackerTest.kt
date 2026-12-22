package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class OrderDetailTrackerTest : BaseUnitTest() {
    private val trackerWrapper: AnalyticsTrackerWrapper = mock()
    private val paymentsFlowTracker: PaymentsFlowTracker = mock()

    private val tracker = OrderDetailTracker(trackerWrapper, paymentsFlowTracker)

    @Test
    fun `when add order note is tapped, then add note tap is tracked`() {
        tracker.trackAddOrderNoteTapped()

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_ADD_NOTE_BUTTON_TAPPED)
    }
}
