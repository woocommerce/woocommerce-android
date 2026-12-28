package com.woocommerce.android.ui.woopos.cardreader.remote

import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IAnalyticsEvent
import com.woocommerce.android.cardreader.CardReaderStore
import com.woocommerce.android.cardreader.CardReaderStore.CapturePaymentResponse
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardPaymentStatusErrorType
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.PaymentMethodType
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.cardreader.remote.CardReaderRemoteError
import com.woocommerce.android.cardreader.remote.CollectPaymentOutcome
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderHelper
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoImpl
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTrackingDataKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosPaymentSuccessProperties
import com.woocommerce.android.ui.woopos.util.analytics.WooPosPaymentsFlowTrackerEventProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRemoteReaderPaymentFlowTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val store: CardReaderStore = mock()
    private val session: WooPosRemoteReaderSession = mock {
        on { state }.thenReturn(MutableStateFlow(WooPosRemoteReaderSession.State.Idle))
    }
    private val site = SiteModel().apply {
        name = "Store"
        url = "https://example.com"
    }
    private val selectedSite: SelectedSite = mock { on { get() }.thenReturn(site) }
    private val wooStore: WooCommerceStore = mock { on { getStoreCountryCode(site) }.thenReturn("US") }
    private val orderHelper: CardReaderPaymentOrderHelper = mock {
        on { getPaymentDescription(any()) }.thenReturn("Order")
    }
    private val orderRepository: OrderDetailRepository = mock()
    private val tracker: PaymentsFlowTracker = mock()
    private val errorMapper: WooPosRemoteReaderErrorMapper = mock {
        on { toUserMessage(any(), any()) }.thenReturn("failed")
    }
    private val trackingInfo = CardReaderTrackingInfoImpl()
    private val appPrefs: AppPrefs = mock()
    private val flow = createFlow(tracker)
    private val order = Order.getEmptyOrder(Date(), Date()).copy(
        id = 123L,
        total = BigDecimal("42.50"),
        currency = "EUR",
    )

    private val authorizedPayment = WooPosRemoteReaderPaymentFlow.UnconfirmedPayment(
        paymentIntentId = "pi_123",
        charge = WooPosRemoteReaderPaymentFlow.UnconfirmedPayment.Charge.AUTHORIZED,
    )

    private fun createFlow(tracker: PaymentsFlowTracker) = WooPosRemoteReaderPaymentFlow(
        cardReaderStore = store,
        remoteReaderSession = session,
        selectedSite = selectedSite,
        cardReaderPaymentOrderHelper = orderHelper,
        paymentReceiptHelper = mock(),
        wooStore = wooStore,
        orderRepository = orderRepository,
        resourceProvider = mock(),
        logger = mock(),
        errorMapper = errorMapper,
        trackingInfoKeeper = trackingInfo,
        paymentsFlowTracker = tracker,
        appPrefs = appPrefs,
    )

    @Test
    fun `given unconfirmed remote outcome, when collecting payment, then confirmation timing is omitted`() = runTest {
        // GIVEN
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_confirmation", null))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        // WHEN
        flow.collect(order)
        // THEN
        verify(tracker, never()).onPaymentCapturing()
    }

    @Test
    fun `given remote collection succeeds, when capture succeeds, then checkout tracks success once with current order`() = runTest {
        // GIVEN
        trackingInfo.setCurrency("USD")
        trackingInfo.setPaymentMethodType("card_interac")
        trackingInfo.setCardReaderModel("STRIPE_M2")
        trackingInfo.setTransport("bluetooth")
        whenever(
            session.sendCollectPayment(any(), any())
        ).thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", PaymentMethodType.CARD_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)

        doAnswer {
            assertThat(trackingInfo.trackingInfo.currency).isEqualTo("EUR")
            assertThat(trackingInfo.trackingInfo.paymentMethodType).isEqualTo("card")
            assertThat(trackingInfo.trackingInfo.cardReaderModel).isEqualTo("TAP_TO_PAY_DEVICE")
            assertThat(trackingInfo.trackingInfo.transport).isEqualTo("wifi_lan")
            null
        }.whenever(tracker).trackPaymentSucceeded(order)

        // WHEN
        val result = flow.collect(order)

        // THEN
        assertThat(result).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        inOrder(store, tracker) {
            verify(tracker).onPaymentCapturing()
            verify(store).capturePaymentIntent(order.id, "pi_123")
            verify(tracker).trackPaymentSucceeded(order)
        }
    }

    @Test
    fun `given remote Interac collection, when capture succeeds, then tracks Interac method at checkout`() = runTest {
        // GIVEN
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "succeeded", PaymentMethodType.INTERAC_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        doAnswer {
            assertThat(trackingInfo.trackingInfo.paymentMethodType).isEqualTo("card_interac")
            null
        }.whenever(tracker).trackPaymentSucceeded(order)

        // WHEN
        flow.collect(order)

        // THEN
        verify(tracker).trackPaymentSucceeded(order)
        verify(tracker, never()).trackInteracPaymentSucceeded()
    }

    @Test
    fun `given Canadian store with supported WooPayments, when collecting, then phone gets Interac preparation`() = runTest {
        // GIVEN
        whenever(wooStore.getStoreCountryCode(site)).thenReturn("CA")
        whenever(appPrefs.getCardReaderPreferredPlugin(any(), any(), any()))
            .thenReturn(PluginType.WOOCOMMERCE_PAYMENTS)
        whenever(appPrefs.getCardReaderPreferredPluginVersion(any(), any(), any(), any())).thenReturn("10.8.0")
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "succeeded", PaymentMethodType.INTERAC_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val captor = argumentCaptor<PaymentInfo>()

        // WHEN
        flow.collect(order)

        // THEN
        verify(session).sendCollectPayment(captor.capture(), any())
        assertThat(captor.firstValue.terminalPaymentPreparation)
            .isEqualTo(PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC)
    }

    @Test
    fun `given remote Interac, when capture fails then retry succeeds, then only the retry sends both successes`() = runTest {
        val wrapper = mock<AnalyticsTrackerWrapper>()
        val data = WooPosAnalyticsTrackingDataKeeper(mock())
        data.startCheckoutTiming("remote")
        val properties = WooPosPaymentSuccessProperties(mock(), selectedSite, wooStore)
        val provider = WooPosPaymentsFlowTrackerEventProvider(data, properties)
        val paymentFlow = createFlow(PaymentsFlowTracker(wrapper, mock(), selectedSite, trackingInfo, mock(), provider))
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "succeeded", PaymentMethodType.INTERAC_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.NetworkError("offline"), CapturePaymentResponse.Successful.Success)

        paymentFlow.collect(order)
        paymentFlow.collect(order) {
            verify(wrapper, never()).track(any<IAnalyticsEvent>(), any())
        }

        val events = argumentCaptor<IAnalyticsEvent>()
        val payloads = argumentCaptor<Map<String, *>>()
        verify(wrapper, times(2)).track(events.capture(), payloads.capture())
        assertThat(events.allValues.map { it.name }).containsExactly(
            "card_present_collect_payment_success",
            "card_present_collect_interac_payment_success"
        )
        assertThat(payloads.firstValue["payment_method_type"]).isEqualTo("card_interac")
        assertThat(payloads.lastValue)
            .isEqualTo(payloads.firstValue - setOf("amount_normalized", "currency", "order_id"))
        assertThat(payloads.lastValue).containsKey("pos_time_since_payment_confirmed_ms")
    }

    @Test
    fun `given older phone without method, when capture succeeds, then clears stale method to unknown`() = runTest {
        // GIVEN
        trackingInfo.setPaymentMethodType("card_interac")
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", null))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        doAnswer {
            assertThat(trackingInfo.trackingInfo.paymentMethodType).isEqualTo("unknown")
            null
        }.whenever(tracker).trackPaymentSucceeded(order)

        // WHEN
        flow.collect(order)

        // THEN
        verify(tracker).trackPaymentSucceeded(order)
        verify(tracker, never()).trackInteracPaymentSucceeded()
    }

    @Test
    fun `given remote collection succeeds, when capture reply is lost, then payment is unconfirmed`() = runTest {
        // GIVEN
        whenever(
            session.sendCollectPayment(any(), any())
        ).thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", PaymentMethodType.CARD_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.NetworkError("offline"))

        // WHEN
        val result = flow.collect(order)

        // THEN
        assertThat(result).isEqualTo(
            WooPosRemoteReaderPaymentFlow.Result.Unconfirmed(
                payment = authorizedPayment,
                errorDescription = "capture_failed: NetworkError - offline",
            )
        )
        verify(tracker, never()).trackPaymentSucceeded(any())
        verify(tracker).trackPaymentFailed("capture_failed: NetworkError - offline")
    }

    @Test
    fun `given the phone reports a canceled card read, when collecting, then canceled is tracked with the stripe code`() =
        runTest {
            // GIVEN
            whenever(session.sendCollectPayment(any(), any())).thenReturn(
                CollectPaymentOutcome.Rejected(
                    error = CardReaderRemoteError.Canceled,
                    description = "TerminalException: canceled",
                    stripeErrorCode = "CANCELED",
                )
            )
            whenever(
                errorMapper.toUserMessage(CardReaderRemoteError.Canceled, R.string.woopos_remote_payment_failed_generic)
            ).thenReturn("Transaction was canceled")

            // WHEN
            val result = flow.collect(order)

            // THEN
            assertThat(result).isEqualTo(
                WooPosRemoteReaderPaymentFlow.Result.Failed(
                    message = "Transaction was canceled",
                    errorDescription = "remote_rejected: canceled - TerminalException: canceled",
                    errorType = CardPaymentStatusErrorType.Canceled,
                    stripeErrorCode = "CANCELED",
                )
            )
            verify(tracker, never()).trackPaymentSucceeded(any())
            verify(tracker, never()).trackInteracPaymentSucceeded()
            verify(tracker).trackPaymentFailed(
                errorMessage = "remote_rejected: canceled - TerminalException: canceled",
                errorType = CardPaymentStatusErrorType.Canceled,
                stripeErrorCode = "CANCELED",
            )
        }

    @Test
    fun `given the phone reports a timed out card read, when collecting, then card read timeout is tracked`() = runTest {
        // GIVEN
        whenever(session.sendCollectPayment(any(), any())).thenReturn(
            CollectPaymentOutcome.Rejected(
                error = CardReaderRemoteError.CardReadTimedOut,
                description = "TerminalException: timed out",
                stripeErrorCode = "CARD_READ_TIMED_OUT",
            )
        )

        // WHEN
        flow.collect(order)

        // THEN
        verify(tracker).trackPaymentFailed(
            errorMessage = "remote_rejected: card_read_timed_out - TerminalException: timed out",
            errorType = CardPaymentStatusErrorType.CardReadTimeOut,
            stripeErrorCode = "CARD_READ_TIMED_OUT",
        )
    }

    @Test
    fun `given an older phone reports collect failed, when collecting, then generic is tracked without a stripe code`() =
        runTest {
            // GIVEN
            whenever(session.sendCollectPayment(any(), any())).thenReturn(
                CollectPaymentOutcome.Rejected(CardReaderRemoteError.CollectFailed, "boom")
            )

            // WHEN
            flow.collect(order)

            // THEN
            verify(tracker).trackPaymentFailed(
                errorMessage = "remote_rejected: collect_failed - boom",
                errorType = CardPaymentStatusErrorType.Generic,
                stripeErrorCode = null,
            )
        }

    @Test
    fun `given store rejects capture, when collecting payment, then payment is failed`() = runTest {
        // GIVEN
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", PaymentMethodType.CARD_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.CaptureError.Generic("rejected"))

        // WHEN
        val result = flow.collect(order)

        // THEN
        assertThat(result).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Failed::class.java)
    }

    @Test
    fun `given payment was already captured, when confirming, then completes without collecting a card again`() = runTest {
        // GIVEN
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Successful.PaymentAlreadyCaptured)

        // WHEN
        val result = flow.confirmPayment(order, authorizedPayment)

        // THEN
        assertThat(result).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session, never()).sendCollectPayment(any(), any())
        verify(tracker).trackPaymentSucceeded(order)
    }

    @Test
    fun `given capture errors and order is paid on server, when confirming, then completes`() = runTest {
        // GIVEN
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.GenericError("uncapturable"))
        whenever(orderRepository.fetchOrderById(order.id)).thenReturn(order.copy(datePaid = Date()))

        // WHEN
        val result = flow.confirmPayment(order, authorizedPayment)

        // THEN
        assertThat(result).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
    }

    @Test
    fun `given store is unreachable, when confirming, then payment stays unconfirmed`() = runTest {
        // GIVEN
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.NetworkError("offline"))
        whenever(orderRepository.fetchOrderById(order.id)).thenReturn(null)

        // WHEN
        val result = flow.confirmPayment(order, authorizedPayment)

        // THEN
        assertThat(result).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Unconfirmed::class.java)
    }

    @Test
    fun `given card already charged and store rejects capture, when collecting, then payment is unconfirmed`() = runTest {
        // GIVEN
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "succeeded", PaymentMethodType.INTERAC_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.CaptureError.Generic("rejected"))

        // WHEN
        val result = flow.collect(order)

        // THEN
        assertThat(result).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Unconfirmed::class.java)
    }

    @Test
    fun `given store rejects capture and order lookup fails, when confirming, then payment stays unconfirmed`() = runTest {
        // GIVEN
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.CaptureError.Generic("rejected"))
        whenever(orderRepository.fetchOrderById(order.id)).thenReturn(null)

        // WHEN
        val result = flow.confirmPayment(order, authorizedPayment)

        // THEN
        assertThat(result).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Unconfirmed::class.java)
    }
}
