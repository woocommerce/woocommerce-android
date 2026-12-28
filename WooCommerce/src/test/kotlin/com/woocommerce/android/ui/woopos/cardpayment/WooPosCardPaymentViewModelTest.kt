package com.woocommerce.android.ui.woopos.cardpayment

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.model.Order
import com.woocommerce.android.ui.payments.cardreader.payment.PaymentFlowError
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentController
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentEvent
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState.CardReaderPaymentState
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderPaymentFlow
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderSession
import com.woocommerce.android.ui.woopos.home.totals.WooPosCardReaderPaymentControllerFactory
import com.woocommerce.android.ui.woopos.paymentsuccess.PaymentSuccessSource
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.WooPosNetworkStatus
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.util.UiStringParser
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import java.net.InetAddress
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosCardPaymentViewModelTest {

    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val readerStatusFlow = MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connected(mock<CardReader>()))
    private val cardReaderFacade: WooPosCardReaderFacade = mock {
        on { readerStatus }.thenReturn(readerStatusFlow)
    }
    private val controllerPaymentState =
        MutableStateFlow<CardReaderPaymentState>(CardReaderPaymentState.LoadingData { })
    private val controllerEventFlow = MutableSharedFlow<CardReaderPaymentEvent>()
    private val paymentController: CardReaderPaymentController = mock {
        on { paymentState }.thenReturn(controllerPaymentState)
        on { event }.thenReturn(controllerEventFlow)
    }
    private val cardReaderPaymentControllerFactory: WooPosCardReaderPaymentControllerFactory = mock {
        on { create(any(), any(), any(), any(), orderReceivedAt = isNull()) }.thenReturn(paymentController)
    }
    private val networkStatus: WooPosNetworkStatus = mock {
        on { isConnected() }.thenReturn(true)
    }
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) }.thenReturn("test string")
        on { getString(any(), any()) }.thenReturn("test string with arg")
    }
    private val uiStringParser: UiStringParser = mock {
        on { asString(any()) }.thenReturn("parsed error")
    }
    private val analyticsTracker: WooPosCardPaymentAnalyticsTracker = mock()
    private val cardPaymentRepository: WooPosCardPaymentRepository = mock()
    private val priceFormat: WooPosFormatPrice = mock {
        on { invoke(any<BigDecimal>()) } doReturn "$0.00"
    }
    private val remoteReaderSessionStateFlow =
        MutableStateFlow<WooPosRemoteReaderSession.State>(WooPosRemoteReaderSession.State.Idle)
    private val remoteReaderSession: WooPosRemoteReaderSession = mock {
        on { state }.thenReturn(remoteReaderSessionStateFlow)
    }
    private val remoteReaderPaymentFlow: WooPosRemoteReaderPaymentFlow = mock()

    private val testOrder: Order = Order.getEmptyOrder(Date(), Date()).copy(
        productsTotal = BigDecimal.TEN,
        discountTotal = BigDecimal.ZERO,
        totalTax = BigDecimal.ONE,
        total = BigDecimal.TEN,
    )

    private lateinit var viewModel: WooPosCardPaymentViewModel

    @Before
    fun setUp() {
        runBlocking {
            whenever(cardPaymentRepository.fetchOrGetOrder(any())).thenReturn(testOrder)
            whenever(cardPaymentRepository.fetchOrder(any())).thenReturn(testOrder)
        }
    }

    private fun createViewModel(
        orderId: Long = 100L,
        showCashPaymentButton: Boolean = false,
    ): WooPosCardPaymentViewModel {
        val savedStateHandle = SavedStateHandle(
            mapOf(
                CARD_PAYMENT_ROUTE_ORDER_ID_KEY to orderId,
                CARD_PAYMENT_ROUTE_SHOW_CASH_PAYMENT_KEY to showCashPaymentButton,
            )
        )
        return WooPosCardPaymentViewModel(
            savedState = savedStateHandle,
            cardReaderPaymentControllerFactory = cardReaderPaymentControllerFactory,
            cardReaderFacade = cardReaderFacade,
            networkStatus = networkStatus,
            resourceProvider = resourceProvider,
            uiStringParser = uiStringParser,
            analyticsTracker = analyticsTracker,
            cardPaymentRepository = cardPaymentRepository,
            priceFormat = priceFormat,
            remoteReaderPaymentFlow = remoteReaderPaymentFlow,
            effectiveReaderStatusProvider = WooPosEffectiveReaderStatusProvider(cardReaderFacade, remoteReaderSession),
        )
    }

    @Test
    fun `given connected reader, when init, then state is Collecting Preparing`() = runTest {
        controllerPaymentState.value = CardReaderPaymentState.LoadingData { }

        viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.value).isInstanceOf(WooPosCardPaymentState.Collecting.Preparing::class.java)
    }

    @Test
    fun `given connected reader, when controller emits ProcessingPayment, then state is Collecting ReadyForPayment`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerPaymentState.value = CardReaderPaymentState.ProcessingPayment
            .ExternalReaderProcessingPayment(
                amountWithCurrencyLabel = "$50.00",
                onCancel = {}
            )
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.Collecting.ReadyForPayment::class.java)
    }

    @Test
    fun `given connected reader, when controller emits PaymentCapturing, then state is PaymentInProgress`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerPaymentState.value = CardReaderPaymentState.PaymentCapturing
            .ExternalReaderPaymentCapturing(
                amountWithCurrencyLabel = "$50.00",
            )
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.PaymentInProgress::class.java)
    }

    @Test
    fun `when controller emits PaymentSuccessful, then OpenPaymentSuccess with CARD_CHECKOUT`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            controllerPaymentState.value = CardReaderPaymentState.PaymentSuccessful
                .ExternalReaderPaymentSuccessful(
                    amountWithCurrencyLabel = "$50.00",
                    onPrintReceiptClicked = {},
                    onSendReceiptClicked = {},
                    onSaveUserClicked = {}
                )
            advanceUntilIdle()

            val event = awaitItem()
            assertThat(event).isInstanceOf(WooPosNavigationEvent.OpenPaymentSuccess::class.java)
            val successEvent = event as WooPosNavigationEvent.OpenPaymentSuccess
            assertThat(successEvent.source).isEqualTo(PaymentSuccessSource.CARD_CHECKOUT)
        }
    }

    @Test
    fun `given connected reader, when controller emits PaymentFailed with retry, then state is PaymentFailed with isDismissButtonVisible true`() =
        runTest {
            viewModel = createViewModel()
            advanceUntilIdle()

            controllerPaymentState.value = CardReaderPaymentState.PaymentFailed
                .ExternalReaderFailedPayment.Cancelable(
                    errorType = PaymentFlowError.Generic,
                    amountWithCurrencyLabel = "$50.00",
                    onCancel = {},
                    onRetry = {},
                )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
            assertThat((state as WooPosCardPaymentState.PaymentFailed).isDismissButtonVisible).isTrue()
        }

    @Test
    fun `given connected reader, when controller emits PaymentFailed without retry, then state is PaymentFailed`() =
        runTest {
            viewModel = createViewModel()
            advanceUntilIdle()

            controllerPaymentState.value = CardReaderPaymentState.PaymentFailed
                .ExternalReaderFailedPayment.NonCancelable(
                    errorType = PaymentFlowError.Generic,
                    onRetry = {},
                )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
        }

    @Test
    fun `given disconnected reader, when init, then state is Collecting ReaderDisconnected`() = runTest {
        readerStatusFlow.value = CardReaderStatus.NotConnected()

        viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.Collecting.ReaderDisconnected::class.java)
    }

    @Test
    fun `given disconnected reader, when onConnectReaderClicked, then GoBack emitted`() = runTest {
        readerStatusFlow.value = CardReaderStatus.NotConnected()

        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            viewModel.onConnectReaderClicked()
            assertThat(awaitItem()).isEqualTo(WooPosNavigationEvent.GoBack)
        }
    }

    @Test
    fun `given processing state, when onBackClicked, then no GoBack emitted`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerPaymentState.value = CardReaderPaymentState.ProcessingPayment
            .ExternalReaderProcessingPayment(
                amountWithCurrencyLabel = "$50.00",
                onCancel = {}
            )
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            viewModel.onBackClicked()
            expectNoEvents()
        }
    }

    @Test
    fun `given collecting state, when onBackClicked, then GoBack emitted`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            viewModel.onBackClicked()

            val event = awaitItem()
            assertThat(event).isInstanceOf(WooPosNavigationEvent.GoBack::class.java)
        }
    }

    @Test
    fun `given no network, when init, then state is PaymentFailed`() = runTest {
        whenever(networkStatus.isConnected()).thenReturn(false)

        viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
    }

    @Test
    fun `given controller emits ShowErrorMessage, when collecting, then state is PaymentFailed with no action button`() =
        runTest {
            viewModel = createViewModel()
            advanceUntilIdle()

            controllerEventFlow.emit(
                CardReaderPaymentEvent.ShowErrorMessage(
                    com.woocommerce.android.R.string.card_reader_payment_order_paid_payment_cancelled
                )
            )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
            val failedState = state as WooPosCardPaymentState.PaymentFailed
            assertThat(failedState.actionButtonLabel).isNull()
            assertThat(failedState.isDismissButtonVisible).isTrue()
        }

    @Test
    fun `given controller emits ShowPaymentErrorMessage, when collecting, then state is PaymentFailed with no action button`() =
        runTest {
            viewModel = createViewModel()
            advanceUntilIdle()

            controllerEventFlow.emit(
                CardReaderPaymentEvent.ShowPaymentErrorMessage(
                    com.woocommerce.android.R.string.card_reader_payment_order_paid_payment_cancelled
                )
            )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
            val failedState = state as WooPosCardPaymentState.PaymentFailed
            assertThat(failedState.actionButtonLabel).isNull()
            assertThat(failedState.isDismissButtonVisible).isTrue()
        }

    @Test
    fun `given connected reader, when payment starts collecting, then trackPaymentStates called`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        verify(analyticsTracker).trackPaymentStates(any())
    }

    @Test
    fun `given showCashPaymentButton is true, when created, then showCashPaymentButton is true`() = runTest {
        viewModel = createViewModel(showCashPaymentButton = true)
        advanceUntilIdle()

        assertThat(viewModel.showCashPaymentButton).isTrue()
    }

    @Test
    fun `given showCashPaymentButton is false, when created, then showCashPaymentButton is false`() = runTest {
        viewModel = createViewModel(showCashPaymentButton = false)
        advanceUntilIdle()

        assertThat(viewModel.showCashPaymentButton).isFalse()
    }

    @Test
    fun `given showCashPaymentButton not provided, when created, then showCashPaymentButton is false`() = runTest {
        val savedStateHandle = SavedStateHandle(
            mapOf(CARD_PAYMENT_ROUTE_ORDER_ID_KEY to 100L)
        )
        viewModel = WooPosCardPaymentViewModel(
            savedState = savedStateHandle,
            cardReaderPaymentControllerFactory = cardReaderPaymentControllerFactory,
            cardReaderFacade = cardReaderFacade,
            networkStatus = networkStatus,
            resourceProvider = resourceProvider,
            uiStringParser = uiStringParser,
            analyticsTracker = analyticsTracker,
            cardPaymentRepository = cardPaymentRepository,
            priceFormat = priceFormat,
            remoteReaderPaymentFlow = remoteReaderPaymentFlow,
            effectiveReaderStatusProvider = WooPosEffectiveReaderStatusProvider(cardReaderFacade, remoteReaderSession),
        )
        advanceUntilIdle()

        assertThat(viewModel.showCashPaymentButton).isFalse()
    }

    @Test
    fun `when onCashPaymentClicked, then NavigateToCashPayment emitted`() = runTest {
        viewModel = createViewModel(orderId = 42L)
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            viewModel.onCashPaymentClicked()

            val event = awaitItem()
            assertThat(event).isInstanceOf(WooPosNavigationEvent.NavigateToCashPayment::class.java)
            val cashEvent = event as WooPosNavigationEvent.NavigateToCashPayment
            assertThat(cashEvent.orderId).isEqualTo(42L)
        }
    }

    @Test
    fun `given order already paid error, when onBackClicked, then GoBack emitted`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerEventFlow.emit(
            CardReaderPaymentEvent.ShowErrorMessage(
                com.woocommerce.android.R.string.card_reader_payment_order_paid_payment_cancelled
            )
        )
        advanceUntilIdle()

        viewModel.navigationEvent.test {
            viewModel.onBackClicked()

            val event = awaitItem()
            assertThat(event).isInstanceOf(WooPosNavigationEvent.GoBack::class.java)
        }
    }

    @Test
    fun `given payment failed, when screen resumed, then payment is not restarted`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerPaymentState.value = CardReaderPaymentState.PaymentFailed
            .ExternalReaderFailedPayment.Cancelable(
                errorType = PaymentFlowError.Generic,
                amountWithCurrencyLabel = "$50.00",
                onCancel = {},
                onRetry = {},
            )
        advanceUntilIdle()

        viewModel.onScreenResumed()
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
    }

    @Test
    fun `given collecting state, when screen paused, then payment is cancelled`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onScreenPaused()
        advanceUntilIdle()

        verify(paymentController).onBackPressed()
        verify(paymentController).stop()
    }

    @Test
    fun `given payment in progress, when screen paused, then payment is not cancelled`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        controllerPaymentState.value = CardReaderPaymentState.PaymentCapturing
            .ExternalReaderPaymentCapturing(
                amountWithCurrencyLabel = "$50.00",
            )
        advanceUntilIdle()

        viewModel.onScreenPaused()
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.PaymentInProgress::class.java)
    }

    @Test
    fun `given order without discount, when init, then orderTotals discount is null`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value as WooPosCardPaymentState.Collecting
        assertThat(state.orderTotals.discount).isNull()
    }

    @Test
    fun `given order with discount, when init, then orderTotals discount has negative prefix`() = runTest {
        val orderWithDiscount = testOrder.copy(discountTotal = BigDecimal(5))
        whenever(cardPaymentRepository.fetchOrGetOrder(any())).thenReturn(orderWithDiscount)

        viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value as WooPosCardPaymentState.Collecting
        assertThat(state.orderTotals.discount).startsWith("-")
    }

    @Test
    fun `given order load fails, when init, then state is PaymentFailed`() = runTest {
        whenever(cardPaymentRepository.fetchOrGetOrder(any())).thenReturn(null)

        viewModel = createViewModel()
        advanceUntilIdle()

        assertThat(viewModel.state.value)
            .isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)
        val failedState = viewModel.state.value as WooPosCardPaymentState.PaymentFailed
        assertThat(failedState.isDismissButtonVisible).isTrue()
    }

    @Test
    fun `given remote payment in progress, when onBackClicked, then no GoBack emitted`() = runTest {
        // GIVEN
        readerStatusFlow.value = CardReaderStatus.NotConnected()
        remoteReaderSessionStateFlow.value = WooPosRemoteReaderSession.State.Connected(
            reader = simulatedRemoteReader(),
            readerSerial = "SIM-1",
        )
        whenever(remoteReaderPaymentFlow.collect(any(), any()))
            .doSuspendableAnswer { awaitCancellation() }

        viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.navigationEvent.test {
            viewModel.onBackClicked()

            // THEN
            expectNoEvents()
        }
    }

    @Test
    fun `given remote payment in progress, when onDismissClicked, then no GoBack emitted`() = runTest {
        // GIVEN
        readerStatusFlow.value = CardReaderStatus.NotConnected()
        remoteReaderSessionStateFlow.value = WooPosRemoteReaderSession.State.Connected(
            reader = simulatedRemoteReader(),
            readerSerial = "SIM-1",
        )
        whenever(remoteReaderPaymentFlow.collect(any(), any()))
            .doSuspendableAnswer { awaitCancellation() }

        viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.navigationEvent.test {
            viewModel.onDismissClicked()

            // THEN
            expectNoEvents()
        }
    }

    @Test
    fun `given remote payment failed, when onRetryClicked, then remote flow is invoked again`() = runTest {
        // GIVEN
        readerStatusFlow.value = CardReaderStatus.NotConnected()
        remoteReaderSessionStateFlow.value = WooPosRemoteReaderSession.State.Connected(
            reader = simulatedRemoteReader(),
            readerSerial = "SIM-1",
        )
        whenever(remoteReaderPaymentFlow.collect(any(), any()))
            .thenReturn(WooPosRemoteReaderPaymentFlow.Result.Failed("error"))

        viewModel = createViewModel()
        advanceUntilIdle()
        assertThat(viewModel.state.value).isInstanceOf(WooPosCardPaymentState.PaymentFailed::class.java)

        // WHEN
        viewModel.onRetryClicked()
        advanceUntilIdle()

        // THEN
        verify(remoteReaderPaymentFlow, times(2)).collect(any(), any())
    }

    @Test
    fun `given remote payment failed but order was paid, when onRetryClicked, then success shown without collecting`() =
        runTest {
            // GIVEN
            givenRemoteReaderConnected()
            whenever(cardPaymentRepository.fetchOrder(any()))
                .thenReturn(testOrder, testOrder.copy(datePaid = Date()))
            whenever(remoteReaderPaymentFlow.collect(any(), any()))
                .thenReturn(WooPosRemoteReaderPaymentFlow.Result.Failed("error"))
            viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.navigationEvent.test {
                // WHEN
                viewModel.onRetryClicked()

                // THEN
                assertThat(awaitItem()).isEqualTo(
                    WooPosNavigationEvent.OpenPaymentSuccess(100L, PaymentSuccessSource.CARD_CHECKOUT)
                )
            }
            verify(remoteReaderPaymentFlow, times(1)).collect(any(), any())
        }

    @Test
    fun `given order fetch fails, when paying with remote reader, then card is not collected and retry is offered`() =
        runTest {
            // GIVEN
            givenRemoteReaderConnected()
            whenever(cardPaymentRepository.fetchOrder(any())).thenReturn(null)

            // WHEN
            viewModel = createViewModel()
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as WooPosCardPaymentState.PaymentFailed
            assertThat(state.actionButtonLabel).isNotNull()
            verify(remoteReaderPaymentFlow).trackOrderFetchFailed()
            verify(remoteReaderPaymentFlow, never()).collect(any(), any())
        }

    private fun givenRemoteReaderConnected() {
        readerStatusFlow.value = CardReaderStatus.NotConnected()
        remoteReaderSessionStateFlow.value = WooPosRemoteReaderSession.State.Connected(
            reader = simulatedRemoteReader(),
            readerSerial = "SIM-1",
        )
    }

    private fun simulatedRemoteReader() =
        WooPosDiscoveredReader.Phone(
            serviceName = "woopos-remote-test",
            deviceId = "test-device-id",
            name = "phone",
            host = InetAddress.getByName("127.0.0.1"),
            port = 1234,
            fingerprintBase64 = "fp",
            siteHash = "site-hash",
            siteUrlHash = null,
            isSimulated = true,
        )
}
