package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.util.PhoneContactOption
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

    @Test
    fun `when billing is expanded, then show billing tap is tracked`() {
        tracker.trackCustomerBillingExpanded(true)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_SHOW_BILLING_TAPPED)
    }

    @Test
    fun `when billing is collapsed, then hide billing tap is tracked`() {
        tracker.trackCustomerBillingExpanded(false)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_HIDE_BILLING_TAPPED)
    }

    @Test
    fun `when customer email is tapped, then email tap is tracked`() {
        tracker.trackCustomerEmailTapped()

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_EMAIL_MENU_EMAIL_TAPPED)
    }

    @Test
    fun `when phone option is call, then phone tap is tracked`() {
        tracker.trackCustomerPhoneOptionTapped(PhoneContactOption.CALL)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_PHONE_MENU_PHONE_TAPPED)
    }

    @Test
    fun `when phone option is SMS, then SMS tap is tracked`() {
        tracker.trackCustomerPhoneOptionTapped(PhoneContactOption.SMS)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_PHONE_MENU_SMS_TAPPED)
    }

    @Test
    fun `when phone option is WhatsApp, then WhatsApp tap is tracked`() {
        tracker.trackCustomerPhoneOptionTapped(PhoneContactOption.WHATSAPP)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_PHONE_MENU_WHATSAPP_TAPPED)
    }

    @Test
    fun `when phone option is Telegram, then Telegram tap is tracked`() {
        tracker.trackCustomerPhoneOptionTapped(PhoneContactOption.TELEGRAM)

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_CUSTOMER_INFO_PHONE_MENU_TELEGRAM_TAPPED)
    }

    @Test
    fun `when tracking number is copied, then shipment copy action is tracked`() {
        tracker.trackShipmentTrackingCopy()

        verify(trackerWrapper).track(
            AnalyticsEvent.SHIPMENT_TRACKING_MENU_ACTION,
            mapOf(AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_SHIPMENT_COPY)
        )
    }

    @Test
    fun `when shipment is tracked, then shipment track action is tracked`() {
        tracker.trackShipmentTrackingTrack()

        verify(trackerWrapper).track(
            AnalyticsEvent.SHIPMENT_TRACKING_MENU_ACTION,
            mapOf(AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_SHIPMENT_TRACK)
        )
    }

    @Test
    fun `when order product is tapped, then product tap is tracked`() {
        tracker.trackOrderProductTapped()

        verify(trackerWrapper).track(AnalyticsEvent.ORDER_DETAIL_PRODUCT_TAPPED)
    }
}
