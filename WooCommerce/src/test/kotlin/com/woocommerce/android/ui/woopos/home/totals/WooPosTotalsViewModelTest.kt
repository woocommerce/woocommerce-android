package com.woocommerce.android.ui.woopos.home.totals

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.automattic.android.tracks.crashlogging.CrashLogging
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R
import com.woocommerce.android.WooException
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.ReaderType
import com.woocommerce.android.cardreader.connection.event.BluetoothCardReaderMessages
import com.woocommerce.android.cardreader.connection.event.CardReaderBatteryStatus
import com.woocommerce.android.cardreader.payments.CardPaymentStatus
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardDetails
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Order.CouponLine
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderType
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderInteracRefundErrorMapper
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderInteracRefundableChecker
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentCollectibilityChecker
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentErrorMapper
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderHelper
import com.woocommerce.android.ui.payments.cardreader.payment.PaymentFlowError
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentController
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState.CardReaderPaymentState
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentStateProvider
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderTrackCanceledFlowAction
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptHelper
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptShare
import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.products.RefreshProductsSignal
import com.woocommerce.android.ui.woopos.cardpayment.WooPosIsCardPaymentEnabledForCountry
import com.woocommerce.android.ui.woopos.cardreader.MissingFineLocationPermissionException
import com.woocommerce.android.ui.woopos.cardreader.WooPosBuiltInReaderConnector
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.cardreader.WooPosIsTapToPayAvailable
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderPaymentFlow
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderSession
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.BackFromCheckoutToCartClicked
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.OrderCreated
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.WooPosOrderCreatedData
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventReceiver
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsUIEvent.OnBackClicked
import com.woocommerce.android.ui.woopos.localcatalog.WooPosPerformLocalCatalogIncrementalSync
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptButtonState
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptCoordinator
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptEvent
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailure
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureAction
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.WooPosNetworkStatus
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CreateNewOrderTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.EmailReceiptTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTrackingDataKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosElapsedTime
import com.woocommerce.android.ui.woopos.util.analytics.WooPosPaymentStateAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosPaymentsFlowTrackerEventProvider
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.UiStringParser
import com.woocommerce.android.util.WooErrorTestUtils
import com.woocommerce.android.viewmodel.ResourceProvider
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.isA
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertFalse

@ExperimentalCoroutinesApi
class WooPosTotalsViewModelTest {

    @Rule
    @JvmField
    val rule = InstantTaskExecutorRule()

    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    private val networkStatus: WooPosNetworkStatus = mock()

    private val childrenToParentEventSender: WooPosChildrenToParentEventSender = mock()
    private val timingClock = mock<WooPosElapsedTime>()
    private val timingData = WooPosAnalyticsTrackingDataKeeper(timingClock)
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) }.thenReturn("")
    }
    private val cardReaderManager: CardReaderManager = mock()
    private val orderRepository: OrderDetailRepository = mock()
    private val selectedSite: SelectedSite = mock()
    private val appPrefs: AppPrefs = mock()
    private val paymentCollectibilityChecker: CardReaderPaymentCollectibilityChecker = mock()
    private val interacRefundableChecker: CardReaderInteracRefundableChecker = mock()
    private val tracker: PaymentsFlowTracker = mock()
    private val trackCanceledFlow = CardReaderTrackCanceledFlowAction(tracker)
    private val currencyFormatter: CurrencyFormatter = mock()
    private val errorMapper: CardReaderPaymentErrorMapper = mock()
    private val interacRefundErrorMapper: CardReaderInteracRefundErrorMapper = mock()
    private val wooStore: WooCommerceStore = mock()
    private val cardReaderTrackingInfoKeeper: CardReaderTrackingInfoKeeper = mock()
    private val paymentStateProvider = CardReaderPaymentStateProvider()
    private val cardReaderPaymentOrderHelper: CardReaderPaymentOrderHelper = mock()
    private val paymentReceiptHelper: PaymentReceiptHelper = mock()
    private val cardReaderOnboardingChecker: CardReaderOnboardingChecker = mock()
    private val paymentReceiptShare: PaymentReceiptShare = mock()
    private val uiStringParser: UiStringParser = mock()
    private val wooPosLogWrapper: WooPosLogWrapper = mock()
    private val printReceiptEvents = MutableSharedFlow<WooPosPrintReceiptEvent>()
    private val printReceiptCoordinator: WooPosPrintReceiptCoordinator = mock {
        on { events } doReturn printReceiptEvents
        on { buttonState } doReturn MutableStateFlow(WooPosPrintReceiptButtonState.Idle)
    }
    private val printReceiptCoordinatorFactory: WooPosPrintReceiptCoordinator.Factory = mock {
        on { create(any(), any()) } doReturn printReceiptCoordinator
    }
    private val refreshProductsSignal: RefreshProductsSignal = mock()
    private val crashLogging: CrashLogging = mock()
    private val paymentControllerFactory = WooPosCardReaderPaymentControllerFactory(
        cardReaderManager = cardReaderManager,
        orderRepository = orderRepository,
        selectedSite = selectedSite,
        appPrefs = appPrefs,
        paymentCollectibilityChecker = paymentCollectibilityChecker,
        interacRefundableChecker = interacRefundableChecker,
        tracker = tracker,
        trackCancelledFlow = trackCanceledFlow,
        currencyFormatter = currencyFormatter,
        errorMapper = errorMapper,
        interacRefundErrorMapper = interacRefundErrorMapper,
        wooStore = wooStore,
        dispatchers = coroutinesTestRule.testDispatchers,
        cardReaderTrackingInfoKeeper = cardReaderTrackingInfoKeeper,
        paymentStateProvider = paymentStateProvider,
        cardReaderPaymentOrderHelper = cardReaderPaymentOrderHelper,
        paymentReceiptHelper = paymentReceiptHelper,
        cardReaderOnboardingChecker = cardReaderOnboardingChecker,
        paymentReceiptShare = paymentReceiptShare,
        refreshProductsSignal = refreshProductsSignal,
        newOrderNotificationSuppressionCache = mock(),
        crashLogging = crashLogging,
    )

    private fun createMockSavedStateHandle(): SavedStateHandle {
        return SavedStateHandle(
            mapOf(
                "orderId" to EMPTY_ORDER_ID,
                "totalsViewState" to WooPosTotalsViewState.Loading
            )
        )
    }

    private val readerWaitingForInput = MutableSharedFlow<Unit>()
    private val cardReaderFacade: WooPosCardReaderFacade = mock {
        on { readerWaitingForInput }.thenReturn(readerWaitingForInput)
    }
    private val accessState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val accessSession: WooPosAccessSession = mock {
        on { state }.thenReturn(accessState)
    }
    private val autoLock: WooPosAutoLock = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val performIncrementalSyncUseCase: WooPosPerformLocalCatalogIncrementalSync = mock()
    private val productsDataSource: WooPosProductsDataSource = mock()
    private val isTapToPayAvailable: WooPosIsTapToPayAvailable = mock {
        on { invoke() } doReturn false
    }
    private val isCardPaymentEnabledForCountry: WooPosIsCardPaymentEnabledForCountry = mock {
        on { invoke() } doReturn true
    }
    private val featureFlagRepository: FeatureFlagRepository = mock()
    private val builtInReaderConnector: WooPosBuiltInReaderConnector = mock()
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus = mock {
        on { invoke() } doReturn TapToPayAvailabilityStatus.Result.Available
    }
    private val remoteReaderSession: WooPosRemoteReaderSession = mock {
        on { state }.thenReturn(MutableStateFlow(WooPosRemoteReaderSession.State.Idle))
    }
    private val remoteReaderPaymentFlow: WooPosRemoteReaderPaymentFlow = mock()

    private fun cartWithCoupon() = listOf(
        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
        WooPosItemsViewModel.ItemClickedData.Coupon(id = COUPON_ID, couponCode = "TEST"),
    )

    private companion object {
        private const val EMPTY_ORDER_ID = -1L
        private const val CREATED_ORDER_ID = 23L
        private const val NEXT_CREATED_ORDER_ID = 24L
        private const val PREVIOUS_ORDER_ID = 22L
        private const val COUPON_ID = 10L
    }

    @Before
    fun setUp() = runTest {
        whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(mock())))
        whenever(cardReaderManager.batteryStatus).thenAnswer { flow { emit(CardReaderBatteryStatus.Unknown) } }
        whenever(cardReaderManager.collectPayment(any())).thenAnswer {
            flow<CardPaymentStatus> { }
        }
        whenever(cardReaderManager.retryCollectPayment(any(), any())).thenAnswer {
            flow<CardPaymentStatus> { }
        }
        whenever(cardReaderManager.displayBluetoothCardReaderMessages).thenAnswer {
            flow<BluetoothCardReaderMessages> {}
        }
        whenever(cardReaderFacade.readerStatus).thenAnswer { cardReaderManager.readerStatus }
        whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
            WooPosProductsDataSource.SyncStrategy.REMOTE
        )
    }

    @Test
    fun `given an existing checkout, when products or coupons are removed, then sync timing restarts without tap count`() = runTest {
        // GIVEN
        val items = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L))
        val events = MutableStateFlow<ParentToChildrenEvent>(ParentToChildrenEvent.CheckoutClicked(items))
        val receiver = mock<WooPosParentToChildrenEventReceiver> { on { this.events }.thenReturn(events) }
        val repository = mock<WooPosTotalsRepository>()
        whenever(repository.createOrderFromCartItems(any())).thenReturn(Result.failure(Exception("sync failed")))
        createViewModel(parentToChildrenEventReceiver = receiver, totalsRepository = repository)
        advanceUntilIdle()
        // WHEN
        whenever(timingClock.milliseconds()).thenReturn(100L)
        events.value = ParentToChildrenEvent.ProductsRemoved(items)
        advanceUntilIdle()
        whenever(timingClock.milliseconds()).thenReturn(130L)
        val afterProducts = timingData.cardPaymentTiming()
        whenever(timingClock.milliseconds()).thenReturn(200L)
        events.value = ParentToChildrenEvent.CouponsRemoved(items)
        advanceUntilIdle()
        whenever(timingClock.milliseconds()).thenReturn(230L)
        val afterCoupons = timingData.cardPaymentTiming()
        // THEN
        assertThat(afterProducts).containsEntry("pos_time_since_checkout_started_ms", 30L)
        assertThat(afterCoupons).containsEntry("pos_time_since_checkout_started_ms", 30L)
        assertThat(timingData.checkoutButtonTapsCount).isEqualTo(1)
    }

    @Test
    fun `given back from checkout event, when vm created, then state is idle`() = runTest {
        // GIVEN
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(MutableStateFlow(ParentToChildrenEvent.BackFromCheckoutToCartClicked))
        }
        val savedState = createMockSavedStateHandle()

        // WHEN
        val viewModel = createViewModel(
            savedState = savedState,
            parentToChildrenEventReceiver = parentToChildrenEventReceiver
        )

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosTotalsViewState.Idle)
    }

    @Test
    fun `given checkout state, when BackFromCheckoutToCartClicked, then state is idle`() = runTest {
        // GIVEN
        val events = MutableStateFlow<ParentToChildrenEvent>(
            ParentToChildrenEvent.CheckoutClicked(
                listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                )
            )
        )
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(parentToChildrenEventFlow = events)
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)

        // WHEN
        events.value = ParentToChildrenEvent.BackFromCheckoutToCartClicked
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosTotalsViewState.Idle)
    }

    @Test
    fun `given back from checkout, when reader connects, then payment is not started`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val events = MutableStateFlow<ParentToChildrenEvent>(
            ParentToChildrenEvent.CheckoutClicked(
                listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L))
            )
        )
        createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory,
            itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)),
            parentToChildrenEventFlow = events,
        )
        events.value = ParentToChildrenEvent.BackFromCheckoutToCartClicked
        advanceUntilIdle()

        // WHEN
        readerStatus.value = CardReaderStatus.Connected(mock())
        advanceUntilIdle()

        // THEN
        verify(mockCardReaderPaymentController, never()).start()
    }

    @Test
    @Suppress("LongMethod")
    fun `given checkout started, when vm created, then order creation is started`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
            .thenReturn("No internet")

        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(
                id = 1L
            )
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }

        val order = Order.getEmptyOrder(
            dateCreated = Date(),
            dateModified = Date()
        ).copy(
            id = 123L,
            totalTax = BigDecimal("2.00"),
            items = listOf(
                Order.Item.EMPTY.copy(
                    productId = 1L,
                    subtotal = BigDecimal("1.00"),
                )
            ),
            productsTotal = BigDecimal("3.00"),
            total = BigDecimal("5.00"),
        )

        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(Result.success(order))
        }

        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(BigDecimal("1.00")) }.thenReturn("$1.00")
            on { invoke(BigDecimal("2.00")) }.thenReturn("$2.00")
            on { invoke(BigDecimal("3.00")) }.thenReturn("$3.00")
            on { invoke(BigDecimal("5.00")) }.thenReturn("$5.00")
        }

        // WHEN
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assert(state.totals is WooPosTotalsViewState.Totals.Visible)
        val castedTotals = state.totals as WooPosTotalsViewState.Totals.Visible
        assertThat(castedTotals.orderTotalText).isEqualTo("$5.00")
        assertThat(castedTotals.orderTaxText).isEqualTo("$2.00")
        assertThat(castedTotals.orderSubtotalText).isEqualTo("$3.00")
        verify(totalsRepository).createOrderFromCartItems(itemClickedData)
    }

    @Test
    fun `given order has custom amounts, when checkout starts, then custom amounts total is shown`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        val itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData)))
        }
        val order = Order.getEmptyOrder(dateCreated = Date(), dateModified = Date()).copy(
            id = 123L,
            items = listOf(Order.Item.EMPTY.copy(productId = 1L)),
            productsTotal = BigDecimal("3.00"),
            feesLines = listOf(Order.FeeLine.EMPTY.copy(total = BigDecimal("12.50"))),
            total = BigDecimal("15.50"),
        )
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(Result.success(order))
        }
        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(any()) }.thenReturn("")
            on { invoke(BigDecimal("12.50")) }.thenReturn("$12.50")
        }

        // WHEN
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // THEN
        val totals = (viewModel.state.value as WooPosTotalsViewState.Checkout).totals
        assertThat((totals as WooPosTotalsViewState.Totals.Visible).orderCustomAmountsText).isEqualTo("$12.50")
    }

    @Test
    fun `given checkout started and successfully created order, when vm created, then totals state correctly calculated`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
                .thenReturn("Getting ready")
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
                .thenReturn("Checking order")
            whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
                .thenReturn("No internet")
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val order = Order.getEmptyOrder(
                dateCreated = Date(),
                dateModified = Date()
            ).copy(
                totalTax = BigDecimal("2.00"),
                items = listOf(
                    Order.Item.EMPTY.copy(
                        productId = 1L,
                        subtotal = BigDecimal("1.00"),
                    ),
                    Order.Item.EMPTY.copy(
                        subtotal = BigDecimal("1.00"),
                    ),
                    Order.Item.EMPTY.copy(
                        subtotal = BigDecimal("1.00"),
                    )
                ),
                total = BigDecimal("5.00"),
                productsTotal = BigDecimal("3.00"),
            )
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                    Result.success(order)
                )
            }
            val priceFormat: WooPosFormatPrice = mock {
                on { invoke(BigDecimal("2.00")) }.thenReturn("2.00$")
                on { invoke(BigDecimal("3.00")) }.thenReturn("3.00$")
                on { invoke(BigDecimal("5.00")) }.thenReturn("5.00$")
            }

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
                priceFormat = priceFormat,
            )

            // THEN
            val state = viewModel.state.value as WooPosTotalsViewState.Checkout
            val castedTotals = state.totals as WooPosTotalsViewState.Totals.Visible
            assertThat(castedTotals.orderTotalText).isEqualTo("5.00$")
            assertThat(castedTotals.orderTaxText).isEqualTo("2.00$")
            assertThat(castedTotals.orderSubtotalText).isEqualTo("3.00$")
        }

    @Test
    fun `when OnNewTransactionClicked, then sends OnNewTransactionStarted to parent`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
                .thenReturn("Payment failed")
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(mock())
            }
            val savedState = createMockSavedStateHandle()
            val viewModel = createViewModel(
                savedState = savedState,
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            )

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnNewTransactionClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.OnNewTransactionStarted)
        }

    @Test
    fun `given OnNewTransactionClicked, should track event`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
                .thenReturn("Payment failed")
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(mock())
            }
            val savedState = createMockSavedStateHandle()
            val viewModel = createViewModel(
                savedState = savedState,
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            )

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnNewTransactionClicked)

            // THEN
            verify(analyticsTracker).track(CreateNewOrderTapped)
        }

    @Test
    fun `given order creation fails, when vm created, then error state is shown`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val errorMessage = "Order creation failed"
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                Result.failure(Exception(errorMessage))
            )
        }

        val resourceProvider: ResourceProvider = mock {
            on { getString(any()) }.thenReturn(errorMessage)
        }

        val savedState = createMockSavedStateHandle()

        // WHEN
        val viewModel = createViewModel(
            resourceProvider = resourceProvider,
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            savedState = savedState,
        )

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosTotalsViewState.Error::class.java)
        state as WooPosTotalsViewState.Error
        assertThat(state.message).isEqualTo(errorMessage)
    }

    @Test
    fun `when RetryClicked event is triggered, should retry creating order and show loading state`() = runTest {
        // GIVEN
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val errorMessage = "Order creation failed"
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                Result.failure(Exception(errorMessage))
            )
        }

        val resourceProvider: ResourceProvider = mock {
            on { getString(any()) }.thenReturn(errorMessage)
        }

        val savedState = createMockSavedStateHandle()
        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(BigDecimal("1.00")) }.thenReturn("$1.00")
            on { invoke(BigDecimal("2.00")) }.thenReturn("$2.00")
            on { invoke(BigDecimal("3.00")) }.thenReturn("$3.00")
            on { invoke(BigDecimal("5.00")) }.thenReturn("$5.00")
        }

        val viewModel = createViewModel(
            resourceProvider = resourceProvider,
            savedState = savedState,
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.RetryOrderCreationClicked)

        // Ensure that the view model state transitions to error state
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Error::class.java)

        // Mock repository to simulate success on retry
        val order = createNonEmptyOrder()

        whenever(totalsRepository.createOrderFromCartItems(itemClickedData)).thenReturn(
            Result.success(order)
        )

        // Trigger RetryOrderCreationClicked again to simulate a successful retry
        viewModel.onUIEvent(WooPosTotalsUIEvent.RetryOrderCreationClicked)
    }

    @Test
    fun `when order is created, then should track order creation success`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
            .thenReturn("No internet")
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }

        val order = Order.getEmptyOrder(
            dateCreated = Date(),
            dateModified = Date()
        ).copy(
            id = 123L,
            totalTax = BigDecimal("2.00"),
            items = listOf(
                Order.Item.EMPTY.copy(
                    productId = 1L,
                    subtotal = BigDecimal("1.00"),
                )
            ),
            productsTotal = BigDecimal("3.00"),
            total = BigDecimal("5.00"),
        )

        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(Result.success(order))
        }

        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(BigDecimal("2.00")) }.thenReturn("2.00$")
            on { invoke(BigDecimal("3.00")) }.thenReturn("3.00$")
            on { invoke(BigDecimal("5.00")) }.thenReturn("5.00$")
        }

        // WHEN
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        val castedTotals = state.totals as WooPosTotalsViewState.Totals.Visible
        assertThat(castedTotals.orderSubtotalText).isEqualTo("3.00$")
        assertThat(castedTotals.orderTaxText).isEqualTo("2.00$")
        assertThat(castedTotals.orderTotalText).isEqualTo("5.00$")
        verify(totalsRepository).createOrderFromCartItems(itemClickedData)
    }

    @Test
    fun `when fails to create order, then should track order creation failure`() = runTest {
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val errorMessage = "Order creation failed"
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                Result.failure(
                    WooException(
                        WooError(
                            WooErrorType.INVALID_COUPON,
                            BaseRequest.GenericErrorType.INVALID_RESPONSE,
                            errorMessage
                        )
                    )
                )
            )
        }

        val resourceProvider: ResourceProvider = mock {
            on { getString(any()) }.thenReturn(errorMessage)
        }

        createViewModel(
            resourceProvider = resourceProvider,
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
        )

        verify(
            analyticsTracker
        ).track(
            WooPosAnalyticsEvent.Error.OrderCreationError(
                WooPosTotalsViewModel::class,
                "INVALID_COUPON",
                errorMessage
            )
        )
    }

    @Test
    fun `given reader connected, when order created, then payment collection started`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_preparing_reader_for_payment))
            .thenReturn("Preparing reader for payment")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
            .thenReturn("Payment failed")
        whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_again))
            .thenReturn("Try again")
        whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")

        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.LoadingData({})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

        whenever(networkStatus.isConnected()).thenReturn(true)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory
        )

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.readerStatus).isInstanceOf(WooPosTotalsViewState.ReaderStatus.Preparing::class.java)
    }

    @Test
    fun `given there is no internet, then collect payment method is not called`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready)).thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order)).thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message)).thenReturn("No internet")
        whenever(networkStatus.isConnected()).thenReturn(false)
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(
                id = 1L
            )
        )
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val order = createNonEmptyOrder(listOf(1L))
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                Result.success(order)
            )
        }
        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(BigDecimal("2.00")) }.thenReturn("2.00$")
            on { invoke(BigDecimal("3.00")) }.thenReturn("3.00$")
            on { invoke(BigDecimal("5.00")) }.thenReturn("5.00$")
        }

        // WHEN
        createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // THEN
        verify(cardReaderManager, never()).collectPayment(any())
    }

    @Test
    fun `given there is no internet, then parent is informed`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(false)
        whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))

        // WHEN
        createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        verify(cardReaderManager, never()).collectPayment(any())
        verify(childrenToParentEventSender).sendToParent(
            ChildToParentEvent.ToastMessageDisplayed(
                message = "No internet"
            )
        )
    }

    @Test
    fun `given order with discounted line item, when order created, then discounted flags are sent to cart`() =
        runTest {
            // GIVEN
            val orderItems = listOf(
                Order.Item.EMPTY.copy(productId = 1L, subtotal = BigDecimal("1.00"), total = BigDecimal("1.00")),
                Order.Item.EMPTY.copy(productId = 2L, subtotal = BigDecimal("1.00"), total = BigDecimal("0.50")),
            )

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                ),
                orderItems = orderItems,
            )
            advanceUntilIdle()

            // THEN
            val captor = argumentCaptor<ChildToParentEvent>()
            verify(childrenToParentEventSender, atLeastOnce()).sendToParent(captor.capture())
            val orderCreated = captor.allValues.filterIsInstance<ChildToParentEvent.OrderCreated>().single()
            assertThat(orderCreated.data.updatedProducts.map { it.discounted }).containsExactly(false, true)
        }

    @Test
    fun `given order with discounted variation line item, when order created, then discounted flags are sent to cart`() =
        runTest {
            // GIVEN
            val orderItems = listOf(
                Order.Item.EMPTY.copy(
                    productId = 100L,
                    variationId = 101L,
                    subtotal = BigDecimal("1.00"),
                    total = BigDecimal("1.00")
                ),
                Order.Item.EMPTY.copy(
                    productId = 100L,
                    variationId = 102L,
                    subtotal = BigDecimal("1.00"),
                    total = BigDecimal("0.50")
                ),
            )

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Variation(productId = 100L, id = 101L),
                    WooPosItemsViewModel.ItemClickedData.Product.Variation(productId = 100L, id = 102L),
                ),
                orderItems = orderItems,
            )
            advanceUntilIdle()

            // THEN
            val captor = argumentCaptor<ChildToParentEvent>()
            verify(childrenToParentEventSender, atLeastOnce()).sendToParent(captor.capture())
            val orderCreated = captor.allValues.filterIsInstance<ChildToParentEvent.OrderCreated>().single()
            val updatedVariations = orderCreated.data.updatedProducts
                .filterIsInstance<WooPosOrderCreatedData.ProductInfo.Variation>()
            assertThat(updatedVariations.map { it.variationId to it.discounted })
                .containsExactly(101L to false, 102L to true)
        }

    @Test
    fun `given line item with rounding delta only, when order created, then discounted flag is false`() =
        runTest {
            // GIVEN
            val orderItems = listOf(
                Order.Item.EMPTY.copy(productId = 1L, subtotal = BigDecimal("1.00"), total = BigDecimal("0.999")),
            )

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                ),
                orderItems = orderItems,
            )
            advanceUntilIdle()

            // THEN
            val captor = argumentCaptor<ChildToParentEvent>()
            verify(childrenToParentEventSender, atLeastOnce()).sendToParent(captor.capture())
            val orderCreated = captor.allValues.filterIsInstance<ChildToParentEvent.OrderCreated>().single()
            assertThat(orderCreated.data.updatedProducts.map { it.discounted }).containsExactly(false)
        }

    @Test
    fun `given reader not connected, when checkout clicked, then should show error`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(false)
        val readerStatus: StateFlow<CardReaderStatus> =
            MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
        whenever(cardReaderManager.readerStatus).thenReturn(readerStatus)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.readerStatus).isNotNull()
        with(state.readerStatus as WooPosTotalsViewState.ReaderStatus.Disconnected) {
            assertThat(title).isEqualTo("Reader not connected")
            assertThat(subtitle).isEqualTo("To process this payment, please connect your reader.")
            assertThat(actionButtonLabel).isEqualTo("Connect to reader")
        }
    }

    @Test
    fun `given reader connected, when checkout clicked, then should hide error`() = runTest {
        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.readerStatus).isInstanceOf(WooPosTotalsViewState.ReaderStatus.Preparing::class.java)
    }

    @Test
    fun `given reader not connected, when checkout clicked and error CTA clicked, then should send show connection dialog event`() =
        runTest {
            // GIVEN
            val readerStatus: StateFlow<CardReaderStatus> =
                MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
            whenever(cardReaderManager.readerStatus).thenReturn(readerStatus)

            // WHEN
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()
            assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
            viewModel.onUIEvent(WooPosTotalsUIEvent.ConnectReaderClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
        }

    @Test
    fun `given order draft created, when OnMarkOrderAsPaidClicked, then track analytic and emit ToMarkOrderAsPaid`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()
            assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnMarkOrderAsPaidClicked)

            // THEN
            verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CheckoutMarkAsPaidTapped)
            verify(childrenToParentEventSender).sendToParent(
                isA<ChildToParentEvent.NavigationEvent.ToMarkOrderAsPaid>(),
            )
        }

    @Test
    fun `given no order draft, when OnMarkOrderAsPaidClicked, then do not emit navigation event`() = runTest {
        // GIVEN
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(MutableStateFlow(ParentToChildrenEvent.BackFromCheckoutToCartClicked))
        }
        val viewModel = createViewModel(parentToChildrenEventReceiver = parentToChildrenEventReceiver)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnMarkOrderAsPaidClicked)

        // THEN
        verify(childrenToParentEventSender, never()).sendToParent(
            isA<ChildToParentEvent.NavigationEvent.ToMarkOrderAsPaid>(),
        )
    }

    @Test
    fun `given no order draft, when OnCashPaymentClicked, then do not emit navigation event`() = runTest {
        // GIVEN
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(MutableStateFlow(ParentToChildrenEvent.BackFromCheckoutToCartClicked))
        }
        val viewModel = createViewModel(parentToChildrenEventReceiver = parentToChildrenEventReceiver)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)

        // THEN
        verify(childrenToParentEventSender, never()).sendToParent(
            isA<ChildToParentEvent.NavigationEvent.ToCashPayment>(),
        )
    }

    @Test
    fun `given order draft created, when OnScanToPayClicked, then track analytic and emit ToScanToPay`() = runTest {
        // GIVEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnScanToPayClicked)

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CheckoutScanToPayPaymentTapped)
        verify(childrenToParentEventSender).sendToParent(
            isA<ChildToParentEvent.NavigationEvent.ToScanToPay>(),
        )
    }

    @Test
    fun `given no order draft, when OnScanToPayClicked, then do not emit navigation event`() = runTest {
        // GIVEN
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(MutableStateFlow(ParentToChildrenEvent.BackFromCheckoutToCartClicked))
        }
        val viewModel = createViewModel(parentToChildrenEventReceiver = parentToChildrenEventReceiver)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnScanToPayClicked)

        // THEN
        verify(childrenToParentEventSender, never()).sendToParent(
            isA<ChildToParentEvent.NavigationEvent.ToScanToPay>(),
        )
    }

    @Test
    fun `given order draft created, when reader connects, then start payment automatically`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)

        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        readerStatus.value = CardReaderStatus.Connected(mock())

        // THEN
        verify(mockCardReaderPaymentController).start()
    }

    @Test
    fun `given order draft created, when built-in reader connects, then do not auto-collect`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)

        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        val builtInReader: CardReader = mock {
            on { type } doReturn ReaderType.BuildInReader.TapToPayDevice.name
        }

        // WHEN
        readerStatus.value = CardReaderStatus.Connected(builtInReader)

        // THEN
        verify(mockCardReaderPaymentController, never()).start()
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.readerStatus).isInstanceOf(WooPosTotalsViewState.ReaderStatus.Disconnected::class.java)
    }

    @Test
    fun `given order draft created, when reader disconnects, then should abort payment action`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connected(mock()))
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)

        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        // WHEN
        readerStatus.value = CardReaderStatus.NotConnected()

        // THEN
        verify(mockCardReaderPaymentController).stop()
        verify(mockCardReaderPaymentController).onBackPressed()
    }

    @Test
    fun `given card collection started, when OnCashPaymentClicked, then stop card collection`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)

        // THEN
        verify(mockCardReaderPaymentController).stop()
    }

    @Test
    fun `given reader ready, when switching to QR, then checkout releases inactivity pause`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val controller: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(controller)
        whenever(controller.paymentState).thenReturn(
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        )
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        assertThat(vm.state.value.isPaymentInProgress).isTrue()
        clearInvocations(autoLock)

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.OnScanToPayClicked)
        advanceUntilIdle()

        // THEN
        assertThat(vm.state.value.isPaymentInProgress).isFalse()
        verify(autoLock).onPaymentInProgressChanged(vm, false)
    }

    @Test
    fun `given card collection started, when OnScanToPayClicked, then stop card collection`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnScanToPayClicked)

        // THEN
        verify(mockCardReaderPaymentController).stop()
    }

    @Test
    fun `given card collection started, when OnMarkOrderAsPaidClicked, then stop card collection`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnMarkOrderAsPaidClicked)

        // THEN
        verify(mockCardReaderPaymentController).stop()
    }

    @Test
    fun `given card collection started, when paid by cash, then card payment is cancelled only once order is paid`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        whenever(resourceProvider.getString(R.string.woopos_totals_success_payment_cash, "5.00$"))
            .thenReturn("Paid 5.00$ in Cash")
        val parentToChildrenEventFlow = MutableStateFlow<ParentToChildrenEvent>(
            ParentToChildrenEvent.CheckoutClicked(
                listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                )
            )
        )
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory,
            parentToChildrenEventFlow = parentToChildrenEventFlow,
        )

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)

        // THEN
        verify(mockCardReaderPaymentController).stop()
        verify(mockCardReaderPaymentController, never()).onBackPressed()

        // WHEN
        parentToChildrenEventFlow.value = ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CASH)

        // THEN
        verify(mockCardReaderPaymentController, times(1)).onBackPressed()
    }

    @Test
    fun `given card collection cancelled by cash payment, when OnScreenResumed, then restart card collection`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)
        clearInvocations(mockCardReaderPaymentController)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnScreenResumed)

        // THEN
        verify(mockCardReaderPaymentController).start()
    }

    @Test
    fun `given card collection in progress, when OnScreenResumed, then do not restart card collection`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        clearInvocations(mockCardReaderPaymentController)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnScreenResumed)

        // THEN
        verify(mockCardReaderPaymentController, never()).start()
    }

    @Test
    fun `given payment capturing, when reader disconnects before processing screen shows, then payment is not stopped`() =
        runTest {
            // GIVEN
            whenever(networkStatus.isConnected()).thenReturn(true)
            val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connected(mock()))
            whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.PaymentCapturing.ExternalReaderPaymentCapturing("")

            // WHEN
            readerStatus.value = CardReaderStatus.NotConnected()
            advanceUntilIdle()

            // THEN
            verify(mockCardReaderPaymentController, never()).stop()
            verify(mockCardReaderPaymentController, never()).onBackPressed()
        }

    @Test
    fun `given a card payment, when it succeeds, then the coordinator gets the order id and card details`() =
        runTest {
            // GIVEN
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(cardReaderFacade.readerStatus)
                .thenReturn(MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connected(mock())))
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            val cardDetails = CardDetails(brand = "visa", last4 = "4242")

            // WHEN
            paymentState.value = CardReaderPaymentState.PaymentSuccessful.ExternalReaderPaymentSuccessful(
                amountWithCurrencyLabel = "",
                onPrintReceiptClicked = {},
                onSendReceiptClicked = {},
                onSaveUserClicked = {},
                cardDetails = cardDetails,
            )
            advanceUntilIdle()

            // THEN
            verify(printReceiptCoordinator, atLeastOnce()).onOrderPaidByCard(CREATED_ORDER_ID, cardDetails)
        }

    @Test
    fun `given order draft created and reader connected, when card tapped, should show payment processing screen`() =
        runTest {
            // GIVEN
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_title
                )
            ).thenReturn("Processing payment")
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_subtitle
                )
            ).thenReturn("Please wait…")
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

            // WHEN
            paymentState.value = CardReaderPaymentState.PaymentCapturing.ExternalReaderPaymentCapturing("")
            advanceUntilIdle()

            // THEN
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentInProgress::class.java)
        }

    @Test
    fun `given order draft created and reader connected, when reader is ready, should show ready for payment state`() =
        runTest {
            // GIVEN
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_title
                )
            ).thenReturn("Processing payment")
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_subtitle
                )
            ).thenReturn("Please wait…")
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

            // WHEN
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

            // THEN
            val totalState = vm.state.value as WooPosTotalsViewState.Checkout
            assertThat(totalState.readerStatus).isInstanceOf(
                WooPosTotalsViewState.ReaderStatus.ReadyForPayment::class.java
            )
            verify(autoLock).onPaymentInProgressChanged(vm, true)
        }

    @Test
    fun `given order draft created and reader connected, when payment is captured, should show processing state`() =
        runTest {
            // GIVEN
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_title
                )
            ).thenReturn("Processing payment")
            whenever(
                resourceProvider.getString(
                    R.string.woopos_success_totals_payment_processing_subtitle
                )
            ).thenReturn("Please wait…")
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

            // WHEN
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.PaymentCapturing.ExternalReaderPaymentCapturing("")
            advanceUntilIdle()

            // THEN
            val processingState = vm.state.value as WooPosTotalsViewState.PaymentInProgress
            assertThat(processingState).isInstanceOf(WooPosTotalsViewState.PaymentInProgress::class.java)
            with(processingState) {
                assertThat(title).isEqualTo("Processing payment")
                assertThat(subtitle).isEqualTo("Please wait…")
            }
        }

    @Test
    fun `given order draft created and reader connected, when payment is processed, then should show checkout with ready for payment`() =
        runTest {
            // GIVEN
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

            // WHEN
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            advanceUntilIdle()

            // THEN
            val checkoutState = vm.state.value as WooPosTotalsViewState.Checkout
            assertThat(checkoutState.readerStatus).isInstanceOf(
                WooPosTotalsViewState.ReaderStatus.ReadyForPayment::class.java
            )
        }

    @Test
    fun `given order contains discount, when order draft created, should propagate discount`() =
        runTest {
            // GIVEN
            val discountTotal = BigDecimal("1.00")

            // WHEN
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(discountTotal = discountTotal)

            // THEN
            assertThat(
                ((vm.state.value as WooPosTotalsViewState.Checkout).totals as WooPosTotalsViewState.Totals.Visible)
                    .orderDiscountText
            ).isNotNull()
        }

    @Test
    fun `given payment failed with retry action, when retry clicked, then should retry previous payment action`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            val failedPaymentRetryAction: () -> Unit = mock()
            paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.NoNetwork, failedPaymentRetryAction
            )
            advanceUntilIdle()
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            assertTrue(
                (paymentState.value as CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment).onRetry != null
            )

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)

            // THEN
            verify(failedPaymentRetryAction).invoke()
        }

    @Test
    fun `given capture outcome unknown, when payment fails, then not confirmed state with check status shown`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            whenever(resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_title))
                .thenReturn("Payment not confirmed")
            whenever(resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_check_status))
                .thenReturn("Check payment status")
            whenever(resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_message))
                .thenReturn("The card may already have been charged.")
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)

            // WHEN
            paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.CaptureOutcomeUnknown, onRetry = {}
            )
            advanceUntilIdle()

            // THEN
            val state = vm.state.value as WooPosTotalsViewState.PaymentFailed
            assertThat(state.title).isEqualTo("Payment not confirmed")
            assertThat(state.subtitle).isEqualTo("The card may already have been charged.")
            assertThat(state.retryPaymentButtonLabel).isEqualTo("Check payment status")
            assertThat(state.isReturnToCheckoutButtonVisible).isTrue()
        }

    @Test
    fun `given payment failed without retry action, when retry clicked, then should cancel previous payment action and start again`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_title))
                .thenReturn("Processing payment")
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle))
                .thenReturn("Please wait…")
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
                .thenReturn("Payment failed")
            whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")
            whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_another_payment_method))
                .thenReturn("Try another payment method")
            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.Cancelable(
                errorType = PaymentFlowError.NoNetwork, onRetry = null, onCancel = {}, amountWithCurrencyLabel = ""
            )
            advanceUntilIdle()
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            assertTrue(
                (paymentState.value as CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment).onRetry == null
            )

            // WHEN
            clearInvocations(mockCardReaderPaymentController)
            vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)

            // THEN
            verify(mockCardReaderPaymentController).stop()
            verify(mockCardReaderPaymentController).start()
        }

    @Test
    fun `given payment failed without retry action, when retry clicked, then should go back to checkout`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_title))
            .thenReturn("Processing payment")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle))
            .thenReturn("Please wait…")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
            .thenReturn("Payment failed")
        whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_another_payment_method))
            .thenReturn("Try another payment method")
        whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")

        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
        paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.Cancelable(
            errorType = PaymentFlowError.NoNetwork, onRetry = null, onCancel = {}, amountWithCurrencyLabel = ""
        )
        advanceUntilIdle()

        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
        assertTrue(
            (paymentState.value as CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment).onRetry == null
        )

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given payment failed, when go back to checkout clicked, then should inform home about the situation`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
                .thenReturn("Payment failed")
            whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_again))
                .thenReturn("Try payment again")
            whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")

            givenCardReaderConnectedAndNetworkAvailable()
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
            val paymentState =
                MutableStateFlow<CardReaderPaymentOrRefundState>(
                    CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                )
            whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)
            val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.NoNetwork, {}
            )
            advanceUntilIdle()
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `given payment not confirmed and order paid on server, when go back to checkout clicked, then checks payment status`() =
        runTest {
            // GIVEN
            var retryCount = 0
            val vm = givenPaymentNotConfirmed(datePaidOnServer = Date(), onRetry = { retryCount++ })

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
            advanceUntilIdle()

            // THEN
            assertThat(retryCount).isEqualTo(1)
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `given payment not confirmed and order paid on server, when back clicked, then checks payment status`() =
        runTest {
            // GIVEN
            var retryCount = 0
            val vm = givenPaymentNotConfirmed(datePaidOnServer = Date(), onRetry = { retryCount++ })

            // WHEN
            vm.onUIEvent(OnBackClicked)
            advanceUntilIdle()

            // THEN
            assertThat(retryCount).isEqualTo(1)
            verify(childrenToParentEventSender, never()).sendToParent(ReturnedFromCardReaderPaymentToCheckout)
        }

    @Test
    fun `given payment not confirmed and order not paid on server, when go back to checkout clicked, then goes back`() =
        runTest {
            // GIVEN
            var retryCount = 0
            val vm = givenPaymentNotConfirmed(datePaidOnServer = null, onRetry = { retryCount++ })

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
            advanceUntilIdle()

            // THEN
            assertThat(retryCount).isEqualTo(0)
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `given payment not confirmed and order fetch fails, when go back to checkout clicked, then stays and shows toast`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_payment_status_check_failed_message))
                .thenReturn("Check failed")
            var retryCount = 0
            val vm = givenPaymentNotConfirmed(
                datePaidOnServer = null,
                onRetry = { retryCount++ },
                isFetchFailing = true,
            )

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
            advanceUntilIdle()

            // THEN
            assertThat(retryCount).isEqualTo(0)
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ToastMessageDisplayed("Check failed"))
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `given order fetch running, when payment status check starts, then does not go back to checkout after fetch`() =
        runTest {
            // GIVEN
            val orderFetchFinished = CompletableDeferred<Unit>()
            val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
            val vm = givenPaymentNotConfirmed(
                datePaidOnServer = null,
                onRetry = { paymentState.value = CardReaderPaymentState.LoadingData {} },
                orderFetchFinished = orderFetchFinished,
                paymentState = paymentState,
            )
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
            advanceUntilIdle()

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
            advanceUntilIdle()
            orderFetchFinished.complete(Unit)
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `when OnStartReceiptFlowClicked is triggered, then should track event`() =
        runTest {
            // GIVEN
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(mock())
            }
            val savedState = createMockSavedStateHandle()
            val viewModel = createViewModel(
                savedState = savedState,
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            )

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnStartReceiptFlowClicked)

            // THEN
            verify(analyticsTracker).track(EmailReceiptTapped)
        }

    @Test
    fun `when OnStartReceiptFlowClicked is triggered, then the coordinator ignores the pending print failure`() =
        runTest {
            // GIVEN
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(mock())
            }
            val viewModel = createViewModel(parentToChildrenEventReceiver = parentToChildrenEventReceiver)

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnStartReceiptFlowClicked)

            // THEN
            verify(printReceiptCoordinator).ignorePendingFailure()
        }

    @Test
    fun `given an order was created, when OnPrintReceiptClicked is triggered, then the coordinator gets the order id`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnPrintReceiptClicked)

            // THEN
            verify(printReceiptCoordinator).onPrintReceiptClicked(CREATED_ORDER_ID)
        }

    @Test
    fun `given an order was created, when the next order is created, then the print coordinator follows its order id`() =
        runTest {
            // GIVEN
            val itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L))
            val checkoutClicked = ParentToChildrenEvent.CheckoutClicked(itemClickedData)
            val events = MutableStateFlow<ParentToChildrenEvent>(checkoutClicked)
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = itemClickedData,
                parentToChildrenEventFlow = events,
                orderItems = listOf(Order.Item.EMPTY.copy(productId = 1L, subtotal = BigDecimal("1.00"))),
                nextOrderIds = listOf(NEXT_CREATED_ORDER_ID),
            )
            val currentOrderId = argumentCaptor<Flow<Long>>()
            verify(printReceiptCoordinatorFactory).create(any(), currentOrderId.capture())
            currentOrderId.firstValue.distinctUntilChanged().test {
                assertThat(awaitItem()).isEqualTo(CREATED_ORDER_ID)

                // WHEN
                events.value = ParentToChildrenEvent.BackFromCheckoutToCartClicked
                advanceUntilIdle()
                events.value = checkoutClicked
                advanceUntilIdle()

                // THEN
                assertThat(awaitItem()).isEqualTo(NEXT_CREATED_ORDER_ID)
            }
        }

    @Test
    fun `when the coordinator asks for printer setup, then the parent is asked to show the setup dialog`() =
        runTest {
            // GIVEN
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(mock())
            }
            createViewModel(parentToChildrenEventReceiver = parentToChildrenEventReceiver)

            // WHEN
            printReceiptEvents.emit(WooPosPrintReceiptEvent.ShowPrinterSetup)

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ShowReceiptPrinterSetupDialog)
        }

    @Test
    fun `given an order was created, when a receipt printer connects from setup, then the coordinator gets the order id`() =
        runTest {
            // GIVEN
            val events = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                    )
                )
            )
            createViewModelAndSetupForSuccessfulOrderCreation(parentToChildrenEventFlow = events)

            // WHEN
            events.value = ParentToChildrenEvent.ReceiptPrinterConnected

            // THEN
            verify(printReceiptCoordinator).onPrinterConnected(CREATED_ORDER_ID)
        }

    @Test
    fun `given an order was created, when its print fails, then the parent is asked to show the failure dialog`() =
        runTest {
            // GIVEN
            createViewModelAndSetupForSuccessfulOrderCreation()

            // WHEN
            printReceiptEvents.emit(
                WooPosPrintReceiptEvent.PrintFailed(CREATED_ORDER_ID, WooPosPrintReceiptFailure.PaperEmpty)
            )

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                ChildToParentEvent.ShowPrintReceiptFailureDialog(WooPosPrintReceiptFailure.PaperEmpty)
            )
        }

    @Test
    fun `given an order was created, when the print of a previous order fails, then the parent is not asked to show the failure dialog`() =
        runTest {
            // GIVEN
            createViewModelAndSetupForSuccessfulOrderCreation()

            // WHEN
            printReceiptEvents.emit(
                WooPosPrintReceiptEvent.PrintFailed(PREVIOUS_ORDER_ID, WooPosPrintReceiptFailure.PaperEmpty)
            )

            // THEN
            verify(childrenToParentEventSender, never())
                .sendToParent(isA<ChildToParentEvent.ShowPrintReceiptFailureDialog>())
        }

    @Test
    fun `given an order was created, when retry is selected after a failed print, then the coordinator gets the order id`() =
        runTest {
            // GIVEN
            val events = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                    )
                )
            )
            createViewModelAndSetupForSuccessfulOrderCreation(parentToChildrenEventFlow = events)

            // WHEN
            events.value = ParentToChildrenEvent.PrintReceiptFailureActionSelected(
                WooPosPrintReceiptFailureAction.Retry
            )

            // THEN
            verify(printReceiptCoordinator).onPrintRetryClicked(CREATED_ORDER_ID)
        }

    @Test
    fun `given an order was created, when email receipt is selected after a failed print, then email receipt opens for the order`() =
        runTest {
            // GIVEN
            val events = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                    )
                )
            )
            createViewModelAndSetupForSuccessfulOrderCreation(parentToChildrenEventFlow = events)

            // WHEN
            events.value = ParentToChildrenEvent.PrintReceiptFailureActionSelected(
                WooPosPrintReceiptFailureAction.EmailReceipt
            )

            // THEN
            verify(childrenToParentEventSender)
                .sendToParent(ChildToParentEvent.NavigationEvent.ToEmailReceipt(CREATED_ORDER_ID))
            verify(printReceiptCoordinator, never()).onPrintReceiptClicked(any())
        }

    @Test
    fun `given OrderSuccessfullyPaid event arrives via parentToChildrenEventReceiver, when payment method is CARD, then PaymentSuccess state`() =
        runTest {
            // GIVEN & WHEN
            givenCardReaderConnectedAndNetworkAvailable()
            val controller: CardReaderPaymentController = mock {
                on { paymentState }.thenReturn(
                    MutableStateFlow<CardReaderPaymentOrRefundState>(
                        CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
                    )
                )
            }
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(controller)
            whenever(resourceProvider.getString(R.string.woopos_totals_success_payment_card, "5.00$"))
                .thenReturn("Paid 5.00$ in Card")
            val parentToChildrenEventFlow = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 1L
                        ),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 2L
                        ),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 3L
                        ),
                    )
                )
            )

            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
                parentToChildrenEventFlow = parentToChildrenEventFlow,
                controllerFactory = factory,
            )
            verify(autoLock).onPaymentInProgressChanged(viewModel, true)
            clearInvocations(autoLock)
            parentToChildrenEventFlow.value = ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)

            // THEN
            assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.PaymentSuccess::class.java)
            val successState = viewModel.state.value as WooPosTotalsViewState.PaymentSuccess
            assertThat(successState.orderTotalText).isEqualTo("Paid 5.00$ in Card")
            verify(autoLock).onPaymentInProgressChanged(viewModel, false)
        }

    @Test
    fun `given OrderSuccessfullyPaid event arrives via parentToChildrenEventReceiver, when payment method is CASH, then PaymentSuccess state`() =
        runTest {
            // GIVEN & WHEN
            whenever(resourceProvider.getString(R.string.woopos_totals_success_payment_cash, "5.00$"))
                .thenReturn("Paid 5.00$ in Cash")
            val parentToChildrenEventFlow = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 1L
                        ),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 2L
                        ),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(
                            id = 3L
                        ),
                    )
                )
            )

            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
                parentToChildrenEventFlow = parentToChildrenEventFlow,
            )
            parentToChildrenEventFlow.value = ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CASH)

            // THEN
            assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.PaymentSuccess::class.java)
            val successState = viewModel.state.value as WooPosTotalsViewState.PaymentSuccess
            assertThat(successState.orderTotalText).isEqualTo("Paid 5.00$ in Cash")
        }

    @Test
    fun `given payment success state, when OnBackClicked, then sends OnNewTransactionStarted to parent`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_totals_success_payment_card, "5.00$"))
                .thenReturn("Paid 5.00$ in Card")
            val parentToChildrenEventFlow = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                    )
                )
            )
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
                parentToChildrenEventFlow = parentToChildrenEventFlow,
            )
            parentToChildrenEventFlow.value = ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)
            assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.PaymentSuccess::class.java)

            // WHEN
            viewModel.onUIEvent(OnBackClicked)
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.OnNewTransactionStarted)
            verify(childrenToParentEventSender, never()).sendToParent(BackFromCheckoutToCartClicked)
        }

    @Test
    fun `given payment success state, when OnBackClicked, then does not track CreateNewOrderTapped`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_totals_success_payment_card, "5.00$"))
                .thenReturn("Paid 5.00$ in Card")
            val parentToChildrenEventFlow = MutableStateFlow<ParentToChildrenEvent>(
                ParentToChildrenEvent.CheckoutClicked(
                    listOf(
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                        WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                    )
                )
            )
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(
                parentToChildrenEventFlow = parentToChildrenEventFlow,
            )
            parentToChildrenEventFlow.value = ParentToChildrenEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)

            // WHEN
            viewModel.onUIEvent(OnBackClicked)
            advanceUntilIdle()

            // THEN
            verify(analyticsTracker, never()).track(CreateNewOrderTapped)
        }

    @Test
    fun `given checkout started and order contains only free products, when vm created, then totals state correctly calculated`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
                .thenReturn("Getting ready")
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
                .thenReturn("Checking order")
            whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
                .thenReturn("No internet")
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val order = Order.getEmptyOrder(
                dateCreated = Date(),
                dateModified = Date()
            ).copy(
                totalTax = BigDecimal("0.00"),
                items = listOf(
                    Order.Item.EMPTY.copy(
                        productId = 1L,
                        subtotal = BigDecimal("0.00"),
                    ),
                    Order.Item.EMPTY.copy(
                        productId = 2L,
                        subtotal = BigDecimal("0.00"),
                    )
                ),
                total = BigDecimal("0.00"),
                productsTotal = BigDecimal("0.00"),
            )
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                    Result.success(order)
                )
            }
            val priceFormat: WooPosFormatPrice = mock {
                on { invoke(BigDecimal("0.00")) }.thenReturn("0.00$")
            }

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
                priceFormat = priceFormat,
            )

            // THEN
            viewModel.state.test {
                val checkout = awaitItem() as WooPosTotalsViewState.Checkout
                assertFalse(checkout.readerStatus is WooPosTotalsViewState.ReaderStatus.Unavailable)
            }
        }

    @Test
    fun `given checkout started and order contains non-free products, when vm created, then totals state correctly calculated`() =
        runTest {
            // GIVEN
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
                .thenReturn("Getting ready")
            whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
                .thenReturn("Checking order")
            whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
                .thenReturn("No internet")
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val order = Order.getEmptyOrder(
                dateCreated = Date(),
                dateModified = Date()
            ).copy(
                totalTax = BigDecimal("2.00"),
                items = listOf(
                    Order.Item.EMPTY.copy(
                        productId = 1L,
                        subtotal = BigDecimal("1.00"),
                    ),
                    Order.Item.EMPTY.copy(
                        productId = 2L,
                        subtotal = BigDecimal("1.00"),
                    )
                ),
                total = BigDecimal("5.00"),
                productsTotal = BigDecimal("3.00"),
            )
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(itemClickedData) }.thenReturn(
                    Result.success(order)
                )
            }
            val priceFormat: WooPosFormatPrice = mock {
                on { invoke(BigDecimal("2.00")) }.thenReturn("2.00$")
                on { invoke(BigDecimal("3.00")) }.thenReturn("3.00$")
                on { invoke(BigDecimal("5.00")) }.thenReturn("5.00$")
            }

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
                priceFormat = priceFormat,
            )

            // THEN
            val checkout = viewModel.state.value as WooPosTotalsViewState.Checkout
            assertFalse(checkout.readerStatus is WooPosTotalsViewState.ReaderStatus.Unavailable)
        }

    @Test
    fun `given payment in progress state with capturing payment, when OnBackClicked, then should ignore OnBackClicked`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

        // WHEN
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        paymentState.value = CardReaderPaymentState.PaymentCapturing.ExternalReaderPaymentCapturing("")
        advanceUntilIdle()

        vm.onUIEvent(OnBackClicked)

        // THEN
        verify(mockCardReaderPaymentController, never()).onBackPressed()
        verify(childrenToParentEventSender, never()).sendToParent(BackFromCheckoutToCartClicked)
        verify(childrenToParentEventSender, never()).sendToParent(ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given payment capturing state, when OnBackClicked, then should ignore OnBackClicked`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

        // WHEN
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        paymentState.value = CardReaderPaymentState.PaymentCapturing.ExternalReaderPaymentCapturing("")
        advanceUntilIdle()

        vm.onUIEvent(OnBackClicked)

        // THEN
        verify(mockCardReaderPaymentController, never()).onBackPressed()
        verify(childrenToParentEventSender, never()).sendToParent(BackFromCheckoutToCartClicked)
        verify(childrenToParentEventSender, never()).sendToParent(ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given payment processing state, when OnBackClicked, then should not ignore OnBackClicked`() = runTest {
        // GIVEN
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

        // WHEN
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        advanceUntilIdle()

        vm.onUIEvent(OnBackClicked)

        // THEN
        verify(mockCardReaderPaymentController, never()).onBackPressed()
        verify(childrenToParentEventSender).sendToParent(BackFromCheckoutToCartClicked)
    }

    @Test
    fun `given payment failed state, when OnBackClicked, then should not ignore OnBackClicked`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        givenCardReaderConnectedAndNetworkAvailable()
        val mockCardReaderPaymentController: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)
        val paymentState =
            MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
        whenever(mockCardReaderPaymentController.paymentState).thenReturn(paymentState)

        // WHEN
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        paymentState.value = CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
        paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.NoNetwork, {}
        )
        advanceUntilIdle()

        vm.onUIEvent(OnBackClicked)

        // THEN
        verify(childrenToParentEventSender).sendToParent(ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given TTP connection pending, when checkout is left, then no payment starts after the connection completes`() =
        runTest {
            // GIVEN
            val pending = givenTtpConnectionPending(readerStatus = MutableStateFlow(CardReaderStatus.NotConnected()))

            // WHEN
            pending.events.value = ParentToChildrenEvent.BackFromCheckoutToCartClicked
            advanceUntilIdle()
            pending.connection.complete(Result.success(Unit))
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector).disconnectIfConnected()
            verify(pending.factory, never()).create(any(), any(), any(), eq(CardReaderType.BUILT_IN))
        }

    @Test
    fun `given SDK still connecting when checkout is left, when the reader connects later, then it is disconnected`() =
        runTest {
            // GIVEN
            val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connecting)
            val pending = givenTtpConnectionPending(readerStatus = readerStatus)

            // WHEN
            pending.events.value = ParentToChildrenEvent.BackFromCheckoutToCartClicked
            runCurrent()
            verify(builtInReaderConnector, never()).disconnectIfConnected()
            readerStatus.value = CardReaderStatus.Connected(mock())
            runCurrent()

            // THEN
            verify(builtInReaderConnector).disconnectIfConnected()
        }

    private class TtpConnectionPending(
        val events: MutableStateFlow<ParentToChildrenEvent>,
        val connection: CompletableDeferred<Result<Unit>>,
        val factory: WooPosCardReaderPaymentControllerFactory,
    )

    private suspend fun TestScope.givenTtpConnectionPending(
        readerStatus: MutableStateFlow<CardReaderStatus>,
    ): TtpConnectionPending {
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)
        val connection = CompletableDeferred<Result<Unit>>()
        whenever(builtInReaderConnector.connect()).doSuspendableAnswer { connection.await() }
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        val events = MutableStateFlow<ParentToChildrenEvent>(
            ParentToChildrenEvent.CheckoutClicked(
                listOf(
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 2L),
                    WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 3L),
                )
            )
        )
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory,
            parentToChildrenEventFlow = events,
        )
        advanceUntilIdle()
        vm.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        runCurrent()
        return TtpConnectionPending(events, connection, factory)
    }

    @Test
    fun `given valid order, when order created, then emits ChildToParentEvent-OrderCreated`() =
        runTest {
            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation()

            // THEN
            verify(childrenToParentEventSender).sendToParent(argThat { this is OrderCreated })
        }

    @Test
    fun `given valid coupons returned, when order created, then updatedCoupons passed to parent`() =
        runTest {
            // GIVEN
            val couponLines = listOf(
                CouponLine(
                    id = 1L,
                    code = "TEST",
                    discount = "1.00",
                )
            )
            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(couponLines = couponLines)

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            val childToParentEvent = eventCaptor.firstValue
            assertThat(childToParentEvent.data.updatedCoupons.first().code).isEqualTo("TEST")
        }

    @Test
    fun `given valid and broken coupons returned, when order created, then broken coupon skipped`() =
        runTest {
            // GIVEN
            val couponLines = listOf(
                CouponLine(
                    id = 1L,
                    code = "BROKEN_COUPON",
                    discount = "invalid discount amount",
                ),
                CouponLine(
                    id = 2L,
                    code = "VALID_COUPON",
                    discount = "1.00",
                )
            )
            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(couponLines = couponLines)

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            val childToParentEvent = eventCaptor.firstValue
            assertThat(childToParentEvent.data.updatedCoupons.size).isEqualTo(1)
        }

    @Test
    fun `given whole-cart coupon with discount, when order created, then flags whole-cart coupon discount`() =
        runTest {
            // GIVEN
            val couponLines = listOf(CouponLine(id = 1L, code = "TEST", discount = "1.00"))

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = cartWithCoupon(),
                couponLines = couponLines,
                couponsByIds = listOf(
                    Coupon.EMPTY.copy(id = COUPON_ID, code = "TEST", type = Coupon.Type.Percent)
                ),
            )

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isTrue()
        }

    @Test
    fun `given product-restricted coupon with discount, when order created, then does not flag whole-cart discount`() =
        runTest {
            // GIVEN
            val couponLines = listOf(CouponLine(id = 1L, code = "TEST", discount = "1.00"))

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = cartWithCoupon(),
                couponLines = couponLines,
                couponsByIds = listOf(
                    Coupon.EMPTY.copy(
                        id = COUPON_ID,
                        code = "TEST",
                        type = Coupon.Type.Percent,
                        productIds = listOf(5L)
                    )
                ),
            )

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isFalse()
        }

    @Test
    fun `given fixed-product coupon with discount, when order created, then does not flag whole-cart discount`() =
        runTest {
            // GIVEN
            val couponLines = listOf(CouponLine(id = 1L, code = "TEST", discount = "1.00"))

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = cartWithCoupon(),
                couponLines = couponLines,
                couponsByIds = listOf(
                    Coupon.EMPTY.copy(id = COUPON_ID, code = "TEST", type = Coupon.Type.FixedProduct)
                ),
            )

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isFalse()
        }

    @Test
    fun `given whole-cart coupon with zero discount, when order created, then does not flag whole-cart discount`() =
        runTest {
            // GIVEN
            val couponLines = listOf(CouponLine(id = 1L, code = "TEST", discount = "0.00"))

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = cartWithCoupon(),
                couponLines = couponLines,
                couponsByIds = listOf(
                    Coupon.EMPTY.copy(id = COUPON_ID, code = "TEST", type = Coupon.Type.FixedCart)
                ),
            )

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isFalse()
        }

    @Test
    fun `given coupon metadata not cached locally, when order created, then does not flag whole-cart discount`() =
        runTest {
            // GIVEN
            val couponLines = listOf(CouponLine(id = 1L, code = "TEST", discount = "1.00"))

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(
                itemClickedData = cartWithCoupon(),
                couponLines = couponLines,
                couponsByIds = emptyList(),
            )

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isFalse()
        }

    @Test
    fun `given no coupons in order, when order created, then does not flag whole-cart discount`() =
        runTest {
            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(couponLines = emptyList())

            // THEN
            val eventCaptor = argumentCaptor<OrderCreated>()
            verify(childrenToParentEventSender).sendToParent(eventCaptor.capture())
            assertThat(eventCaptor.firstValue.data.wholeCartCouponDiscountApplied).isFalse()
        }

    @Test
    fun `when GoBackToCheckoutAfterFailedCouponValidation clicked, then should send BackFromCheckoutToCartClicked event`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(couponLines = emptyList())

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedCouponValidation)

            // THEN
            verify(childrenToParentEventSender).sendToParent(BackFromCheckoutToCartClicked)
        }

    @Test
    fun `when OnRemoveCouponsClicked is triggered, then should send RemoveCouponsClicked event`() = runTest {
        // GIVEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation(couponLines = emptyList())

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnRemoveCouponsClicked)

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.RemoveCouponsClicked)
    }

    @Test
    fun `given invalid coupon error during order creation, then send CouponsValidationFailed event`() = runTest {
        // GIVEN
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val wooError = WooErrorTestUtils.createInvalidCouponError()
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(any()) }.thenReturn(
                Result.failure(WooException(wooError))
            )
        }

        // WHEN
        createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
        )

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.CouponsValidationFailed)
    }

    @Test
    fun `given invalid coupon error during order creation, then show InvalidCouponError state`() = runTest {
        // GIVEN
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val wooError = WooErrorTestUtils.createInvalidCouponError()
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(any()) }.thenReturn(
                Result.failure(WooException(wooError))
            )
        }

        // WHEN
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
        )

        // THEN
        assertThat(viewModel.state.value).isInstanceOf(WooPosTotalsViewState.InvalidCouponError::class.java)
    }

    @Test
    fun `when INVALID_VARIATION_ID with data, then ProductNotFoundError with remove btn enabled`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidVariationIdError(
                variationId = 101L
            )
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_error))
                .thenReturn("Product not found")
            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_reason))
                .thenReturn("Product was removed")

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosTotalsViewState.ProductNotFoundError::class.java)
            val productNotFoundState = state as WooPosTotalsViewState.ProductNotFoundError
            assertThat(productNotFoundState.isRemoveProductSupported).isTrue()
        }

    @Test
    fun `when INVALID_VARIATION_ID with data, then sends MissingVariationEvent`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidVariationIdError(variationId = 101L)
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(any())).thenReturn("")

            // WHEN
            createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                argThat<ChildToParentEvent.MissingVariationEvent> {
                    this.variationId == 101L
                }
            )
        }

    @Test
    fun `when INVALID_VARIATION_ID without variation id, then ProductNotFoundError with remove button disabled`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidVariationIdError()
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_error))
                .thenReturn("Product not found")
            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_reason))
                .thenReturn("Product was removed")

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosTotalsViewState.ProductNotFoundError::class.java)
            val productNotFoundState = state as WooPosTotalsViewState.ProductNotFoundError
            assertThat(productNotFoundState.isRemoveProductSupported).isFalse()
        }

    @Test
    fun `when INVALID_PRODUCT_ID, then ProductNotFoundError with remove button disabled`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidProductIdError()
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_error))
                .thenReturn("Product not found")
            whenever(resourceProvider.getString(R.string.woopos_totals_product_not_found_reason))
                .thenReturn("Product was removed")

            // WHEN
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            val state = viewModel.state.value
            assertThat(state).isInstanceOf(WooPosTotalsViewState.ProductNotFoundError::class.java)
            val productNotFoundState = state as WooPosTotalsViewState.ProductNotFoundError
            assertThat(productNotFoundState.isRemoveProductSupported).isFalse()
        }

    @Test
    fun `when INVALID_VARIATION_ID, then should track checkout outdated item detected event`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidVariationIdError()
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(any())).thenReturn("")
            whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
                WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
            )

            // WHEN
            createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.CheckoutOutdatedItemDetectedScreenShown(
                    reason = "deleted",
                    syncStrategy = WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
                )
            )
        }

    @Test
    fun `when INVALID_PRODUCT_ID, then should track checkout outdated item detected event`() =
        runTest {
            // GIVEN
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }
            val wooError = WooErrorTestUtils.createInvalidProductIdError()
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(any())).thenReturn("")
            whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
                WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
            )

            // WHEN
            createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.CheckoutOutdatedItemDetectedScreenShown(
                    reason = "deleted",
                    syncStrategy = WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
                )
            )
        }

    @Test
    fun `when product missing from order after creation, then show ProductNotFoundError state`() = runTest {
        // GIVEN
        val itemClickedData = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
            WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 999L)
        )
        val parentToChildrenEventFlow = MutableStateFlow(
            ParentToChildrenEvent.CheckoutClicked(itemClickedData)
        )
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }

        whenever(resourceProvider.getString(any()))
            .thenReturn("")

        // Order only contains product 1, not product 999
        val order = Order.getEmptyOrder(
            dateCreated = Date(),
            dateModified = Date()
        ).copy(
            id = 123L,
            items = listOf(
                Order.Item.EMPTY.copy(
                    productId = 1L,
                    subtotal = BigDecimal("10.00"),
                )
            ),
            productsTotal = BigDecimal("10.00"),
            total = BigDecimal("10.00"),
        )

        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(itemClickedData) }.thenReturn(Result.success(order))
        }

        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(any()) }.thenReturn("$10.00")
        }

        // WHEN
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
        )

        // THEN
        val state = viewModel.state.value
        assertThat(state).isInstanceOf(WooPosTotalsViewState.ProductNotFoundError::class.java)
    }

    @Test
    fun `given order draft creation in progress, when back clicked, then order draft job should be canceled`() =
        runTest {
            // GIVEN
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }

            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(itemClickedData) }.doSuspendableAnswer {
                    delay(2000)
                    Result.success(createNonEmptyOrder())
                }
            }
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // WHEN
            // Wait a bit to ensure order creation started but hasn't completed yet
            advanceTimeBy(100)
            viewModel.onUIEvent(OnBackClicked)

            // THEN
            advanceUntilIdle()
            verify(childrenToParentEventSender, never()).sendToParent(argThat { this is OrderCreated })
        }

    @Test
    fun `when product missing from order after creation, then tracks outdated item detected screen shown event`() =
        runTest {
            // GIVEN
            whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
                WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
            )
            val itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 999L))
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }

            val order = Order.getEmptyOrder(Date(), Date()).copy(id = 123L)
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(Result.success(order))
            }

            // WHEN
            createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event
                    .CheckoutOutdatedItemDetectedScreenShown(
                        reason = "deleted",
                        syncStrategy = WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
                    )
            )
        }

    @Test
    fun `when edit order tapped after product not found, then tracks edit order tapped event`() = runTest {
        // GIVEN
        whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
            WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
        )
        val itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 999L))
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }

        val order = Order.getEmptyOrder(Date(), Date()).copy(id = 123L)
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(any()) }.thenReturn(Result.success(order))
        }
        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
        )

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.GoBackToOrderEditAfterProductNotFound)

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.CheckoutOutdatedItemDetectedEditOrderTapped(
                reason = "deleted",
                syncStrategy = WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
            )
        )
    }

    @Test
    fun `when remove products tapped after product not found, then tracks remove tapped event`() = runTest {
        // GIVEN
        whenever(productsDataSource.getCurrentSyncStrategy()).thenReturn(
            WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
        )
        val itemClickedData = listOf(WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 999L))
        val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        val order = Order.getEmptyOrder(Date(), Date()).copy(id = 123L)
        val totalsRepository: WooPosTotalsRepository = mock {
            on { createOrderFromCartItems(any()) }.thenReturn(Result.success(order))
        }

        val viewModel = createViewModel(
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            totalsRepository = totalsRepository,
        )

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnRemoveProductsClicked)

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.CheckoutOutdatedItemDetectedRemoveTapped(
                reason = "deleted",
                syncStrategy = WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE
            )
        )
    }

    @Test
    fun `given INVALID_VARIATION_ID, when handleRemoveProductsClicked called, then send event with variation id`() =
        runTest {
            // GIVEN
            val variationId = 301L
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(emptyList()))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }

            val wooError = WooErrorTestUtils.createInvalidVariationIdError(
                variationId = variationId
            )
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(
                    Result.failure(WooException(wooError))
                )
            }

            whenever(resourceProvider.getString(any())).thenReturn("")

            // Create VM which will set deletedVariationFromApiError
            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            clearInvocations(childrenToParentEventSender)

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnRemoveProductsClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                argThat<ChildToParentEvent.RemoveProductsClicked> {
                    this.removedProductsIds == listOf(variationId)
                }
            )
        }

    @Test
    fun `when OnRemoveProductsClicked without variation id, then exec getProductsIdsMissingFromOrder logic`() =
        runTest {
            // GIVEN
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 999L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }

            val order = createNonEmptyOrder(productIds = listOf(1L)) // Missing product 999L
            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(Result.success(order))
                on { getOrderById(any()) }.thenReturn(order)
            }

            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            clearInvocations(childrenToParentEventSender)

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnRemoveProductsClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                argThat<ChildToParentEvent.RemoveProductsClicked> {
                    this.removedProductsIds == listOf(999L)
                }
            )
        }

    @Test
    fun `given order missing variation, when Remove tapped, then missing variations removed`() =
        runTest {
            // GIVEN
            val itemClickedData = listOf(
                WooPosItemsViewModel.ItemClickedData.Product.Simple(id = 1L),
                WooPosItemsViewModel.ItemClickedData.Product.Variation(productId = 100L, id = 101L),
                WooPosItemsViewModel.ItemClickedData.Product.Variation(productId = 100L, id = 102L)
            )
            val parentToChildrenEventFlow = MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData))
            val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
                on { events }.thenReturn(parentToChildrenEventFlow)
            }

            // Order with product 1 and variation 101, but missing variation 102
            val order = Order.getEmptyOrder(Date(), Date()).copy(
                id = 123L,
                items = listOf(
                    Order.Item.EMPTY.copy(
                        productId = 1L,
                        variationId = 0L // Simple product has no variation
                    ),
                    Order.Item.EMPTY.copy(
                        productId = 100L,
                        variationId = 101L
                    )
                )
            )

            val totalsRepository: WooPosTotalsRepository = mock {
                on { createOrderFromCartItems(any()) }.thenReturn(Result.success(order))
                on { getOrderById(any()) }.thenReturn(order)
            }

            val viewModel = createViewModel(
                parentToChildrenEventReceiver = parentToChildrenEventReceiver,
                totalsRepository = totalsRepository,
            )

            clearInvocations(childrenToParentEventSender)

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnRemoveProductsClicked)

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                argThat<ChildToParentEvent.RemoveProductsClicked> {
                    this.removedProductsIds == listOf(102L)
                }
            )
        }

    @Test
    fun `given flag on and TTP NotAvailable, when ViewModel created, then NotAvailable reason tracked once`() = runTest {
        // GIVEN
        val notAvailable = TapToPayAvailabilityStatus.Result.NotAvailable.NfcNotAvailable
        whenever(isTapToPayAvailable.isFeatureFlagEnabled()).thenReturn(true)
        whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(notAvailable)
        clearInvocations(tracker)

        // WHEN
        createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        verify(tracker).trackTapToPayNotAvailableReason(notAvailable, "woo_pos_checkout")
    }

    @Test
    fun `given flag on and TTP Available, when ViewModel created, then NotAvailable reason not tracked`() = runTest {
        // GIVEN
        whenever(isTapToPayAvailable.isFeatureFlagEnabled()).thenReturn(true)
        whenever(tapToPayAvailabilityStatus.invoke()).thenReturn(TapToPayAvailabilityStatus.Result.Available)
        clearInvocations(tracker)

        // WHEN
        createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        verify(tracker, never()).trackTapToPayNotAvailableReason(any(), any())
    }

    @Test
    fun `given flag off and TTP NotAvailable, when ViewModel created, then NotAvailable reason not tracked`() = runTest {
        // GIVEN
        whenever(isTapToPayAvailable.isFeatureFlagEnabled()).thenReturn(false)
        whenever(tapToPayAvailabilityStatus.invoke())
            .thenReturn(TapToPayAvailabilityStatus.Result.NotAvailable.NfcNotAvailable)
        clearInvocations(tracker)

        // WHEN
        createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        verify(tracker, never()).trackTapToPayNotAvailableReason(any(), any())
    }

    @Test
    fun `given TTP available, when checkout shown, then state isTapToPayAvailable is true`() = runTest {
        // GIVEN
        whenever(isTapToPayAvailable.invoke()).thenReturn(true)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.isTapToPayAvailable).isTrue()
    }

    @Test
    fun `given TTP unavailable, when checkout shown, then state isTapToPayAvailable is false`() = runTest {
        // GIVEN
        whenever(isTapToPayAvailable.invoke()).thenReturn(false)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.isTapToPayAvailable).isFalse()
    }

    @Test
    fun `given country without card payment support, when checkout shown, then reader is Unavailable and TTP forced off`() = runTest {
        // GIVEN
        whenever(isCardPaymentEnabledForCountry.invoke()).thenReturn(false)
        whenever(isTapToPayAvailable.invoke()).thenReturn(true)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.isCardPaymentEnabledForCountry).isFalse()
        assertThat(state.readerStatus).isEqualTo(WooPosTotalsViewState.ReaderStatus.Unavailable)
        assertThat(state.isTapToPayAvailable).isFalse()
    }

    @Test
    fun `given country with card payment support, when checkout shown, then state flag is true`() = runTest {
        // GIVEN
        whenever(isCardPaymentEnabledForCountry.invoke()).thenReturn(true)

        // WHEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.isCardPaymentEnabledForCountry).isTrue()
    }

    @Test
    fun `when OnTapToPayClicked, then track checkout TTP analytics`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()
        clearInvocations(analyticsTracker)

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        advanceUntilIdle()

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CheckoutTapToPayPaymentTapped)
    }

    @Test
    fun `given order draft created, when TTP clicked, then built-in reader connect is started`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector).connect()
    }

    @Test
    fun `given TTP connect fails, when TTP clicked, then snackbar is shown to parent`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(
            Result.failure(IllegalStateException("boom"))
        )
        whenever(resourceProvider.getString(R.string.woopos_tap_to_pay_payment_failed_message))
            .thenReturn("TTP failed")
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(
            argThat { this is ChildToParentEvent.ToastMessageDisplayed && this.message == "TTP failed" }
        )
    }

    @Test
    fun `given offline, when TTP clicked, then connect is not attempted`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(false)
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
            .thenReturn("No internet")
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector, never()).connect()
    }

    @Test
    fun `when OnAllPaymentMethodsVisibilityChanged true, then bottom sheet flag flips to visible`() = runTest {
        // GIVEN
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(true))

        // THEN
        val state = viewModel.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.isAllPaymentMethodsBottomSheetVisible).isTrue()
    }

    @Test
    fun `given bottom sheet visible, when OnAllPaymentMethodsVisibilityChanged false, then flag flips back`() =
        runTest {
            // GIVEN
            val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(true))

            // WHEN
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged(false))

            // THEN
            val state = viewModel.state.value as WooPosTotalsViewState.Checkout
            assertThat(state.isAllPaymentMethodsBottomSheetVisible).isFalse()
        }

    @Test
    fun `given missing location permission, when TTP clicked, then permission request event is emitted`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(
            Result.failure(MissingFineLocationPermissionException())
        )
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN / THEN
        viewModel.screenEvents.test {
            viewModel.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
            assertThat(awaitItem()).isEqualTo(WooPosTotalsScreenEvent.RequestFineLocationPermission)
        }
    }

    @Test
    fun `given permission granted result, when received, then connect is re-attempted`() = runTest {
        // GIVEN
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnFineLocationPermissionResult(granted = true))
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector).connect()
    }

    @Test
    fun `given permission denied result, when received, then connect is not attempted`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_tap_to_pay_missing_location_permission_message))
            .thenReturn("Grant location to use TTP")
        val viewModel = createViewModelAndSetupForSuccessfulOrderCreation()

        // WHEN
        viewModel.onUIEvent(WooPosTotalsUIEvent.OnFineLocationPermissionResult(granted = false))
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector, never()).connect()
        verify(childrenToParentEventSender).sendToParent(
            argThat {
                this is ChildToParentEvent.ToastMessageDisplayed && this.message == "Grant location to use TTP"
            }
        )
    }

    @Test
    fun `given TTP in flight, when LoadingData emitted, then tapToPayProgress becomes SdkActive`() = runTest {
        // GIVEN
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()

        // WHEN
        paymentState.value = CardReaderPaymentState.LoadingData {}
        advanceUntilIdle()

        // THEN
        val state = vm.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.tapToPayProgress).isEqualTo(WooPosTotalsViewState.TapToPayProgress.SdkActive)
    }

    @Test
    fun `given TTP in flight, when PaymentCapturing emitted, then PaymentInProgress state shown`() = runTest {
        // GIVEN
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_title))
            .thenReturn("Processing payment")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle))
            .thenReturn("Please wait…")
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()

        // WHEN
        paymentState.value = CardReaderPaymentState.PaymentCapturing.BuiltInReaderPaymentCapturing("")
        advanceUntilIdle()

        // THEN
        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentInProgress::class.java)
    }

    @Test
    fun `given TTP starting, when in progress, then paymentButtonsState is Disabled`() = runTest {
        // GIVEN
        val (vm, _) = givenTtpInFlight()
        advanceUntilIdle()

        // THEN
        val state = vm.state.value as WooPosTotalsViewState.Checkout
        assertThat(state.tapToPayProgress).isNotNull()
        assertThat(state.paymentButtonsState).isEqualTo(WooPosTotalsViewState.PaymentButtonsState.Disabled)
    }

    @Test
    fun `given TTP failed with Canceled, when state emitted, then silently returns to checkout`() = runTest {
        // GIVEN
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        clearInvocations(childrenToParentEventSender)

        // WHEN
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.Canceled,
            onRetry = {},
        )
        advanceUntilIdle()

        // THEN
        assertThat(vm.state.value).isNotInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
        verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.PaymentFailed)
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given TTP failed with onRetry, when retry clicked, then SDK onRetry invoked`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        var retryCalled = false
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.NoNetwork,
            onRetry = { retryCalled = true },
        )
        advanceUntilIdle()

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        advanceUntilIdle()

        // THEN
        assertThat(retryCalled).isTrue()
    }

    @Test
    fun `given TTP capture outcome unknown, when retry fails again, then payment failed state shown again`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        whenever(resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_title))
            .thenReturn("Payment not confirmed")
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        val failedState = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.CaptureOutcomeUnknown,
            onRetry = {},
        )
        paymentState.value = failedState
        advanceUntilIdle()
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        clearInvocations(childrenToParentEventSender)

        // WHEN
        paymentState.value = CardReaderPaymentState.LoadingData {}
        advanceUntilIdle()
        paymentState.value = CardReaderPaymentState.PaymentCapturing.BuiltInReaderPaymentCapturing("")
        advanceUntilIdle()
        paymentState.value = failedState.copy()
        advanceUntilIdle()

        // THEN
        val state = vm.state.value as WooPosTotalsViewState.PaymentFailed
        assertThat(state.title).isEqualTo("Payment not confirmed")
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.PaymentFailed)
    }

    @Test
    fun `given TTP failed without onRetry, when retry clicked, then returns to checkout`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_another_payment_method))
            .thenReturn("Try another payment method")
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.Cancelable(
            errorType = PaymentFlowError.NoNetwork,
            amountWithCurrencyLabel = "",
            onCancel = {},
            onRetry = null,
        )
        advanceUntilIdle()
        clearInvocations(childrenToParentEventSender)

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        advanceUntilIdle()

        // THEN
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given TTP in flight, when card declined, then built-in reader stays connected for retry`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()

        // WHEN
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.Declined.InsufficientFunds,
            onRetry = {},
        )
        advanceUntilIdle()

        // THEN
        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
        verify(builtInReaderConnector, never()).disconnectIfConnected()
    }

    @Test
    fun `given TTP card declined, when go back to checkout clicked, then built-in reader is disconnected`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.Declined.InsufficientFunds,
            onRetry = {},
        )
        advanceUntilIdle()

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector).disconnectIfConnected()
        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
    }

    @Test
    fun `given TTP card declined, when back pressed, then built-in reader is disconnected without new collection`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val builtInReader: CardReader = mock {
                on { type } doReturn ReaderType.BuildInReader.TapToPayDevice.name
            }
            whenever(cardReaderFacade.readerStatus).thenReturn(
                MutableStateFlow(CardReaderStatus.Connected(builtInReader))
            )
            val mockController: CardReaderPaymentController = mock()
            val (vm, paymentState) = givenTtpInFlight(mockController)
            advanceUntilIdle()
            paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.Declined.InsufficientFunds,
                onRetry = {},
            )
            advanceUntilIdle()
            clearInvocations(childrenToParentEventSender)

            // WHEN
            vm.onUIEvent(OnBackClicked)
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector).disconnectIfConnected()
            verify(mockController, times(1)).start()
            verify(childrenToParentEventSender, times(1))
                .sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
        }

    @Test
    fun `given built-in reader still connected, when order created, then payment collection is not started`() =
        runTest {
            // GIVEN
            whenever(networkStatus.isConnected()).thenReturn(true)
            val builtInReader: CardReader = mock {
                on { type } doReturn ReaderType.BuildInReader.TapToPayDevice.name
            }
            whenever(cardReaderFacade.readerStatus).thenReturn(
                MutableStateFlow(CardReaderStatus.Connected(builtInReader))
            )
            val mockCardReaderPaymentController: CardReaderPaymentController = mock()
            val factory: WooPosCardReaderPaymentControllerFactory = mock()
            whenever(factory.create(any(), any(), any(), any())).thenReturn(mockCardReaderPaymentController)

            // WHEN
            createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
            advanceUntilIdle()

            // THEN
            verify(mockCardReaderPaymentController, never()).start()
        }

    @Test
    fun `given TTP canceled and disconnect pending, when TTP clicked again, then no second connection starts`() =
        runTest {
            // GIVEN
            val disconnectGate = CompletableDeferred<Unit>()
            whenever(builtInReaderConnector.disconnectIfConnected()).doSuspendableAnswer { disconnectGate.await() }
            val (vm, paymentState) = givenTtpInFlight()
            advanceUntilIdle()
            paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.Canceled,
                onRetry = {},
            )
            advanceUntilIdle()

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
            advanceUntilIdle()
            disconnectGate.complete(Unit)
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector, times(1)).connect()
        }

    @Test
    fun `given TTP card declined, when go back clicked, then parent is told once after disconnect finishes`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val disconnectGate = CompletableDeferred<Unit>()
            whenever(builtInReaderConnector.disconnectIfConnected()).doSuspendableAnswer { disconnectGate.await() }
            val (vm, paymentState) = givenTtpInFlight()
            advanceUntilIdle()
            paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
                errorType = PaymentFlowError.Declined.InsufficientFunds,
                onRetry = {},
            )
            advanceUntilIdle()
            clearInvocations(childrenToParentEventSender)

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
            disconnectGate.complete(Unit)
            advanceUntilIdle()
            verify(childrenToParentEventSender, times(1))
                .sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
            verify(childrenToParentEventSender, never())
                .sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
        }

    @Test
    fun `given TTP retry in flight, when go back clicked, then built-in reader is disconnected`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        val (vm, paymentState) = givenTtpInFlight()
        advanceUntilIdle()
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.Declined.InsufficientFunds,
            onRetry = { paymentState.value = CardReaderPaymentState.LoadingData {} },
        )
        advanceUntilIdle()
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        advanceUntilIdle()

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
        advanceUntilIdle()

        // THEN
        verify(builtInReaderConnector).disconnectIfConnected()
        verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
    }

    @Test
    fun `given TTP retry processing card, when go back clicked, then payment is not stopped`() = runTest {
        // GIVEN
        mockPaymentFailedTexts()
        val mockController: CardReaderPaymentController = mock()
        val (vm, paymentState) = givenTtpInFlight(mockController)
        advanceUntilIdle()
        paymentState.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.Declined.InsufficientFunds,
            onRetry = {
                paymentState.value = CardReaderPaymentState.ProcessingPayment.BuiltInReaderProcessingPayment("")
            },
        )
        advanceUntilIdle()
        vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
        advanceUntilIdle()

        // WHEN
        vm.onUIEvent(WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment)
        advanceUntilIdle()

        // THEN
        verify(mockController, never()).stop()
        verify(builtInReaderConnector, never()).disconnectIfConnected()
        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
    }

    @Test
    fun `given a Tap to Pay payment, when it succeeds, then the coordinator gets the order id and card details`() =
        runTest {
            // GIVEN
            val (_, paymentState) = givenTtpInFlight()
            advanceUntilIdle()
            val cardDetails = CardDetails(brand = "visa", last4 = "4242")

            // WHEN
            paymentState.value = CardReaderPaymentState.PaymentSuccessful.BuiltInReaderPaymentSuccessful(
                amountWithCurrencyLabel = "",
                onPrintReceiptClicked = {},
                onSendReceiptClicked = {},
                onSaveUserClicked = {},
                cardDetails = cardDetails,
            )
            advanceUntilIdle()

            // THEN
            verify(printReceiptCoordinator, atLeastOnce()).onOrderPaidByCard(CREATED_ORDER_ID, cardDetails)
        }

    private suspend fun givenTtpInFlight(
        mockController: CardReaderPaymentController = mock(),
    ): Pair<
        WooPosTotalsViewModel,
        MutableStateFlow<CardReaderPaymentOrRefundState>
        > {
        whenever(networkStatus.isConnected()).thenReturn(true)
        whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
        val paymentState = MutableStateFlow<CardReaderPaymentOrRefundState>(
            CardReaderPaymentState.LoadingData {}
        )
        whenever(mockController.paymentState).thenReturn(paymentState)
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(mockController)

        val vm = createViewModelAndSetupForSuccessfulOrderCreation(controllerFactory = factory)
        vm.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
        return vm to paymentState
    }

    @Test
    fun `given remote payment failed, when RetryFailedTransactionClicked, then remote flow is invoked again`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            givenCardReaderConnectedAndNetworkAvailable()
            whenever(cardReaderFacade.readerStatus).thenReturn(
                MutableStateFlow(CardReaderStatus.NotConnected())
            )
            val remoteState = MutableStateFlow<WooPosRemoteReaderSession.State>(
                WooPosRemoteReaderSession.State.Connected(
                    reader = simulatedRemoteReader(),
                    readerSerial = "SIM-1",
                )
            )
            whenever(remoteReaderSession.state).thenReturn(remoteState)
            whenever(remoteReaderPaymentFlow.collect(any(), any()))
                .thenReturn(WooPosRemoteReaderPaymentFlow.Result.Failed("error"))

            val vm = createViewModelAndSetupForSuccessfulOrderCreation()
            advanceUntilIdle()
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)

            // WHEN
            vm.onUIEvent(WooPosTotalsUIEvent.RetryFailedTransactionClicked)
            advanceUntilIdle()

            // THEN
            verify(remoteReaderPaymentFlow, org.mockito.kotlin.times(2)).collect(any(), any())
        }

    @Test
    fun `given canceled confirmed remote collection, when reconnect fails before confirmation, then timing is omitted`() =
        runTest {
            val event = collectAfterRemoteReconnect(confirmRetry = false)

            assertThat(event.properties).containsEntry("pos_time_since_checkout_started_ms", 2500L)
                .containsEntry("pos_time_since_order_sync_completed_ms", 2500L)
                .doesNotContainKey("pos_time_since_payment_confirmed_ms")
        }

    @Test
    fun `given canceled confirmed remote collection, when reconnect confirms, then only the new confirmation is timed`() =
        runTest {
            val event = collectAfterRemoteReconnect(confirmRetry = true)

            assertThat(event.properties).containsEntry("pos_time_since_checkout_started_ms", 4000L)
                .containsEntry("pos_time_since_order_sync_completed_ms", 4000L)
                .containsEntry("pos_time_since_payment_confirmed_ms", 1000L)
        }

    @Test
    fun `given remote capture starting, when remote reader disconnects before processing screen shows, then capture result is reported`() =
        runTest {
            // GIVEN
            givenCardReaderConnectedAndNetworkAvailable()
            whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            val remoteState = MutableStateFlow<WooPosRemoteReaderSession.State>(
                WooPosRemoteReaderSession.State.Connected(simulatedRemoteReader(), "SIM-1")
            )
            whenever(remoteReaderSession.state).thenReturn(remoteState)
            whenever(remoteReaderPaymentFlow.collect(any(), any())).doSuspendableAnswer { invocation ->
                invocation.getArgument<suspend () -> Unit>(1).invoke()
                WooPosRemoteReaderPaymentFlow.Result.Completed
            }
            createViewModelAndSetupForSuccessfulOrderCreation()
            runCurrent()

            // WHEN
            remoteState.value = WooPosRemoteReaderSession.State.Idle
            advanceUntilIdle()

            // THEN
            verify(remoteReaderPaymentFlow).collect(any(), any())
            verify(childrenToParentEventSender).sendToParent(
                ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)
            )
        }

    @Test
    fun `given reader waits for card, when lock stop is confirmed, then collection restarts only after unlock`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)

            // WHEN
            lockPos()
            collection.state.value = externalReaderCanceled()
            advanceUntilIdle()

            // THEN
            verify(cardReaderFacade).cancelPaymentWaitingForInput()
            verify(collection.controller, never()).stop()
            assertThat(collection.restarts).isZero()
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isEqualTo(1)
            verify(collection.controller).start()
        }

    @Test
    fun `given lock stop requested, when POS unlocks before reader confirms, then restart waits for Canceled result`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isZero()

            // WHEN
            collection.state.value = externalReaderCanceled()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isEqualTo(1)
        }

    @Test
    fun `given lock stop requested, when POS unlocks and locks again, then nothing restarts while locked`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()

            // WHEN
            unlockPos()
            lockPos()
            collection.state.value = externalReaderCanceled()
            advanceUntilIdle()

            // THEN
            verify(cardReaderFacade).cancelPaymentWaitingForInput()
            assertThat(collection.restarts).isZero()

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isEqualTo(1)
        }

    @Test
    fun `given reader refuses lock stop, when payment succeeds, then sale completes and nothing restarts`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()

            // WHEN
            collection.state.value = CardReaderPaymentState.PaymentSuccessful.ExternalReaderPaymentSuccessful(
                amountWithCurrencyLabel = "",
                onPrintReceiptClicked = {},
                onSendReceiptClicked = {},
                onSaveUserClicked = {},
            )
            unlockPos()
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)
            )
            assertThat(collection.restarts).isZero()
        }

    @Test
    fun `given reader refuses lock stop, when payment is declined, then failure is shown and nothing restarts`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()

            // WHEN
            collection.state.value = externalReaderFailed(PaymentFlowError.Generic)
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            assertThat(collection.restarts).isZero()
        }

    @Test
    fun `given no lock stop was requested, when customer cancels on reader, then ordinary failure is shown`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(false)
            lockPos()

            // WHEN
            collection.state.value = externalReaderCanceled()
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.PaymentFailed)
            assertThat(collection.restarts).isZero()
        }

    @Test
    fun `given POS locked before reader waits, when reader starts waiting, then stop is requested then`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(false, true)
            lockPos()

            // WHEN
            readerWaitingForInput.emit(Unit)
            collection.state.value = externalReaderCanceled()
            unlockPos()
            advanceUntilIdle()

            // THEN
            verify(cardReaderFacade, times(2)).cancelPaymentWaitingForInput()
            assertThat(collection.restarts).isEqualTo(1)
        }

    @Test
    fun `given Canceled result arrives before stop request returns, when POS unlocks, then collection restarts`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenAnswer {
                collection.state.value = externalReaderCanceled()
                true
            }

            // WHEN
            lockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
            assertThat(collection.restarts).isZero()

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isEqualTo(1)
        }

    @Test
    fun `given Canceled awaits lock decision, when controller is replaced before decision, then new checkout stays active`() =
        runTest {
            // GIVEN
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val collection = givenExternalReaderCollecting()
            val oldController = collection.controller
            val oldState = collection.state
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenAnswer {
                oldState.value = externalReaderCanceled()
                runCurrent()
                collection.events.value = ParentToChildrenEvent.CouponsRemoved(collection.items)
                runCurrent()
                assertThat(collection.controller).isNotSameAs(oldController)
                assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
                true
            }

            // WHEN
            lockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
            verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.PaymentFailed)
        }

    @Test
    fun `given collection stopped for lock, when store changes before unlock, then nothing restarts`() = runTest {
        // GIVEN
        val collection = givenExternalReaderCollecting()
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 1 })
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
        lockPos()
        collection.state.value = externalReaderCanceled()
        advanceUntilIdle()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        unlockPos()
        advanceUntilIdle()

        // THEN
        assertThat(collection.restarts).isZero()
    }

    @Test
    fun `given collection stopped for lock, when checkout switches to cash, then unlock does not restart cards`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()
            collection.state.value = externalReaderCanceled()
            advanceUntilIdle()

            // WHEN
            collection.vm.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isZero()
        }

    @Test
    fun `given lock cancellation pending, when checkout stops before confirmation, then unlock does not restart`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()

            // WHEN
            collection.vm.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)
            collection.state.value = externalReaderCanceled()
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isZero()
        }

    @Test
    fun `given collection restarted after lock, when old controller emits Canceled, then current checkout stays active`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            val oldState = collection.state
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()
            oldState.value = externalReaderCanceled()
            unlockPos()
            advanceUntilIdle()
            assertThat(collection.restarts).isEqualTo(1)

            // WHEN
            oldState.value = CardReaderPaymentState.LoadingData {}
            oldState.value = externalReaderCanceled()
            advanceUntilIdle()

            // THEN
            assertThat(collection.vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
            verify(childrenToParentEventSender, never()).sendToParent(ChildToParentEvent.PaymentFailed)
            assertThat(collection.restarts).isEqualTo(1)
        }

    @Test
    fun `given collection stopped for lock, when order changes, then unlock does not restart the old sale`() = runTest {
        // GIVEN
        val collection = givenExternalReaderCollecting(nextOrderIds = listOf(CREATED_ORDER_ID + 1))
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
        lockPos()
        collection.state.value = externalReaderCanceled()
        advanceUntilIdle()

        // WHEN
        collection.events.value = ParentToChildrenEvent.CouponsRemoved(collection.items)
        advanceUntilIdle()
        val attemptsAfterOrderChange = collection.controllers.size
        unlockPos()
        advanceUntilIdle()

        // THEN
        assertThat(collection.controllers.size).isEqualTo(attemptsAfterOrderChange)
    }

    @Test
    fun `given unlock restart awaits order lookup, when store changes, then no collection starts`() = runTest {
        // GIVEN
        var lookup: Deferred<Unit> = CompletableDeferred(Unit)
        val collection = givenExternalReaderCollecting(beforeOrderLookup = { lookup.await() })
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 1 })
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
        lockPos()
        collection.state.value = externalReaderCanceled()
        advanceUntilIdle()
        val pendingLookup = CompletableDeferred<Unit>()
        lookup = pendingLookup
        unlockPos()
        advanceUntilIdle()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        pendingLookup.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(collection.restarts).isZero()
    }

    @Test
    fun `given unlock restart awaits order lookup, when checkout stops, then no collection starts`() = runTest {
        // GIVEN
        var lookup: Deferred<Unit> = CompletableDeferred(Unit)
        val collection = givenExternalReaderCollecting(beforeOrderLookup = { lookup.await() })
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
        lockPos()
        collection.state.value = externalReaderCanceled()
        advanceUntilIdle()
        val pendingLookup = CompletableDeferred<Unit>()
        lookup = pendingLookup
        unlockPos()
        advanceUntilIdle()

        // WHEN
        collection.vm.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)
        pendingLookup.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(collection.restarts).isZero()
    }

    @Test
    fun `given unlock restart builds checkout, when checkout switches to cash, then no collection starts`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            val availability = givenCollectionStoppedForLockAndUnlockedWhileCheckoutBuilds(collection)

            // WHEN
            collection.vm.onUIEvent(WooPosTotalsUIEvent.OnCashPaymentClicked)
            advanceUntilIdle()
            availability.complete(false)
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isZero()
            val checkout = collection.vm.state.value as WooPosTotalsViewState.Checkout
            assertThat(checkout.readerStatus).isEqualTo(WooPosTotalsViewState.ReaderStatus.Unavailable)
        }

    @Test
    fun `given unlock restart builds checkout, when POS locks again, then collection restarts only after unlock`() =
        runTest {
            // GIVEN
            val collection = givenExternalReaderCollecting()
            val availability = givenCollectionStoppedForLockAndUnlockedWhileCheckoutBuilds(collection)

            // WHEN
            lockPos()
            advanceUntilIdle()
            availability.complete(false)
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isZero()

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(collection.restarts).isEqualTo(1)
            verify(collection.controller).start()
        }

    @Test
    fun `given unlock restart builds checkout, when store changes, then no collection starts`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 1 })
        val collection = givenExternalReaderCollecting()
        val availability = givenCollectionStoppedForLockAndUnlockedWhileCheckoutBuilds(collection)

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        availability.complete(false)
        advanceUntilIdle()

        // THEN
        assertThat(collection.restarts).isZero()
    }

    @Test
    fun `given capture retry is loading, when POS locks and unlocks, then the retry is left alone`() = runTest {
        // GIVEN
        val collection = givenExternalReaderCollecting()
        collection.state.value = CardReaderPaymentState.LoadingData {}
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(false)

        // WHEN
        lockPos()
        unlockPos()
        advanceUntilIdle()

        // THEN
        verify(collection.controller, never()).stop()
        assertThat(collection.restarts).isZero()
    }

    @Test
    fun `given Tap to Pay waits for card, when lock stop is confirmed, then reader reconnects only after unlock`() =
        runTest {
            // GIVEN
            whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
            val collection = givenExternalReaderCollecting()
            collection.vm.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
            advanceUntilIdle()
            val tapToPay = collection.controller
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)

            // WHEN
            lockPos()
            collection.state.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.Cancelable(
                errorType = PaymentFlowError.Canceled,
                amountWithCurrencyLabel = "",
                onCancel = {},
            )
            advanceUntilIdle()

            // THEN
            verify(tapToPay).stop()
            verify(builtInReaderConnector).disconnectIfConnected()
            verify(builtInReaderConnector).connect()

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector, times(2)).connect()
            assertThat(collection.controller).isNotSameAs(tapToPay)
            verify(collection.controller).start()
        }

    @Test
    fun `given Tap to Pay reconnects after unlock, when POS locks before it connects, then it starts after next unlock`() =
        runTest {
            // GIVEN
            whenever(builtInReaderConnector.connect()).thenReturn(Result.success(Unit))
            val collection = givenExternalReaderCollecting()
            collection.vm.onUIEvent(WooPosTotalsUIEvent.OnTapToPayClicked)
            advanceUntilIdle()
            whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
            lockPos()
            collection.state.value = CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment.Cancelable(
                errorType = PaymentFlowError.Canceled,
                amountWithCurrencyLabel = "",
                onCancel = {},
            )
            advanceUntilIdle()
            val controllersBeforeRestart = collection.controllers.size
            val reconnection = CompletableDeferred<Result<Unit>>()
            whenever(builtInReaderConnector.connect()).doSuspendableAnswer { reconnection.await() }
            unlockPos()
            advanceUntilIdle()

            // WHEN
            lockPos()
            advanceUntilIdle()
            reconnection.complete(Result.success(Unit))
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector, times(2)).connect()
            assertThat(collection.controllers.size).isEqualTo(controllersBeforeRestart)

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            verify(builtInReaderConnector, times(3)).connect()
            assertThat(collection.controllers.size).isEqualTo(controllersBeforeRestart + 1)
            verify(collection.controller).start()
        }

    @Test
    fun `given remote Canceled arrives before stop request is sent, when sent and unlocked, then collection restarts`() =
        runTest {
            // GIVEN
            val sent = CompletableDeferred<Boolean>()
            val firstResult = CompletableDeferred<WooPosRemoteReaderPaymentFlow.Result>()
            whenever(remoteReaderPaymentFlow.cancelWaitingForInput()).doSuspendableAnswer { sent.await() }
            val vm = givenRemoteReaderCollecting(firstResult)

            // WHEN
            lockPos()
            firstResult.complete(remoteCanceled())
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)
            verify(remoteReaderPaymentFlow).collect(any(), any())

            // WHEN
            sent.complete(true)
            advanceUntilIdle()

            // THEN
            verify(remoteReaderPaymentFlow).cancelWaitingForInput()
            verify(remoteReaderPaymentFlow, times(2)).collect(any(), any())
        }

    @Test
    fun `given remote Canceled arrives while sending stop, when sending fails, then ordinary failure is shown`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val sent = CompletableDeferred<Boolean>()
            val firstResult = CompletableDeferred<WooPosRemoteReaderPaymentFlow.Result>()
            whenever(remoteReaderPaymentFlow.cancelWaitingForInput()).doSuspendableAnswer { sent.await() }
            val vm = givenRemoteReaderCollecting(firstResult)
            lockPos()
            firstResult.complete(remoteCanceled())
            unlockPos()
            advanceUntilIdle()

            // WHEN
            sent.complete(false)
            advanceUntilIdle()

            // THEN
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            verify(remoteReaderPaymentFlow).collect(any(), any())
            verify(childrenToParentEventSender).sendToParent(ChildToParentEvent.PaymentFailed)
        }

    @Test
    fun `given remote stop request still sending, when payment succeeds, then sale completes without waiting`() =
        runTest {
            // GIVEN
            val sent = CompletableDeferred<Boolean>()
            val firstResult = CompletableDeferred<WooPosRemoteReaderPaymentFlow.Result>()
            whenever(remoteReaderPaymentFlow.cancelWaitingForInput()).doSuspendableAnswer { sent.await() }
            givenRemoteReaderCollecting(firstResult)

            // WHEN
            lockPos()
            firstResult.complete(WooPosRemoteReaderPaymentFlow.Result.Completed)
            advanceUntilIdle()

            // THEN
            verify(childrenToParentEventSender).sendToParent(
                ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD)
            )

            // WHEN
            sent.complete(true)
            unlockPos()
            advanceUntilIdle()

            // THEN
            verify(remoteReaderPaymentFlow).collect(any(), any())
        }

    @Test
    fun `given remote collection stopped for lock, when POS unlocks, then the same sale is collected again`() =
        runTest {
            // GIVEN
            val firstResult = CompletableDeferred<WooPosRemoteReaderPaymentFlow.Result>()
            whenever(remoteReaderPaymentFlow.cancelWaitingForInput()).thenReturn(true)
            givenRemoteReaderCollecting(firstResult)

            // WHEN
            lockPos()
            lockPos(WooPosPINEntryStatus.Incorrect)
            firstResult.complete(remoteCanceled())
            advanceUntilIdle()

            // THEN
            verify(remoteReaderPaymentFlow).cancelWaitingForInput()
            verify(remoteReaderPaymentFlow).collect(any(), any())

            // WHEN
            unlockPos()
            advanceUntilIdle()

            // THEN
            val orders = argumentCaptor<Order>()
            verify(remoteReaderPaymentFlow, times(2)).collect(orders.capture(), any())
            assertThat(orders.allValues.map { it.id }).containsExactly(CREATED_ORDER_ID, CREATED_ORDER_ID)
        }

    @Test
    fun `given an older phone, when its reader cancels after a lock, then failure is shown and nothing restarts`() =
        runTest {
            // GIVEN
            mockPaymentFailedTexts()
            val firstResult = CompletableDeferred<WooPosRemoteReaderPaymentFlow.Result>()
            whenever(remoteReaderPaymentFlow.cancelWaitingForInput()).thenReturn(false)
            val vm = givenRemoteReaderCollecting(firstResult)

            // WHEN
            lockPos()
            firstResult.complete(remoteCanceled())
            unlockPos()
            advanceUntilIdle()

            // THEN
            assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.PaymentFailed::class.java)
            verify(remoteReaderPaymentFlow).collect(any(), any())
        }

    // Each collection gets its own controller, as in the app. `controller` and `state` are the latest one.
    private class ReaderCollection {
        val items = listOf(1L, 2L, 3L).map { WooPosItemsViewModel.ItemClickedData.Product.Simple(id = it) }
        val events = MutableStateFlow<ParentToChildrenEvent>(ParentToChildrenEvent.CheckoutClicked(items))
        lateinit var vm: WooPosTotalsViewModel
        val controllers = mutableListOf<CardReaderPaymentController>()
        val states = mutableListOf<MutableStateFlow<CardReaderPaymentOrRefundState>>()
        var checkoutCollections = 0
        val controller get() = controllers.last()
        val state get() = states.last()
        val restarts get() = controllers.size - checkoutCollections
    }

    private suspend fun TestScope.givenExternalReaderCollecting(
        nextOrderIds: List<Long> = emptyList(),
        beforeOrderLookup: suspend () -> Unit = {},
    ): ReaderCollection {
        givenCardReaderConnectedAndNetworkAvailable()
        val collection = ReaderCollection()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenAnswer {
            val state = MutableStateFlow<CardReaderPaymentOrRefundState>(
                CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
            )
            collection.states += state
            val controller = mock<CardReaderPaymentController>()
            whenever(controller.paymentState).thenReturn(state)
            collection.controllers += controller
            controller
        }
        collection.vm = createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory,
            itemClickedData = collection.items,
            parentToChildrenEventFlow = collection.events,
            nextOrderIds = nextOrderIds,
            beforeOrderLookup = beforeOrderLookup,
        )
        advanceUntilIdle()
        collection.checkoutCollections = collection.controllers.size
        return collection
    }

    private suspend fun TestScope.givenRemoteReaderCollecting(
        firstResult: Deferred<WooPosRemoteReaderPaymentFlow.Result>,
    ): WooPosTotalsViewModel {
        givenCardReaderConnectedAndNetworkAvailable()
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        whenever(remoteReaderSession.state).thenReturn(
            MutableStateFlow(WooPosRemoteReaderSession.State.Connected(simulatedRemoteReader(), "SIM-1"))
        )
        var collections = 0
        whenever(remoteReaderPaymentFlow.collect(any(), any())).doSuspendableAnswer {
            if (++collections == 1) firstResult.await() else awaitCancellation()
        }
        val vm = createViewModelAndSetupForSuccessfulOrderCreation()
        runCurrent()
        return vm
    }

    // The restart waits on Tap to Pay availability while it builds the checkout. Complete the result to finish.
    private suspend fun TestScope.givenCollectionStoppedForLockAndUnlockedWhileCheckoutBuilds(
        collection: ReaderCollection,
    ): CompletableDeferred<Boolean> {
        whenever(cardReaderFacade.cancelPaymentWaitingForInput()).thenReturn(true)
        lockPos()
        collection.state.value = externalReaderCanceled()
        advanceUntilIdle()
        val availability = CompletableDeferred<Boolean>()
        whenever(isTapToPayAvailable.invoke()).doSuspendableAnswer { availability.await() }
        unlockPos()
        advanceUntilIdle()
        assertThat(collection.restarts).isZero()
        return availability
    }

    private fun lockPos(status: WooPosPINEntryStatus = WooPosPINEntryStatus.Idle) {
        accessState.value = WooPosAccessSessionState.Locked(status)
    }

    private fun unlockPos() {
        accessState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
    }

    private fun externalReaderCanceled() = externalReaderFailed(PaymentFlowError.Canceled)

    private fun externalReaderFailed(errorType: PaymentFlowError) =
        CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.Cancelable(
            errorType = errorType,
            amountWithCurrencyLabel = "",
            onCancel = {},
            onRetry = {},
        )

    private fun remoteCanceled() = WooPosRemoteReaderPaymentFlow.Result.Failed(
        message = "cancelled",
        errorType = CardPaymentStatus.CardPaymentStatusErrorType.Canceled,
    )

    private suspend fun TestScope.collectAfterRemoteReconnect(confirmRetry: Boolean): WooPosAnalyticsEvent {
        givenCardReaderConnectedAndNetworkAvailable()
        whenever(cardReaderFacade.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        val connected = WooPosRemoteReaderSession.State.Connected(simulatedRemoteReader(), "SIM-1")
        val remoteState = MutableStateFlow<WooPosRemoteReaderSession.State>(connected)
        whenever(remoteReaderSession.state).thenReturn(remoteState)
        val events = WooPosPaymentsFlowTrackerEventProvider(timingData, mock())
        var collections = 0
        var outcome: WooPosAnalyticsEvent? = null
        whenever(remoteReaderPaymentFlow.collect(any(), any())).doSuspendableAnswer { invocation ->
            collections++
            val onCaptureStarting = invocation.getArgument<suspend () -> Unit>(1)
            if (collections == 1) {
                whenever(timingClock.milliseconds()).thenReturn(1000L)
                events.onPaymentCapturing()
                awaitCancellation()
            } else if (confirmRetry) {
                whenever(timingClock.milliseconds()).thenReturn(3000L)
                events.onPaymentCapturing()
                onCaptureStarting()
                whenever(timingClock.milliseconds()).thenReturn(3500L)
                events.onPaymentCapturing()
                whenever(timingClock.milliseconds()).thenReturn(4000L)
                outcome = events.CARD_PRESENT_COLLECT_PAYMENT_SUCCESS as WooPosAnalyticsEvent
                WooPosRemoteReaderPaymentFlow.Result.Completed
            } else {
                whenever(timingClock.milliseconds()).thenReturn(2500L)
                outcome = events.CARD_PRESENT_COLLECT_PAYMENT_FAILED as WooPosAnalyticsEvent
                WooPosRemoteReaderPaymentFlow.Result.Failed("declined")
            }
        }
        val vm = createViewModelAndSetupForSuccessfulOrderCreation()
        runCurrent()
        assertThat(vm.state.value).isInstanceOf(WooPosTotalsViewState.Checkout::class.java)

        remoteState.value = WooPosRemoteReaderSession.State.Idle
        runCurrent()
        remoteState.value = connected
        advanceUntilIdle()

        assertThat(collections).isEqualTo(2)
        return checkNotNull(outcome)
    }

    private fun simulatedRemoteReader() =
        com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader.Phone(
            serviceName = "woopos-remote-test",
            deviceId = "test-device-id",
            name = "phone",
            host = java.net.InetAddress.getByName("127.0.0.1"),
            port = 1234,
            fingerprintBase64 = "fp",
            siteHash = "site-hash",
            siteUrlHash = null,
            isSimulated = true,
        )

    private fun mockPaymentFailedTexts() {
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_title))
            .thenReturn("Processing payment")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle))
            .thenReturn("Please wait…")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
            .thenReturn("Payment failed")
        whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")
        whenever(resourceProvider.getString(R.string.woo_pos_payment_failed_try_again))
            .thenReturn("Try payment again")
    }

    private fun givenCardReaderConnectedAndNetworkAvailable() {
        whenever(networkStatus.isConnected()).thenReturn(true)
        val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.Connected(mock()))
        whenever(cardReaderFacade.readerStatus).thenReturn(readerStatus)
    }

    private fun createNonEmptyOrder(productIds: List<Long> = listOf(1L, 2L, 3L)) = Order.getEmptyOrder(
        dateCreated = Date(),
        dateModified = Date()
    ).copy(
        totalTax = BigDecimal("2.00"),
        discountTotal = BigDecimal("1.00"),
        items = productIds.map { productId ->
            Order.Item.EMPTY.copy(
                productId = productId,
                subtotal = BigDecimal("1.00"),
            )
        },
        productsTotal = BigDecimal("3.00"),
        total = BigDecimal("5.00"),
    )

    @Suppress("LongMethod")
    private suspend fun createViewModelAndSetupForSuccessfulOrderCreation(
        controllerFactory: WooPosCardReaderPaymentControllerFactory = paymentControllerFactory,
        itemClickedData: List<WooPosItemsViewModel.ItemClickedData> = listOf(
            WooPosItemsViewModel.ItemClickedData.Product.Simple(
                id = 1L
            ),
            WooPosItemsViewModel.ItemClickedData.Product.Simple(
                id = 2L
            ),
            WooPosItemsViewModel.ItemClickedData.Product.Simple(
                id = 3L
            ),
        ),
        parentToChildrenEventFlow: MutableStateFlow<ParentToChildrenEvent> =
            MutableStateFlow(ParentToChildrenEvent.CheckoutClicked(itemClickedData)),
        discountTotal: BigDecimal = BigDecimal.ZERO,
        couponLines: List<CouponLine> = emptyList(),
        couponsByIds: List<Coupon> = emptyList(),
        orderItems: List<Order.Item> = listOf(
            Order.Item.EMPTY.copy(
                productId = 1L,
                subtotal = BigDecimal("1.00"),
            ),
            Order.Item.EMPTY.copy(
                productId = 2L,
                subtotal = BigDecimal("1.00"),
            ),
            Order.Item.EMPTY.copy(
                productId = 3L,
                subtotal = BigDecimal("1.00"),
            )
        ),
        datePaidOnServer: Date? = null,
        orderFetchFinished: Deferred<Unit> = CompletableDeferred(Unit),
        isFetchFailing: Boolean = false,
        nextOrderIds: List<Long> = emptyList(),
        beforeOrderLookup: suspend () -> Unit = {},
    ): WooPosTotalsViewModel {
        whenever(resourceProvider.getString(R.string.woopos_success_totals_error_reader_not_connected_title))
            .thenReturn("Reader not connected")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_error_reader_not_connected_subtitle))
            .thenReturn("To process this payment, please connect your reader.")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_error_reader_not_connected_cta_button_label))
            .thenReturn("Connect to reader")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_getting_ready))
            .thenReturn("Getting ready")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_checking_order))
            .thenReturn("Checking order")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_title))
            .thenReturn("Processing payment")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle))
            .thenReturn("Please wait…")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_ready_for_payment_title))
            .thenReturn("Ready for payment")
        whenever(resourceProvider.getString(R.string.woopos_totals_reader_ready_for_payment_subtitle))
            .thenReturn("Tap, swipe or insert card")
        whenever(resourceProvider.getString(R.string.woopos_no_internet_message))
            .thenReturn("No internet")
        whenever(resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title))
            .thenReturn("Payment failed")
        whenever(uiStringParser.asString(any())).thenReturn("Unfortunately, this payment has been declined.")

        val orderId = CREATED_ORDER_ID
        val order = Order.getEmptyOrder(
            dateCreated = Date(),
            dateModified = Date()
        ).copy(
            id = orderId,
            totalTax = BigDecimal("2.00"),
            items = orderItems,
            productsTotal = BigDecimal("3.00"),
            discountTotal = discountTotal,
            total = BigDecimal("5.00"),
            couponLines = couponLines,
        )
        val nextOrders = nextOrderIds.map { order.copy(id = it) }
        val totalsRepository: WooPosTotalsRepository = mock {
            on {
                createOrderFromCartItems(itemClickedData)
            }.thenReturn(Result.success(order), *nextOrders.map { Result.success(it) }.toTypedArray())
        }
        nextOrders.forEach { whenever(totalsRepository.getOrderById(it.id)).thenReturn(it) }
        val priceFormat: WooPosFormatPrice = mock {
            on { invoke(BigDecimal("1.00")) }.thenReturn("1.00$")
            on { invoke(BigDecimal("2.00")) }.thenReturn("2.00$")
            on { invoke(BigDecimal("3.00")) }.thenReturn("3.00$")
            on { invoke(BigDecimal("5.00")) }.thenReturn("5.00$")
        }
        val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock {
            on { events }.thenReturn(parentToChildrenEventFlow)
        }
        whenever(totalsRepository.getOrderById(orderId)).doSuspendableAnswer {
            beforeOrderLookup()
            order
        }
        whenever(totalsRepository.fetchOrderById(orderId)).doSuspendableAnswer {
            orderFetchFinished.await()
            when (isFetchFailing) {
                true -> null
                false -> order.copy(datePaid = datePaidOnServer)
            }
        }
        whenever(totalsRepository.getCouponsByIds(any())).thenReturn(couponsByIds)
        return createViewModel(
            totalsRepository = totalsRepository,
            priceFormat = priceFormat,
            parentToChildrenEventReceiver = parentToChildrenEventReceiver,
            cardReaderPaymentControllerFactory = controllerFactory,
        )
    }

    private suspend fun TestScope.givenPaymentNotConfirmed(
        datePaidOnServer: Date?,
        onRetry: () -> Unit,
        orderFetchFinished: Deferred<Unit> = CompletableDeferred(Unit),
        isFetchFailing: Boolean = false,
        paymentState: MutableStateFlow<CardReaderPaymentOrRefundState> = MutableStateFlow(
            CardReaderPaymentState.ProcessingPayment.ExternalReaderProcessingPayment("", {})
        ),
    ): WooPosTotalsViewModel {
        mockPaymentFailedTexts()
        givenCardReaderConnectedAndNetworkAvailable()
        val controller: CardReaderPaymentController = mock()
        val factory: WooPosCardReaderPaymentControllerFactory = mock()
        whenever(factory.create(any(), any(), any(), any())).thenReturn(controller)
        whenever(controller.paymentState).thenReturn(paymentState)
        val vm = createViewModelAndSetupForSuccessfulOrderCreation(
            controllerFactory = factory,
            datePaidOnServer = datePaidOnServer,
            orderFetchFinished = orderFetchFinished,
            isFetchFailing = isFetchFailing,
        )
        paymentState.value = CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment.NonCancelable(
            errorType = PaymentFlowError.CaptureOutcomeUnknown,
            onRetry = onRetry,
        )
        advanceUntilIdle()
        return vm
    }

    private fun createViewModel(
        resourceProvider: ResourceProvider = this.resourceProvider,
        parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver = mock(),
        totalsRepository: WooPosTotalsRepository = mock(),
        priceFormat: WooPosFormatPrice = mock(),
        savedState: SavedStateHandle = SavedStateHandle(),
        cardReaderPaymentControllerFactory: WooPosCardReaderPaymentControllerFactory = paymentControllerFactory,
    ) = WooPosTotalsViewModel(
        resourceProvider = resourceProvider,
        parentToChildrenEventReceiver = parentToChildrenEventReceiver,
        childrenToParentEventSender = childrenToParentEventSender,
        cardReaderFacade = cardReaderFacade,
        totalsRepository = totalsRepository,
        priceFormat = priceFormat,
        networkStatus = networkStatus,
        cardReaderPaymentControllerFactory = cardReaderPaymentControllerFactory,
        uiStringParser = uiStringParser,
        savedState = savedState,
        totalsAnalyticsTracker = WooPosTotalsAnalyticsTracker(
            analyticsTracker = analyticsTracker,
            analyticsData = timingData,
            productsDataSource = productsDataSource,
            paymentStateTracker = WooPosPaymentStateAnalyticsTracker(
                analyticsData = timingData,
                readerReadyForPaymentTracker = mock(),
            ),
        ),
        wooPosLogWrapper = wooPosLogWrapper,
        performIncrementalSyncUseCase = performIncrementalSyncUseCase,
        isTapToPayAvailable = isTapToPayAvailable,
        isCardPaymentEnabledForCountry = isCardPaymentEnabledForCountry,
        featureFlagRepository = featureFlagRepository,
        tapToPayAvailabilityStatus = tapToPayAvailabilityStatus,
        paymentsFlowTracker = tracker,
        builtInReaderConnector = builtInReaderConnector,
        remoteReaderPaymentFlow = remoteReaderPaymentFlow,
        effectiveReaderStatusProvider = WooPosEffectiveReaderStatusProvider(cardReaderFacade, remoteReaderSession),
        autoLock = autoLock,
        accessSession = accessSession,
        selectedSite = selectedSite,
        printReceiptCoordinatorFactory = printReceiptCoordinatorFactory,
    )
}
