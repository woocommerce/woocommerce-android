package com.woocommerce.android.ui.woopos.cardreader.remote

import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.CardReaderStore
import com.woocommerce.android.cardreader.CardReaderStore.CapturePaymentResponse
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardPaymentStatusErrorType
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.PaymentMethodType
import com.woocommerce.android.cardreader.remote.CardReaderRemoteError
import com.woocommerce.android.cardreader.remote.CollectPaymentOutcome
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderHelper
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoImpl
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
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
    private val selectedSite: SelectedSite = mock {
        on { get() }.thenReturn(site)
        on { getOrNull() }.thenReturn(site)
    }
    private val wooStore: WooCommerceStore = mock { on { getStoreCountryCode(site) }.thenReturn("US") }
    private val orderHelper: CardReaderPaymentOrderHelper = mock {
        on { getPaymentDescription(any()) }.thenReturn("Order")
    }
    private val tracker: PaymentsFlowTracker = mock()
    private val errorMapper: WooPosRemoteReaderErrorMapper = mock {
        on { toUserMessage(any(), any()) }.thenReturn("failed")
    }
    private val trackingInfo = CardReaderTrackingInfoImpl()
    private val appPrefs: AppPrefs = mock()
    private val accessState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val flow = WooPosRemoteReaderPaymentFlow(
        cardReaderStore = store,
        accessSession = mock {
            on { state }.thenReturn(accessState)
        },
        remoteReaderSession = session,
        selectedSite = selectedSite,
        cardReaderPaymentOrderHelper = orderHelper,
        paymentReceiptHelper = mock(),
        wooStore = wooStore,
        resourceProvider = mock(),
        logger = mock(),
        errorMapper = errorMapper,
        trackingInfoKeeper = trackingInfo,
        paymentsFlowTracker = tracker,
        appPrefs = appPrefs,
    )
    private val order = Order.getEmptyOrder(Date(), Date()).copy(
        id = 123L,
        total = BigDecimal("42.50"),
        currency = "EUR",
    )

    @Test
    fun `given cancellation result precedes send completion, when unlocked, then collection restarts`() = runTest {
        // GIVEN
        val sent = CompletableDeferred<Boolean>()
        val firstResult = CompletableDeferred<CollectPaymentOutcome>()
        whenever(session.cancelPaymentWaitingForInput()).doSuspendableAnswer { sent.await() }
        var attempts = 0
        whenever(session.sendCollectPayment(any(), any())).doSuspendableAnswer {
            if (++attempts == 1) {
                firstResult.await()
            } else {
                CollectPaymentOutcome.Success("pi_123", "requires_capture", null)
            }
        }
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val collecting = async { flow.collect(order) }
        runCurrent()

        // WHEN
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        runCurrent()
        firstResult.complete(CollectPaymentOutcome.Rejected(CardReaderRemoteError.Canceled, "cancelled"))
        runCurrent()
        assertThat(collecting.isCompleted).isFalse()
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Incorrect)
        accessState.value = WooPosAccessSessionState.Unprotected
        runCurrent()
        sent.complete(true)

        // THEN
        assertThat(collecting.await()).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session).cancelPaymentWaitingForInput()
        verify(session, times(2)).sendCollectPayment(any(), any())
    }

    @Test
    fun `given cancellation send pending, when payment succeeds, then capture completes without retry`() = runTest {
        // GIVEN
        val sent = CompletableDeferred<Boolean>()
        val result = CompletableDeferred<CollectPaymentOutcome>()
        whenever(session.cancelPaymentWaitingForInput()).doSuspendableAnswer { sent.await() }
        whenever(session.sendCollectPayment(any(), any())).doSuspendableAnswer { result.await() }
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val collecting = async { flow.collect(order) }
        runCurrent()

        // WHEN
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        runCurrent()
        result.complete(CollectPaymentOutcome.Success("pi_123", "requires_capture", null))

        // THEN
        assertThat(collecting.await()).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session).sendCollectPayment(any(), any())
        verify(store).capturePaymentIntent(order.id, "pi_123")
    }

    @Test
    fun `given an older phone, when a reader cancels after a lock, then no automatic retry starts`() = runTest {
        val result = CompletableDeferred<CollectPaymentOutcome>()
        whenever(session.sendCollectPayment(any(), any())).doSuspendableAnswer { result.await() }
        whenever(session.cancelPaymentWaitingForInput()).thenReturn(false)
        val collecting = async { flow.collect(order) }
        runCurrent()
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        runCurrent()
        accessState.value = WooPosAccessSessionState.Unprotected
        result.complete(CollectPaymentOutcome.Rejected(CardReaderRemoteError.Canceled, "cancelled"))

        assertThat(collecting.await()).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Failed::class.java)
        verify(session).sendCollectPayment(any(), any())
    }

    @Test
    fun `given collection cancelled for lock, when PIN unlocks, then same order starts again`() = runTest {
        whenever(session.cancelPaymentWaitingForInput()).thenReturn(true)
        val firstResult = CompletableDeferred<CollectPaymentOutcome>()
        var attempts = 0
        whenever(session.sendCollectPayment(any(), any())).doSuspendableAnswer {
            attempts++
            if (attempts == 1) {
                firstResult.await()
            } else {
                CollectPaymentOutcome.Success("pi_123", "requires_capture", null)
            }
        }
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val collecting = async { flow.collect(order) }
        runCurrent()
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        runCurrent()
        firstResult.complete(CollectPaymentOutcome.Rejected(CardReaderRemoteError.Canceled, "cancelled"))

        verify(session).sendCollectPayment(any(), any())
        accessState.value = WooPosAccessSessionState.Unprotected

        assertThat(collecting.await()).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session, times(2)).sendCollectPayment(any(), any())
        verify(store).capturePaymentIntent(order.id, "pi_123")
    }

    @Test
    fun `given payment succeeds while locked, when result arrives, then captures once without retry`() = runTest {
        whenever(session.cancelPaymentWaitingForInput()).thenReturn(true)
        val result = CompletableDeferred<CollectPaymentOutcome>()
        whenever(session.sendCollectPayment(any(), any())).doSuspendableAnswer { result.await() }
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val collecting = async { flow.collect(order) }
        runCurrent()
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)

        result.complete(CollectPaymentOutcome.Success("pi_123", "requires_capture", null))

        assertThat(collecting.await()).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session).sendCollectPayment(any(), any())
        verify(store).capturePaymentIntent(order.id, "pi_123")
    }

    @Test
    fun `given lock during order preparation, when preparation returns, then no collection starts until unlock`() = runTest {
        whenever(session.cancelPaymentWaitingForInput()).thenReturn(false)
        val country = CompletableDeferred<String>()
        whenever(wooStore.getStoreCountryCode(site)).doSuspendableAnswer { country.await() }
        whenever(session.sendCollectPayment(any(), any()))
            .thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", null))
        whenever(store.capturePaymentIntent(order.id, "pi_123")).thenReturn(CapturePaymentResponse.Successful.Success)
        val collecting = async { flow.collect(order) }
        runCurrent()
        accessState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        country.complete("US")

        verify(session, never()).sendCollectPayment(any(), any())
        accessState.value = WooPosAccessSessionState.Unprotected

        assertThat(collecting.await()).isEqualTo(WooPosRemoteReaderPaymentFlow.Result.Completed)
        verify(session).sendCollectPayment(any(), any())
    }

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
    fun `given remote collection succeeds, when capture fails, then success is not tracked`() = runTest {
        // GIVEN
        whenever(
            session.sendCollectPayment(any(), any())
        ).thenReturn(CollectPaymentOutcome.Success("pi_123", "requires_capture", PaymentMethodType.CARD_PRESENT))
        whenever(store.capturePaymentIntent(order.id, "pi_123"))
            .thenReturn(CapturePaymentResponse.Error.NetworkError("offline"))

        // WHEN
        val result = flow.collect(order)

        // THEN
        assertThat(result).isInstanceOf(WooPosRemoteReaderPaymentFlow.Result.Failed::class.java)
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
}
