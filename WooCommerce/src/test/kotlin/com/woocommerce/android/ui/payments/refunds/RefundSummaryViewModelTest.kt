package com.woocommerce.android.ui.payments.refunds

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.ui.products.RefreshProductsSignal
import com.woocommerce.android.ui.products.models.CurrencyFormattingParameters
import com.woocommerce.android.ui.products.models.SiteParameters
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.getOrAwaitValue
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUiStringSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.gateways.WCGatewayModel
import org.wordpress.android.fluxc.model.refunds.ComputedRefundLineItem
import org.wordpress.android.fluxc.model.refunds.RefundRequestItem
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.model.settings.CurrencyPosition
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCGatewayStore
import org.wordpress.android.fluxc.store.WCRefundStore
import java.math.BigDecimal
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class RefundSummaryViewModelTest : BaseUnitTest() {
    companion object {
        private const val ORDER_ID = 1L
        private const val STORE_REJECTION_MESSAGE = "Refund amount cannot be less than the total of line items."
        private const val WOO_VERSION = "11.3.0"
        private const val LOCAL_SITE_ID = 0
        private const val PRODUCT_LINE_ID = 21L
        private const val SHIPPING_LINE_ID = 22L
    }

    private val selectedSite: SelectedSite = mock()
    private val networkStatus: NetworkStatus = mock { on { isConnected() } doReturn true }
    private val orderDetailRepository: OrderDetailRepository = mock()
    private val gatewayStore: WCGatewayStore = mock()
    private val refundStore: WCRefundStore = mock {
        on { fetchAllRefunds(any(), any(), any(), any()) } doReturn WooResult(emptyList())
    }
    private val currencyFormatter: CurrencyFormatter = mock()
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) } doAnswer { it.arguments[0].toString() }
        on { getString(any(), any()) } doAnswer { i ->
            "You can refund " + i.arguments[1].toString()
        }
    }
    private val paymentChargeRepository: PaymentChargeRepository = mock()
    private val refreshProductsSignal: RefreshProductsSignal = mock()
    private val parameterRepository: ParameterRepository = mock {
        on { getParameters() } doReturn SiteParameters(
            currencyCode = "USD",
            currencySymbol = "$",
            currencyFormattingParameters = CurrencyFormattingParameters(
                currencyThousandSeparator = ",",
                currencyDecimalSeparator = ".",
                currencyDecimalNumber = 2,
                currencyPosition = CurrencyPosition.LEFT
            ),
            weightUnit = null,
            dimensionUnit = null,
            gmtOffset = 0f
        )
    }

    private val resolveRefundFlow: ResolveRefundFlow = mock {
        on { invoke() } doReturn RefundCalculationFlow.ServerComputed(WOO_VERSION)
    }
    private val serverRefundAvailabilityCache = ServerRefundAvailabilityCache()

    private lateinit var viewModel: RefundSummaryViewModel

    private lateinit var savedStateHandle: SavedStateHandle

    private fun initViewModel(
        refundItems: Array<RefundItem> = emptyArray(),
        isServerComputed: Boolean = false,
        savedStateHandle: SavedStateHandle = RefundSummaryFragmentArgs(
            orderId = ORDER_ID,
            refundAmount = "10",
            refundItems = refundItems,
            isServerComputed = isServerComputed
        ).toSavedStateHandle()
    ) {
        this.savedStateHandle = savedStateHandle
        whenever(selectedSite.get()).thenReturn(SiteModel())
        whenever(currencyFormatter.buildBigDecimalFormatter(any())).thenReturn { "" }

        viewModel = RefundSummaryViewModel(
            savedStateHandle = savedStateHandle,
            selectedSite = selectedSite,
            orderDetailRepository = orderDetailRepository,
            paymentChargeRepository = paymentChargeRepository,
            resourceProvider = resourceProvider,
            analyticsTrackerWrapper = analyticsTrackerWrapper,
            networkStatus = networkStatus,
            currencyFormatter = currencyFormatter,
            gatewayStore = gatewayStore,
            refundStore = refundStore,
            refundVerifier = RefundVerifier(selectedSite, refundStore),
            coroutineDispatchers = coroutinesTestRule.testDispatchers,
            refreshProductsSignal = refreshProductsSignal,
            parameterRepository = parameterRepository,
            resolveRefundFlow = resolveRefundFlow,
            serverRefundAvailabilityCache = serverRefundAvailabilityCache
        )
    }

    @Test
    fun `given non cash order, when successfully charge data loaded, then card info is visible`() {
        testBlocking {
            val chargeId = "charge_id"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "stripe",
                chargeId = chargeId
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card (Visa **** 1234)")

            initViewModel()

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.refundMethod).isEqualTo("Credit/Debit card (Visa **** 1234)")
        }
    }

    @Test
    fun `given eftpos card brand, when charge data loaded, then refund method uses lower case eftpos`() {
        testBlocking {
            val chargeId = "charge_id"
            val order = createTestOrder(
                paymentMethod = "woocommerce_payments",
                chargeId = chargeId
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(gatewayStore.getGateway(any(), any())).thenReturn(
                WCGatewayModel(
                    id = "woocommerce_payments",
                    title = "WooPayments (Card)",
                    description = "",
                    order = 0,
                    isEnabled = true,
                    methodTitle = "WooPayments",
                    methodDescription = "",
                    features = listOf("refunds")
                )
            )
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "eftpos_au",
                    cardLast4 = "0978",
                    paymentMethodType = "card_present"
                )
            )

            initViewModel()

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.refundMethod).isEqualTo("WooPayments (Card) (eftpos **** 0978)")
        }
    }

    @Test
    fun `given interac refund, when refund confirmed, then trigger card reader screen`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.firstOrNull()).isInstanceOf(RefundSummaryViewModel.NavigateToCardReaderScreen::class.java)
        }
    }

    @Test
    fun `given interac refund, when refund confirmed, then submit button is enabled again`() {
        testBlocking {
            // GIVEN
            val chargeId = "charge_id"
            val order = createTestOrder(paymentMethod = "cod")
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "visa",
                    cardLast4 = "1234",
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            initViewModel()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(viewModel.refundSummaryStateLiveData.liveData.value?.isSubmitButtonEnabled).isTrue()
        }
    }

    @Test
    fun `given interac refund, when refund confirmed, then snack bar is not triggered`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.any()).isNotInstanceOf(
                MultiLiveEvent.Event.ShowSnackbar::class.java
            )
        }
    }

    @Test
    fun `given non interac refund, when refund confirmed, then snack bar is triggered with refund message`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "card_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat((events.firstOrNull() as? MultiLiveEvent.Event.ShowSnackbar)?.message).isEqualTo(
                R.string.order_refunds_amount_refund_progress_message
            )
        }
    }

    @Test
    fun `given interac refund, when initiating refund, then trigger updating backend snackbar`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onInteracCardRefunded()

            assertThat(events.firstOrNull()).isEqualTo(
                MultiLiveEvent.Event.ShowSnackbar(
                    R.string.card_reader_interac_refund_notifying_backend_about_successful_refund
                )
            )
        }
    }

    @Test
    fun `given non-interac refund, when initiating refund, then don't trigger updating backend snackbar`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "card_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.any()).isNotEqualTo(
                MultiLiveEvent.Event.ShowSnackbar(
                    R.string.card_reader_interac_refund_notifying_backend_about_successful_refund
                )
            )
        }
    }

    @Test
    fun `given interac refund, when initiating refund fails, then trigger updating backend failed snackbar`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = BaseRequest.GenericErrorType.NETWORK_ERROR
                    )
                )
            )

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onInteracCardRefunded()

            assertThat(events[1]).isEqualTo(
                MultiLiveEvent.Event.ShowSnackbar(
                    R.string.card_reader_interac_refund_store_not_updated
                )
            )
        }
    }

    @Test
    fun `given non-interac refund, when initiating refund fails, then don't trigger update failed snackbar`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "card_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = BaseRequest.GenericErrorType.NETWORK_ERROR
                    )
                )
            )

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.any()).isNotEqualTo(
                MultiLiveEvent.Event.ShowSnackbar(
                    R.string.card_reader_interac_refund_store_not_updated
                )
            )
        }
    }

    @Test
    fun `given non-interac refund, when refund() fails, then trigger failed snackbar`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "card_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = BaseRequest.GenericErrorType.NETWORK_ERROR
                    )
                )
            )

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.last()).isEqualTo(
                MultiLiveEvent.Event.ShowSnackbar(
                    R.string.order_refunds_amount_refund_error
                )
            )
        }
    }

    @Test
    fun `given non-interac refund, when refund confirmed, then do not trigger card reader screen`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "card_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.firstOrNull()).isNotInstanceOf(
                RefundSummaryViewModel.NavigateToCardReaderScreen::class.java
            )
        }
    }

    @Test
    fun `given charges call fails, when refund confirmed, then do not trigger card reader screen`() {
        testBlocking {
            val chargeId = "charge_id"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Error
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            assertThat(events.firstOrNull()).isNotInstanceOf(
                RefundSummaryViewModel.NavigateToCardReaderScreen::class.java
            )
        }
    }

    @Test
    fun `given non cash order, when charge data loaded with error, then card info is not visible`() {
        testBlocking {
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "stripe",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.refundMethod).isEqualTo("Credit/Debit card")
        }
    }

    @Test
    fun `given non cash order, when charge data loaded, then button enabled`() {
        testBlocking {
            val orderWithNonCash = createTestOrder(
                paymentMethod = "stripe",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithNonCash)
            initViewModel()

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.isSubmitButtonEnabled).isTrue()
        }
    }

    @Test
    fun `given non cash order and text summary to long, when charge data loaded, then button not enabled`() {
        testBlocking {
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "stripe",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)

            initViewModel()

            viewModel.onRefundSummaryTextChanged(10, 100)

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.isSubmitButtonEnabled).isFalse()
        }
    }

    @Test
    fun `given non cash order and non charge id in order, when charge data loading, then card info is not visible`() {
        testBlocking {
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "stripe",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()

            val viewState = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()

            assertThat(viewState.refundMethod).isEqualTo("Credit/Debit card")
        }
    }

    @Test
    fun `given there is network connection, when refund is confirmed, then proper tracks event is triggered`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            val state = viewModel.refundSummaryStateLiveData.liveData.getOrAwaitValue()
            viewModel.onRefundConfirmed(true)

            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.REFUND_CREATE,
                mapOf(
                    AnalyticsTracker.KEY_ORDER_ID to ORDER_ID,
                    AnalyticsTracker.KEY_REFUND_IS_FULL to false.toString(),
                    AnalyticsTracker.KEY_REFUND_METHOD to "manual",
                    AnalyticsTracker.KEY_AMOUNT to (state).refundAmount.toString(),
                    AnalyticsTracker.KEY_REFUND_FLOW to AnalyticsTracker.VALUE_REFUND_FLOW_LOCAL
                )
            )
        }
    }

    @Test
    fun `given there is no network connection, when refund is confirmed, then tracks event is not triggered`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(networkStatus.isConnected()).thenReturn(false)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")

            initViewModel()
            viewModel.onRefundConfirmed(true)

            verify(analyticsTrackerWrapper, never()).track(any(), any())
        }
    }

    @Test
    fun `when refund error, then proper tracks event is triggered`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = BaseRequest.GenericErrorType.NETWORK_ERROR
                    )
                )
            )

            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onInteracCardRefunded()

            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.REFUND_CREATE_FAILED,
                mapOf(
                    AnalyticsTracker.KEY_ORDER_ID to ORDER_ID,
                    AnalyticsTracker.KEY_ERROR_CONTEXT to RefundSummaryViewModel::class.java.simpleName,
                    AnalyticsTracker.KEY_ERROR_TYPE to "GENERIC_ERROR",
                    AnalyticsTracker.KEY_ERROR_DESC to null,
                    AnalyticsTracker.KEY_REFUND_FLOW to AnalyticsTracker.VALUE_REFUND_FLOW_LOCAL
                )
            )
        }
    }

    @Test
    fun `when refund success, then proper tracks event is triggered`() {
        testBlocking {
            val chargeId = "charge_id"
            val cardBrand = "visa"
            val cardLast4 = "1234"
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
                chargeId = chargeId,
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = cardBrand,
                    cardLast4 = cardLast4,
                    paymentMethodType = "interac_present"
                )
            )
            whenever(resourceProvider.getString(R.string.order_refunds_manual_refund))
                .thenReturn("Credit/Debit card")
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    model = WCRefundModel(
                        id = 1L,
                        dateCreated = Date(),
                        amount = BigDecimal.ZERO,
                        reason = "",
                        automaticGatewayRefund = false,
                        items = listOf(),
                        shippingLineItems = listOf(),
                        feeLineItems = listOf()
                    )
                )
            )

            initViewModel()
            viewModel.onInteracCardRefunded()

            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.REFUND_CREATE_SUCCESS,
                mapOf(
                    AnalyticsTracker.KEY_ORDER_ID to ORDER_ID,
                    AnalyticsTracker.KEY_ID to 1L,
                    AnalyticsTracker.KEY_REFUND_FLOW to AnalyticsTracker.VALUE_REFUND_FLOW_LOCAL
                )
            )
        }
    }

    @Test
    fun `given refunded products, when refund succeeds, then only refunded product stock change is signalled`() {
        testBlocking {
            val refundedProductId = 101L
            val notRefundedProductId = 202L
            val refundedItem = ProductRefundListItem(
                orderItem = OrderTestUtils.generateTestOrderItems(productId = refundedProductId).first(),
                quantity = 1
            )
            val notRefundedItem = ProductRefundListItem(
                orderItem = OrderTestUtils.generateTestOrderItems(productId = notRefundedProductId).first(),
                quantity = 0
            )
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).thenReturn(
                WooResult(
                    model = WCRefundModel(
                        id = 1L,
                        dateCreated = Date(),
                        amount = BigDecimal.ZERO,
                        reason = "",
                        automaticGatewayRefund = false,
                        items = listOf(),
                        shippingLineItems = listOf(),
                        feeLineItems = listOf()
                    )
                )
            )

            initViewModel(refundItems = arrayOf(refundedItem, notRefundedItem))
            viewModel.onRefundConfirmed(true)

            verify(refreshProductsSignal).notifyProductsChanged(listOf(refundedProductId))
        }
    }

    @Test
    fun `when refund is issued, then proper track event is triggered`() {
        testBlocking {
            val orderWithMultipleShipping = createTestOrder(
                paymentMethod = "cod",
            )
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(orderWithMultipleShipping)
            whenever(resourceProvider.getString(any())).thenReturn("")

            initViewModel()
            viewModel.onRefundIssued("")

            verify(analyticsTrackerWrapper).track(
                AnalyticsEvent.CREATE_ORDER_REFUND_SUMMARY_REFUND_BUTTON_TAPPED,
                mapOf(
                    AnalyticsTracker.KEY_ORDER_ID to ORDER_ID
                )
            )
        }
    }

    @Test
    fun `given items worth more than the refund amount, when refunding, then items are scaled to the amount`() {
        testBlocking {
            // GIVEN
            val item = ProductRefundListItem(
                orderItem = OrderTestUtils.generateTestOrderItems(productId = 101L).first(),
                quantity = 1,
                subtotal = BigDecimal("20.00")
            )
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(WooResult(model = createRefundModel()))

            // WHEN
            initViewModel(refundItems = arrayOf(item))
            viewModel.onRefundConfirmed(true)

            // THEN
            val itemsCaptor = argumentCaptor<List<RefundRequestItem>>()
            verify(refundStore).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = anyOrNull(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = itemsCaptor.capture()
            )
            assertThat(itemsCaptor.firstValue.single().total).isEqualByComparingTo("10")
        }
    }

    @Test
    fun `given store rejects the refund, when refunding, then store message is shown`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(
                WooResult(
                    error = WooError(
                        type = WooErrorType.GENERIC_ERROR,
                        original = BaseRequest.GenericErrorType.UNKNOWN,
                        message = STORE_REJECTION_MESSAGE,
                        apiErrorCode = "woocommerce_rest_invalid_refund_amount"
                    )
                )
            )

            // WHEN
            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events).contains(ShowUiStringSnackbar(UiStringText(STORE_REJECTION_MESSAGE)))
        }
    }

    @Test
    fun `given refund fails without a store error, when refunding, then generic error is shown`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(
                WooResult(
                    error = WooError(
                        type = WooErrorType.TIMEOUT,
                        original = BaseRequest.GenericErrorType.TIMEOUT,
                        message = "timeout"
                    )
                )
            )

            // WHEN
            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events).contains(ShowSnackbar(R.string.order_refunds_amount_refund_error))
        }
    }

    @Test
    fun `given refund sent but order update failed, when refunding, then refund sent dialog is shown`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(refundSentOrderUpdateFailedResult())

            // WHEN
            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events).contains(RefundSummaryViewModel.ShowRefundSentOrderUpdateFailed)
            assertThat(events).doesNotContain(ShowSnackbar(R.string.order_refunds_amount_refund_error))
            assertThat(events).doesNotContain(MultiLiveEvent.Event.Exit)
        }
    }

    @Test
    fun `given refund request running, when refund confirmed again, then no second request is sent`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(networkStatus.isConnected()).thenReturn(true)
            val refundResponse = CompletableDeferred<WooResult<WCRefundModel>>()
            whenever(
                refundStore.createItemsRefund(
                    site = any(),
                    orderId = any(),
                    amount = anyOrNull(),
                    reason = any(),
                    restockItems = any(),
                    autoRefund = any(),
                    items = any()
                )
            ).doSuspendableAnswer { refundResponse.await() }
            initViewModel()

            // WHEN
            viewModel.onRefundConfirmed(true)
            viewModel.onRefundConfirmed(true)

            // THEN
            verify(refundStore, times(1)).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = anyOrNull(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
            assertThat(viewModel.refundSummaryStateLiveData.liveData.value?.isSubmitButtonEnabled).isFalse()
            assertThat(viewModel.isRefundInProgress).isTrue()
        }
    }

    @Test
    fun `given refund sent but order update failed, when refund confirmed again, then no second request is sent`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(networkStatus.isConnected()).thenReturn(true)
            givenRefundResult(refundSentOrderUpdateFailedResult())
            initViewModel()
            viewModel.onRefundConfirmed(true)

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            verify(refundStore, times(1)).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = anyOrNull(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
            assertThat(viewModel.refundSummaryStateLiveData.liveData.value?.isSubmitButtonEnabled).isFalse()
            assertThat(viewModel.isRefundInProgress).isFalse()
        }
    }

    @Test
    fun `given generic refund error, when refund confirmed, then form is enabled again`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(networkStatus.isConnected()).thenReturn(true)
            givenRefundResult(WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)))
            initViewModel()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(viewModel.refundSummaryStateLiveData.liveData.value?.isSubmitButtonEnabled).isTrue()
        }
    }

    @Test
    fun `given interac refund, when backend returns refund sent but order update failed, then interac message is shown`() {
        testBlocking {
            // GIVEN
            val chargeId = "charge_id"
            val order = createTestOrder(paymentMethod = "cod", chargeId = chargeId)
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment(chargeId)).thenReturn(
                PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                    cardBrand = "visa",
                    cardLast4 = "1234",
                    paymentMethodType = "interac_present"
                )
            )
            givenRefundResult(refundSentOrderUpdateFailedResult())
            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }

            // WHEN
            viewModel.onInteracCardRefunded()

            // THEN
            assertThat(events).contains(
                ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated)
            )
            assertThat(events).doesNotContain(RefundSummaryViewModel.ShowRefundSentOrderUpdateFailed)
        }
    }

    @Test
    fun `given refund sent dialog shown, when acknowledged, then flow exits to the order`() {
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(refundSentOrderUpdateFailedResult())
            initViewModel()
            val events = mutableListOf<MultiLiveEvent.Event>()
            viewModel.event.observeForever { events.add(it) }
            viewModel.onRefundConfirmed(true)

            // WHEN
            viewModel.onRefundSentOrderUpdateFailedAcknowledged()

            // THEN
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
        }
    }

    private fun refundSentOrderUpdateFailedResult() = WooResult<WCRefundModel>(
        error = WooError(
            type = WooErrorType.GENERIC_ERROR,
            original = BaseRequest.GenericErrorType.SERVER_ERROR,
            message = "Do not refund again.",
            apiErrorCode = "woocommerce_refund_post_payment_error"
        )
    )

    @Test
    fun `given server preview confirmed, when refunding, then refund is created with computed totals`() = testBlocking {
        // GIVEN
        val order = createTestOrder(paymentMethod = "cod")
        whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
        serverRefundAvailabilityCache.markAvailable(LOCAL_SITE_ID, WOO_VERSION)
        givenComputedRefundResult(WooResult(model = createRefundModel()))

        // WHEN
        initViewModel(
            refundItems = arrayOf(givenProductItem(quantity = 2), givenShippingItem()),
            isServerComputed = true
        )
        viewModel.onRefundConfirmed(true)

        // THEN
        verify(refundStore).createComputedItemsRefund(
            site = any(),
            orderId = eq(ORDER_ID),
            reason = eq(""),
            autoRefund = eq(false),
            restockItems = eq(true),
            amount = isNull(),
            items = eq(
                listOf(
                    ComputedRefundLineItem.quantityBased(lineItemId = PRODUCT_LINE_ID, quantity = 2),
                    ComputedRefundLineItem.quantityBased(lineItemId = SHIPPING_LINE_ID, quantity = 1)
                )
            )
        )
        verify(refundStore, never()).createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any())
    }

    @Test
    fun `given interac server computed refund, when refunding, then the card refund amount is sent`() = testBlocking {
        // GIVEN
        val order = createTestOrder(paymentMethod = "cod")
        whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("charge_id")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = "interac_present"
            )
        )
        whenever(resourceProvider.getString(R.string.order_refunds_manual_refund)).thenReturn("Credit/Debit card")
        serverRefundAvailabilityCache.markAvailable(LOCAL_SITE_ID, WOO_VERSION)
        givenComputedRefundResult(WooResult(model = createRefundModel()))

        // WHEN
        initViewModel(refundItems = arrayOf(givenProductItem(quantity = 1)), isServerComputed = true)
        viewModel.onInteracCardRefunded()

        // THEN
        verify(refundStore).createComputedItemsRefund(
            site = any(),
            orderId = any(),
            reason = any(),
            autoRefund = any(),
            restockItems = any(),
            amount = eq(BigDecimal("10")),
            items = any()
        )
    }

    @Test
    fun `given server preview not confirmed in this process, when refunding, then refund is calculated locally`() =
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            givenRefundResult(WooResult(model = createRefundModel()))
            val item = givenProductItem(quantity = 1).copy(subtotal = BigDecimal("20.00"))

            // WHEN
            initViewModel(refundItems = arrayOf(item), isServerComputed = true)
            viewModel.onRefundConfirmed(true)

            // THEN
            val itemsCaptor = argumentCaptor<List<RefundRequestItem>>()
            verify(refundStore).createItemsRefund(
                site = any(),
                orderId = any(),
                amount = eq(BigDecimal("10")),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = itemsCaptor.capture()
            )
            assertThat(itemsCaptor.firstValue.single().total).isEqualByComparingTo("10")
            verify(
                refundStore,
                never()
            ).createComputedItemsRefund(any(), any(), any(), any(), any(), anyOrNull(), any())
        }

    @Test
    fun `given amount was calculated locally, when refunding on a server capable store, then refund is calculated locally`() =
        testBlocking {
            // GIVEN
            val order = createTestOrder(paymentMethod = "cod")
            whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
            serverRefundAvailabilityCache.markAvailable(LOCAL_SITE_ID, WOO_VERSION)
            givenRefundResult(WooResult(model = createRefundModel()))

            // WHEN
            initViewModel(refundItems = arrayOf(givenProductItem(quantity = 1)), isServerComputed = false)
            viewModel.onRefundConfirmed(true)

            // THEN
            verify(refundStore).createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any())
            verify(
                refundStore,
                never()
            ).createComputedItemsRefund(any(), any(), any(), any(), any(), anyOrNull(), any())
        }

    @Test
    fun `given server computed refund, when refund succeeds, then server computed flow is tracked`() = testBlocking {
        // GIVEN
        val order = createTestOrder(paymentMethod = "cod")
        whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
        serverRefundAvailabilityCache.markAvailable(LOCAL_SITE_ID, WOO_VERSION)
        givenComputedRefundResult(WooResult(model = createRefundModel()))

        // WHEN
        initViewModel(refundItems = arrayOf(givenProductItem(quantity = 1)), isServerComputed = true)
        viewModel.onRefundConfirmed(true)

        // THEN
        verify(analyticsTrackerWrapper).track(
            AnalyticsEvent.REFUND_CREATE_SUCCESS,
            mapOf(
                AnalyticsTracker.KEY_ORDER_ID to ORDER_ID,
                AnalyticsTracker.KEY_ID to 1L,
                AnalyticsTracker.KEY_REFUND_FLOW to AnalyticsTracker.VALUE_REFUND_FLOW_SERVER_COMPUTED
            )
        )
    }

    @Test
    fun `given existing refunds can't be fetched, when refund confirmed, then refund is not started`() = testBlocking {
        // GIVEN
        givenOrder(cardType = "interac_present")
        givenStoreRefunds(refundsErrorResult())
        initViewModel()
        val events = collectEvents()

        // WHEN
        viewModel.onRefundConfirmed(true)

        // THEN
        assertThat(events).containsExactly(ShowSnackbar(R.string.order_refunds_check_failed))
        assertThat(isSubmitButtonEnabled()).isTrue()
        verifyStoreRefundRequests(0)
        verify(analyticsTrackerWrapper, never()).track(eq(AnalyticsEvent.REFUND_CREATE), any())
    }

    @Test
    fun `given card refunded but store update failed, when refund confirmed again, then only store is updated`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()
            assertThat(events).contains(ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated))
            assertThat(isSubmitButtonEnabled()).isTrue()
            givenRefundResult(WooResult(createRefundModel()))

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events.filterIsInstance<RefundSummaryViewModel.NavigateToCardReaderScreen>()).hasSize(1)
            verifyStoreRefundRequests(2)
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
        }

    @Test
    fun `given card refunded and store keeps failing, when refund retried, then reader is never opened again`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()

            // WHEN
            repeat(3) { viewModel.onRefundConfirmed(true) }

            // THEN
            assertThat(events.filterIsInstance<RefundSummaryViewModel.NavigateToCardReaderScreen>()).hasSize(1)
            verifyStoreRefundRequests(4)
        }

    @Test
    fun `given card refunded and process recreated, when refund confirmed, then reader is not opened again`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()
            initViewModel(savedStateHandle = savedStateHandle)
            val events = collectEvents()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events.filterIsInstance<RefundSummaryViewModel.NavigateToCardReaderScreen>()).isEmpty()
            assertThat(events).contains(ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated))
            verifyStoreRefundRequests(2)
        }

    @Test
    fun `given webhook recorded the refund after the failure, when refund confirmed again, then refund succeeds`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()
            givenStoreRefunds(WooResult(listOf(createRefundModel(id = 2L, amount = BigDecimal("10.00")))))

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            verifyStoreRefundRequests(1)
            assertThat(events).contains(ShowSnackbar(R.string.order_refunds_amount_refund_successful))
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
        }

    @Test
    fun `given card refunded and refunds can't be checked, when refund confirmed again, then store is not updated`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)
            givenStoreRefunds(refundsErrorResult())
            viewModel.onInteracCardRefunded()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            verifyStoreRefundRequests(1)
            assertThat(events.last()).isEqualTo(ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated))
            assertThat(isSubmitButtonEnabled()).isTrue()
        }

    @Test
    fun `given reader refund was cancelled, when refund confirmed again, then reader is opened again`() = testBlocking {
        // GIVEN
        givenOrder(cardType = "interac_present")
        initViewModel()
        val events = collectEvents()
        viewModel.onRefundConfirmed(true)

        // WHEN
        viewModel.onRefundConfirmed(true)

        // THEN
        assertThat(events.filterIsInstance<RefundSummaryViewModel.NavigateToCardReaderScreen>()).hasSize(2)
        verifyStoreRefundRequests(0)
    }

    @Test
    fun `given card refunded, when store is being updated, then submit is disabled and refund is in progress`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            val storeResponse = CompletableDeferred<WooResult<WCRefundModel>>()
            whenever(refundStore.createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any()))
                .doSuspendableAnswer { storeResponse.await() }
            initViewModel()
            viewModel.onRefundConfirmed(true)

            // WHEN
            viewModel.onInteracCardRefunded()
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(isSubmitButtonEnabled()).isFalse()
            assertThat(viewModel.isRefundInProgress).isTrue()
            verifyStoreRefundRequests(1)
        }

    @Test
    fun `given card refunded and response is lost but store has the refund, when store updated, then refund succeeds`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            val oldRefund = createRefundModel(id = 1L, amount = BigDecimal("10.00"))
            val newRefund = createRefundModel(id = 2L, amount = BigDecimal("10.00"))
            whenever(refundStore.fetchAllRefunds(any(), any(), any(), any()))
                .thenReturn(WooResult(listOf(oldRefund)), WooResult(listOf(newRefund, oldRefund)))
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)

            // WHEN
            viewModel.onInteracCardRefunded()

            // THEN
            assertThat(events).doesNotContain(ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated))
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
            verify(analyticsTrackerWrapper).track(
                eq(AnalyticsEvent.REFUND_CREATE_SUCCESS),
                argThat { get(AnalyticsTracker.KEY_ID) == 2L }
            )
        }

    @Test
    fun `given older refund with the same amount, when store update fails, then it doesn't count as success`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenStoreRefunds(WooResult(listOf(createRefundModel(amount = BigDecimal("10.00")))))
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events.last()).isEqualTo(ShowSnackbar(R.string.card_reader_interac_refund_store_not_updated))
            assertThat(isSubmitButtonEnabled()).isTrue()
            verifyStoreRefundRequests(2)
        }

    @Test
    fun `given regular card, when refund fails and is retried, then store's refunds are never fetched`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "card_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            val events = collectEvents()

            // WHEN
            viewModel.onRefundConfirmed(true)
            viewModel.onRefundConfirmed(true)

            // THEN
            verify(refundStore, never()).fetchAllRefunds(any(), any(), any(), any())
            verifyStoreRefundRequests(2)
            assertThat(events.last()).isEqualTo(ShowSnackbar(R.string.order_refunds_amount_refund_error))
            assertThat(isSubmitButtonEnabled()).isTrue()
        }

    @Test
    fun `given regular card, when process recreated while refund was running, then submit stays disabled`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "card_present")
            whenever(refundStore.createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any()))
                .doSuspendableAnswer { awaitCancellation() }
            initViewModel()
            viewModel.onRefundConfirmed(true)

            // WHEN
            initViewModel(savedStateHandle = savedStateHandle)

            // THEN
            assertThat(isSubmitButtonEnabled()).isFalse()
        }

    @Test
    fun `given process recreated while store was being updated, when refund confirmed, then only store is updated`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            whenever(refundStore.createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any()))
                .doSuspendableAnswer { awaitCancellation() }
            initViewModel()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()
            assertThat(isSubmitButtonEnabled()).isFalse()
            initViewModel(savedStateHandle = savedStateHandle)
            assertThat(isSubmitButtonEnabled()).isTrue()
            val events = collectEvents()
            givenRefundResult(WooResult(createRefundModel()))

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            assertThat(events.filterIsInstance<RefundSummaryViewModel.NavigateToCardReaderScreen>()).isEmpty()
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
            verifyStoreRefundRequests(2)
        }

    @Test
    fun `given webhook recorded the refund while process was dead, when refund confirmed, then store is not updated`() =
        testBlocking {
            // GIVEN
            givenOrder(cardType = "interac_present")
            givenRefundResult(refundTimeoutResult())
            initViewModel()
            viewModel.onRefundConfirmed(true)
            viewModel.onInteracCardRefunded()
            givenStoreRefunds(WooResult(listOf(createRefundModel(id = 2L, amount = BigDecimal("10.00")))))
            initViewModel(savedStateHandle = savedStateHandle)
            val events = collectEvents()

            // WHEN
            viewModel.onRefundConfirmed(true)

            // THEN
            verifyStoreRefundRequests(1)
            assertThat(events.last()).isEqualTo(MultiLiveEvent.Event.Exit)
        }

    @Test
    fun `given existing refunds are being fetched, when refund confirmed, then submit is disabled`() = testBlocking {
        // GIVEN
        givenOrder(cardType = "interac_present")
        whenever(refundStore.fetchAllRefunds(any(), any(), any(), any())).doSuspendableAnswer { awaitCancellation() }
        initViewModel()

        // WHEN
        viewModel.onRefundConfirmed(true)

        // THEN
        assertThat(isSubmitButtonEnabled()).isFalse()
        assertThat(viewModel.isRefundInProgress).isTrue()
    }

    private suspend fun givenOrder(cardType: String) {
        val order = createTestOrder(paymentMethod = "cod")
        whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(order)
        whenever(paymentChargeRepository.fetchCardDataUsedForOrderPayment("charge_id")).thenReturn(
            PaymentChargeRepository.CardDataUsedForOrderPaymentResult.Success(
                cardBrand = "visa",
                cardLast4 = "1234",
                paymentMethodType = cardType
            )
        )
    }

    private suspend fun givenStoreRefunds(result: WooResult<List<WCRefundModel>>) {
        whenever(refundStore.fetchAllRefunds(any(), any(), any(), any())).thenReturn(result)
    }

    private fun collectEvents() = mutableListOf<MultiLiveEvent.Event>().also { events ->
        viewModel.event.observeForever { events.add(it) }
    }

    private fun isSubmitButtonEnabled() = viewModel.refundSummaryStateLiveData.liveData.value?.isSubmitButtonEnabled

    private suspend fun verifyStoreRefundRequests(count: Int) {
        verify(refundStore, times(count)).createItemsRefund(any(), any(), anyOrNull(), any(), any(), any(), any())
    }

    private fun refundTimeoutResult() =
        WooResult<WCRefundModel>(WooError(WooErrorType.TIMEOUT, BaseRequest.GenericErrorType.TIMEOUT))

    private fun refundsErrorResult() =
        WooResult<List<WCRefundModel>>(WooError(WooErrorType.TIMEOUT, BaseRequest.GenericErrorType.TIMEOUT))

    private suspend fun givenComputedRefundResult(result: WooResult<WCRefundModel>) {
        whenever(
            refundStore.createComputedItemsRefund(
                site = any(),
                orderId = any(),
                reason = any(),
                autoRefund = any(),
                restockItems = any(),
                amount = anyOrNull(),
                items = any()
            )
        ).thenReturn(result)
    }

    private fun givenProductItem(quantity: Int) = ProductRefundListItem(
        orderItem = OrderTestUtils.generateTestOrderItems(productId = 101L).first().copy(itemId = PRODUCT_LINE_ID),
        quantity = quantity,
        subtotal = BigDecimal("5.00")
    )

    private fun givenShippingItem() = ShippingRefundListItem(
        shippingLine = Order.ShippingLine(
            itemId = SHIPPING_LINE_ID,
            methodId = "flat_rate",
            methodTitle = "Flat rate",
            totalTax = BigDecimal.ZERO,
            total = BigDecimal("5.00"),
            taxes = emptyList()
        ),
        isSelected = true
    )

    private suspend fun givenRefundResult(result: WooResult<WCRefundModel>) {
        whenever(
            refundStore.createItemsRefund(
                site = any(),
                orderId = any(),
                amount = anyOrNull(),
                reason = any(),
                restockItems = any(),
                autoRefund = any(),
                items = any()
            )
        ).thenReturn(result)
    }

    private fun createRefundModel(id: Long = 1L, amount: BigDecimal = BigDecimal.ZERO) = WCRefundModel(
        id = id,
        dateCreated = Date(),
        amount = amount,
        reason = "",
        automaticGatewayRefund = false,
        items = listOf(),
        shippingLineItems = listOf(),
        feeLineItems = listOf()
    )

    private fun createTestOrder(
        paymentMethod: String = "cod",
        chargeId: String = "charge_id",
    ): Order = mock {
        on { id } doReturn ORDER_ID
        on { this.paymentMethod } doReturn paymentMethod
        on { this.chargeId } doReturn chargeId
        on { currency } doReturn "USD"
        on { maxRefund } doReturn BigDecimal("50.00")
        on { refundTotal } doReturn BigDecimal.ZERO
    }
}
