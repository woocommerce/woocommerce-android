package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IAnalyticsEvent
import com.woocommerce.android.cardreader.internal.payments.PaymentUtils
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoImpl
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import java.util.Date

class WooPosPaymentSuccessPropertiesTest {
    private val site = SiteModel()
    private val selectedSite: SelectedSite = mock { on { get() }.thenReturn(site) }
    private val wooStore: WooCommerceStore = mock { on { getStoreCountryCode(site) }.thenReturn("US") }
    private val properties = WooPosPaymentSuccessProperties(PaymentUtils(mock()), selectedSite, wooStore)

    @Test
    fun `given currencies with different minor units, when payment succeeds, then gross total uses order currency`() = runTest {
        // GIVEN
        val amounts = mapOf("USD" to 1235L, "JPY" to 12L, "KWD" to 12345L)

        amounts.forEach { (currency, expectedAmount) ->
            val order = Order.getEmptyOrder(Date(), Date()).copy(
                id = 123L,
                total = BigDecimal("12.345"),
                currency = currency,
                refundTotal = BigDecimal("2.00"),
            )

            // WHEN
            val result = properties(order)

            // THEN
            assertThat(result).containsAllEntriesOf(
                mapOf(
                    "amount_normalized" to expectedAmount,
                    "currency" to currency,
                    "order_id" to 123L,
                    "country" to "US"
                )
            )
        }
    }

    @Test
    fun `given POS Interac, when dispatched, then both events share final timings and only one carries sale data`() = runTest {
        // GIVEN
        val trackingInfo = CardReaderTrackingInfoImpl().apply {
            setCurrency("USD")
            setCountry("CA")
            setPaymentMethodType("card_interac")
            setCardReaderModel("STRIPE_M2")
            setTransport("bluetooth")
        }
        val wrapper: AnalyticsTrackerWrapper = mock()
        val prefs: AppPrefsWrapper = mock {
            on { getCardReaderPreferredPlugin(any(), any(), any()) }.thenReturn(PluginType.STRIPE_EXTENSION_GATEWAY)
        }
        val data = confirmedPaymentTiming()
        val provider = WooPosPaymentsFlowTrackerEventProvider(data, properties)
        val tracker = PaymentsFlowTracker(wrapper, prefs, selectedSite, trackingInfo, mock(), provider)
        val order = Order.getEmptyOrder(Date(), Date()).copy(id = 123L, total = BigDecimal("42.50"), currency = "EUR")

        // WHEN
        tracker.trackPaymentSucceeded(order)

        // THEN
        val events = argumentCaptor<IAnalyticsEvent>()
        val payloads = argumentCaptor<Map<String, *>>()
        verify(wrapper, times(2)).track(events.capture(), payloads.capture())
        assertThat(events.firstValue.name).isEqualTo("card_present_collect_payment_success")
        assertThat(payloads.firstValue).containsAllEntriesOf(
            mapOf(
                "amount_normalized" to 4250L,
                "currency" to "EUR",
                "order_id" to 123L,
                "country" to "US",
                "payment_method_type" to "card_interac",
                "card_reader_model" to "STRIPE_M2",
                "transport" to "bluetooth",
                "plugin_slug" to "woocommerce-stripe",
            )
        )
        assertThat(events.lastValue.name).isEqualTo("card_present_collect_interac_payment_success")
        assertThat(payloads.firstValue).containsAllEntriesOf(
            mapOf(
                "pos_time_since_checkout_started_ms" to 30L,
                "pos_time_since_order_sync_completed_ms" to 20L,
                "pos_time_since_payment_confirmed_ms" to 10L,
                "milliseconds_waiting_for_reader_connection" to "22",
                "milliseconds_from_order_sync_to_reader_ready" to "2"
            )
        )
        assertThat(payloads.lastValue)
            .isEqualTo(payloads.firstValue - setOf("amount_normalized", "currency", "order_id"))
        assertThat(events.firstValue.siteless).isFalse()
    }

    @Test
    fun `given a regular card or no known method, when POS succeeds, then only the generic event is sent`() = runTest {
        val wrapper = mock<AnalyticsTrackerWrapper>()
        val trackingInfo = CardReaderTrackingInfoImpl()
        val provider = WooPosPaymentsFlowTrackerEventProvider(WooPosAnalyticsTrackingDataKeeper(mock()), properties)
        val tracker = PaymentsFlowTracker(wrapper, mock(), selectedSite, trackingInfo, mock(), provider)
        val order = Order.getEmptyOrder(Date(), Date()).copy(currency = "CAD", total = BigDecimal.TEN)

        listOf("card", "unknown", null).forEach { method ->
            trackingInfo.setPaymentMethodType(method)
            tracker.trackPaymentSucceeded(order)
        }

        val events = argumentCaptor<IAnalyticsEvent>()
        verify(wrapper, times(3)).track(events.capture(), any())
        assertThat(events.allValues.map { it.name }).containsOnly("card_present_collect_payment_success")
    }

    @Test
    fun `given successive orders, when success events are created, then properties stay with their order`() = runTest {
        // GIVEN
        val provider = WooPosPaymentsFlowTrackerEventProvider(
            WooPosAnalyticsTrackingDataKeeper(mock()),
            properties,
        )
        val firstOrder = Order.getEmptyOrder(Date(), Date()).copy(id = 1L, total = BigDecimal.TEN, currency = "USD")

        // WHEN
        val first = provider.paymentSuccessEvent(firstOrder) as WooPosAnalyticsEvent
        val second = provider.paymentSuccessEvent(
            firstOrder.copy(id = 2L, total = BigDecimal.ONE)
        ) as WooPosAnalyticsEvent

        // THEN
        assertThat(first.properties).containsEntry("order_id", 1L).containsEntry("amount_normalized", 1000L)
        assertThat(second.properties).containsEntry("order_id", 2L).containsEntry("amount_normalized", 100L)
    }

    private fun confirmedPaymentTiming(): WooPosAnalyticsTrackingDataKeeper {
        val clock = mock<WooPosElapsedTime>()
        whenever(clock.milliseconds()).thenReturn(10L, 20L, 30L, 40L)
        return WooPosAnalyticsTrackingDataKeeper(clock).apply {
            onReaderConnectionChanged(false, 0)
            startCustomerInteraction(1)
            orderSyncCompleted(startCheckoutTiming("local_catalog"))
            orderSyncSuccessTimestamp = 20
            onReaderConnectionChanged(true, 23)
            readerReadyForAttemptTimestamp = 25
            readerReadyForPaymentTimestamp = 25
            readerReadySignal = WooPosAnalyticsEventConstant.ReaderReadySignal.INPUT_REQUESTED
            cardTappedTimestamp = 30
            paymentConfirmed()
        }
    }
}
