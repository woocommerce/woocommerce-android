package com.woocommerce.android.ui.orders

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R.string
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.extensions.takeIfNotEqualTo
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.AmbiguousLocation
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Location
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Order.OrderStatus
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.model.Product
import com.woocommerce.android.model.Refund
import com.woocommerce.android.model.RequestResult
import com.woocommerce.android.model.ShippingLabel
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.model.SubscriptionPeriod
import com.woocommerce.android.model.WooPlugin
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.ProductImageMap
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.OrderNavigationTarget.AddOrderNote
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditBillingAddress
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditCustomerNote
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditOrder
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditShippingAddress
import com.woocommerce.android.ui.orders.OrderNavigationTarget.IssueOrderRefund
import com.woocommerce.android.ui.orders.OrderNavigationTarget.PreviewReceipt
import com.woocommerce.android.ui.orders.OrderNavigationTarget.StartWooShippingLabelCreationFlow
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewOrderedAddons
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewPrintCustomsForm
import com.woocommerce.android.ui.orders.creation.shipping.GetShippingMethodsWithOtherValue
import com.woocommerce.android.ui.orders.creation.shipping.RefreshShippingMethods
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutField
import com.woocommerce.android.ui.orders.details.AdditionalCheckoutFields
import com.woocommerce.android.ui.orders.details.FetchMissingStateNames
import com.woocommerce.android.ui.orders.details.GetOrderSubscriptions
import com.woocommerce.android.ui.orders.details.GetShippingLabelSupport
import com.woocommerce.android.ui.orders.details.OrderDetailFragmentArgs
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiMapper
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailRefundedShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.orders.details.OrderDetailScreenState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineContentUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineUiMapper
import com.woocommerce.android.ui.orders.details.OrderDetailTracker
import com.woocommerce.android.ui.orders.details.OrderDetailUiMapper
import com.woocommerce.android.ui.orders.details.OrderDetailUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewModel
import com.woocommerce.android.ui.orders.details.OrderDetailViewState
import com.woocommerce.android.ui.orders.details.OrderDetailViewState.OrderInfo
import com.woocommerce.android.ui.orders.details.OrderProductMapper
import com.woocommerce.android.ui.orders.details.ShippingLabelSupport
import com.woocommerce.android.ui.orders.details.adapter.OrderDetailRefundsLineBuilder
import com.woocommerce.android.ui.orders.wooshippinglabels.GetShipments
import com.woocommerce.android.ui.orders.wooshippinglabels.ShippingLabelSampleData
import com.woocommerce.android.ui.orders.wooshippinglabels.datasource.WooShippingEligibilityDataStore
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.networking.EligibilityResponse
import com.woocommerce.android.ui.orders.wooshippinglabels.networking.WooShippingLabelRepository
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptHelper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.products.addons.AddonRepository
import com.woocommerce.android.ui.products.details.ProductDetailRepository
import com.woocommerce.android.util.ContinuationWrapper
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.util.PhoneContactOption
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUndoSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito
import org.mockito.Mockito.mockingDetails
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.OrderAttributionInfo
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.CoreOrderStatus
import org.wordpress.android.fluxc.store.WCOrderStore.OnOrderChanged
import org.wordpress.android.fluxc.store.WCOrderStore.OrderError
import org.wordpress.android.fluxc.store.WCOrderStore.UpdateOrderResult
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.utils.DateUtils
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicInteger

@ExperimentalCoroutinesApi
class OrderDetailViewModelTest : BaseUnitTest() {
    companion object {
        private const val ORDER_ID = 1L
        private const val CUSTOMER_ID = 42L
        private const val CUSTOMER_EMAIL = "carissa@example.com"
        private const val CUSTOMER_PHONE = "+15550102030"
        private const val INVOICE_URL = "https://example.com/commercial-invoice.pdf"
        private const val UNKNOWN_LABEL_ID = 999L
        private const val WOO_SHIPMENT_ID = 7
        private const val ORDER_SITE_ID = 1
        private const val MAX_CONCURRENT_LOOKUPS = 4
        private const val SHARING_TIMEOUT_MS = 5_000L
    }

    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private val networkStatus: NetworkStatus = mock()
    private val appPrefsWrapper: AppPrefs = mock {
        on(it.isTrackingExtensionAvailable()).thenAnswer { true }
    }
    private val editor = mock<SharedPreferences.Editor>()
    private val preferences = mock<SharedPreferences> { whenever(it.edit()).thenReturn(editor) }
    private val selectedSite: SelectedSite = mock()
    private val pluginsInfo = HashMap<String, WooPlugin>()
    private val orderDetailRepository: OrderDetailRepository = mock {
        on { getOrderDetailsPluginsInfo() } doReturn pluginsInfo
        on { hasVirtualProductsOnly(any()) } doReturn false
        on { getProductCountForOrder(any()) } doReturn 0
        on { getOrderRefunds(any()) } doReturn emptyList()
        on { getOrderShipmentTrackings(any()) } doReturn emptyList()
        on { getOrderShippingLabels(any()) } doReturn emptyList()
        on { isOrderEligibleForSLCreation(any()) } doReturn false
    }
    private val addonsRepository: AddonRepository = mock {
        on { containsAddonsFrom(any()) } doReturn false
    }
    private val paymentsFlowTracker: PaymentsFlowTracker = mock()
    private val orderDetailTracker: OrderDetailTracker = mock()
    private val resources: ResourceProvider = mock {
        on { getString(any()) } doAnswer { invocationOnMock -> invocationOnMock.arguments[0].toString() }
        on { getString(any(), any()) } doAnswer { invocationOnMock -> invocationOnMock.arguments[0].toString() }
    }
    private val getShippingLabelSupport: GetShippingLabelSupport = mock {
        on { invoke() } doReturn ShippingLabelSupport.WCS_SUPPORTED
    }
    private val shippingLabelRepository: WooShippingLabelRepository = mock()
    private val shippingEligibilityDataStore: WooShippingEligibilityDataStore = mock()
    private val getWooShippingShipments: GetShipments = mock()

    private val savedState = OrderDetailFragmentArgs(
        orderId = ORDER_ID,
        allOrderIds = arrayOf(ORDER_ID).toLongArray()
    ).toSavedStateHandle()

    private val orderProductMapper = OrderProductMapper()
    private val productDetailRepository: ProductDetailRepository = mock()
    private val paymentReceiptHelper: PaymentReceiptHelper = mock {
        on { isReceiptAvailable(any()) }.thenReturn(false)
        on { getReceiptUrl(any()) }.thenReturn(Result.success("https://www.testname.com"))
    }

    private val order = OrderTestUtils.generateTestOrder(ORDER_ID)
    private val customerOrder = order.copy(
        customer = Order.Customer(
            customerId = CUSTOMER_ID,
            billingAddress = Address.EMPTY.copy(email = CUSTOMER_EMAIL, phone = CUSTOMER_PHONE),
            shippingAddress = Address.EMPTY,
        )
    )
    private val orderInfo = OrderInfo(OrderTestUtils.generateTestOrder(ORDER_ID))
    private val orderStatus = OrderStatus(order.status.value, order.status.value)
    private val testOrderNotes = OrderTestUtils.generateTestOrderNotes(
        totalNotes = 5,
        orderId = ORDER_ID
    )
    private val testOrderShipmentTrackings = OrderTestUtils.generateTestOrderShipmentTrackings(
        totalCount = 5,
        orderId = ORDER_ID,
        localSiteId = ORDER_SITE_ID,
    )
    private val orderShippingLabels = OrderTestUtils.generateShippingLabels(totalCount = 5)
    private val testOrderRefunds = OrderTestUtils.generateRefunds(1)
    private lateinit var viewModel: OrderDetailViewModel

    private val currentViewStateValue
        get() = viewModel.viewStateData.liveData.value

    private val orderWithParameters = OrderDetailViewState(
        orderInfo = orderInfo,
        toolbarTitle = resources.getString(string.orderdetail_orderstatus_ordernum, order.number),
        isShipmentTrackingAvailable = true,
        isCreateShippingLabelButtonVisible = false,
        isProductListVisible = true,
        isProductListMenuVisible = false,
        isRefreshing = false,
        isOrderDetailSkeletonShown = false,
    )

    private val getOrderSubscriptions: GetOrderSubscriptions = mock()

    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue = mock()
    private val mapperResources: ResourceProvider = mock<ResourceProvider>().apply {
        Mockito.lenient().`when`(getString(anyInt())).thenAnswer { it.arguments[0].toString() }
        Mockito.lenient().`when`(getString(anyInt(), any())).thenAnswer { it.arguments[0].toString() }
        Mockito.lenient().`when`(getString(anyInt(), any(), any())).thenAnswer { it.arguments[0].toString() }
        Mockito.lenient().`when`(getQuantityString(anyInt(), anyInt(), anyOrNull(), anyOrNull()))
            .thenAnswer { it.arguments[0].toString() }
    }
    private val mapperCurrencyFormatter: CurrencyFormatter = mock<CurrencyFormatter>().apply {
        Mockito.lenient().`when`(buildBigDecimalFormatter(any())).thenReturn { amount: BigDecimal ->
            amount.toPlainString()
        }
        Mockito.lenient().`when`(
            formatCurrency(any<BigDecimal>(), any<String>(), any<Boolean>())
        ).thenReturn("currency")
    }
    private val mapperDateFormatter: DateFormatter = mock<DateFormatter>().apply {
        Mockito.lenient().`when`(formatMediumDate(any())).thenReturn("medium")
        Mockito.lenient().`when`(formatMediumDate(any(), any())).thenReturn("medium")
        Mockito.lenient().`when`(formatTime(any<Date>())).thenReturn("time")
        Mockito.lenient().`when`(formatTime(any(), any())).thenReturn("time")
    }
    private val uiMapper = OrderDetailUiMapper(
        resourceProvider = mapperResources,
        currencyFormatter = mapperCurrencyFormatter,
        dateFormatter = mapperDateFormatter,
        paymentUiMapper = OrderDetailPaymentUiMapper(
            resourceProvider = mapperResources,
            dateFormatter = mapperDateFormatter,
            refundsLineBuilder = OrderDetailRefundsLineBuilder(mapperResources),
        ),
        timelineUiMapper = OrderDetailTimelineUiMapper(
            resourceProvider = mapperResources,
            dateFormatter = mapperDateFormatter,
            selectedSite = mock(),
        ),
    )
    private val productImageMap: ProductImageMap = mock()
    private val refreshShippingMethods: RefreshShippingMethods = mock()
    private val isStoreCurrencyMatch: IsStoreCurrencyMatch = mock()
    private val fetchMissingStateNames: FetchMissingStateNames = mock()

    private fun createViewModel() {
        createViewModel(newSavedState = savedState)
    }

    private fun createViewModel(newSavedState: SavedStateHandle) {
        viewModel = spy(
            OrderDetailViewModel(
                newSavedState,
                appPrefsWrapper,
                networkStatus,
                resources,
                orderDetailRepository,
                addonsRepository,
                selectedSite,
                paymentsFlowTracker,
                orderDetailTracker,
                getShippingLabelSupport,
                shippingLabelRepository,
                shippingEligibilityDataStore,
                getWooShippingShipments,
                getOrderSubscriptions,
                orderProductMapper,
                productDetailRepository,
                paymentReceiptHelper,
                analyticsTracker,
                refreshShippingMethods,
                isStoreCurrencyMatch,
                fetchMissingStateNames,
                getShippingMethodsWithOtherValue,
                uiMapper,
                productImageMap,
            )
        )
    }

    @Before
    fun setup() {
        doReturn(true).whenever(networkStatus).isConnected()

        val site = SiteModel().let {
            it.id = 1
            it.siteId = 1
            it.selfHostedSiteId = 1
            it.name = "https://www.testname.com"
            it
        }
        doReturn(site).whenever(selectedSite).getIfExists()
        doReturn(site).whenever(selectedSite).get()

        pluginsInfo.clear()

        createViewModel()

        clearInvocations(
            viewModel,
            selectedSite,
            orderDetailRepository,
            networkStatus,
            resources
        )

        mock<Context> {
            whenever(it.applicationContext).thenReturn(it)
            whenever(it.getSharedPreferences(any(), any())).thenReturn(preferences)
            AppPrefs.init(it)
        }
    }

    @Test
    fun `given product and shipping refunds, when loaded, then expose counts and grouped shipping`() = testBlocking {
        // GIVEN
        val refund = testOrderRefunds.single()
        val refunds = listOf(refund, refund.copy(id = 2))
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(refunds).whenever(orderDetailRepository).getOrderRefunds(any())

        // WHEN
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        // THEN
        val refundedItems = requireNotNull(requireNotNull(orderDetailContent()).refundedItems)
        assertThat(refundedItems.refundedProductsText).isEqualTo("2")
        assertThat(refundedItems.refundedShippingLines).containsExactly(
            OrderDetailRefundedShippingLineUi(
                methodTitle = refund.shippingLines.single().methodTitle,
                formattedAmount = "-26.0",
            )
        )
    }

    @Test
    fun `given shipping only refund, when loaded, then expose visible state without products`() = testBlocking {
        // GIVEN
        val refund = testOrderRefunds.single().copy(items = emptyList())
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(listOf(refund)).whenever(orderDetailRepository).getOrderRefunds(any())

        // WHEN
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        // THEN
        val refundedItems = requireNotNull(requireNotNull(orderDetailContent()).refundedItems)
        assertThat(refundedItems.refundedProductsText).isNull()
        assertThat(refundedItems.refundedShippingLines).containsExactly(
            OrderDetailRefundedShippingLineUi(
                methodTitle = refund.shippingLines.single().methodTitle,
                formattedAmount = "-${refund.shippingLines.single().total.toPlainString()}",
            )
        )
    }

    @Test
    fun `given no refunds, when loaded, then expose hidden refund state`() = testBlocking {
        // GIVEN
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())

        // WHEN
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        // THEN
        assertThat(requireNotNull(orderDetailContent()).refundedItems).isNull()
    }

    @Test
    fun `Displays the order detail view correctly`() = testBlocking {
        val nonRefundedOrder = order.copy(refundTotal = BigDecimal.ZERO)

        val expectedViewState = orderWithParameters.copy(
            orderInfo = orderInfo.copy(order = nonRefundedOrder)
        )

        doReturn(nonRefundedOrder).whenever(orderDetailRepository).getOrderById(any())

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())

        doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

        doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())

        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())

        var orderData: OrderDetailViewState? = null
        viewModel.viewStateData.observeForever { _, new -> orderData = new }

        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()

        assertThat(orderData).isEqualTo(expectedViewState)

        val content = requireNotNull(orderDetailContent())
        assertThat(content.timeline.groups.flatMap { it.entries }.map { it.content })
            .containsExactlyElementsOf(
                testOrderNotes.map { OrderDetailTimelineContentUi.Note(OrderDetailNoteType.Private, it.note) }
            )

        assertThat(content.shipmentTrackings?.items?.map { it.remoteTrackingId })
            .containsExactlyElementsOf(testOrderShipmentTrackings.map { it.remoteTrackingId })

        // product list should not be empty when shipping labels are not available and products are not refunded
        assertThat(content.products?.items).isNotEmpty
        assertThat(content.refundedItems).isNull()
        assertThat(content.legacyShippingLabels).isEmpty()
    }

    @Test
    fun `given receipt is available and order is paid, when view model started, then state with receipt is visible emitted`() =
        testBlocking {
            // GIVEN
            whenever(paymentReceiptHelper.isReceiptAvailable(any())).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(
                order.copy(
                    datePaid = Date()
                )
            )
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(true)
            whenever(orderDetailRepository.getOrderNotes(any())).thenReturn(testOrderNotes)
            whenever(orderDetailRepository.getOrderShipmentTrackings(any())).thenReturn(testOrderShipmentTrackings)
            whenever(orderDetailRepository.getOrderRefunds(any())).thenReturn(emptyList())
            whenever(orderDetailRepository.getOrderShippingLabels(any())).thenReturn(emptyList())

            // WHEN
            var detailViewState: OrderDetailViewState? = null
            viewModel.viewStateData.observeForever { _, new -> detailViewState = new }

            viewModel.start()

            // THEN
            assertThat(detailViewState!!.orderInfo!!.receiptButtonStatus).isEqualTo(
                OrderDetailViewState.ReceiptButtonStatus.Visible
            )
        }

    @Test
    fun `given receipt is available and order not paid, when view model started, then state with receipt is hidden emitted`() =
        testBlocking {
            // GIVEN
            whenever(paymentReceiptHelper.isReceiptAvailable(any())).thenReturn(true)
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(
                order.copy(
                    datePaid = null
                )
            )
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(true)
            whenever(orderDetailRepository.getOrderNotes(any())).thenReturn(testOrderNotes)
            whenever(orderDetailRepository.getOrderShipmentTrackings(any())).thenReturn(testOrderShipmentTrackings)
            whenever(orderDetailRepository.getOrderRefunds(any())).thenReturn(emptyList())
            whenever(orderDetailRepository.getOrderShippingLabels(any())).thenReturn(emptyList())

            // WHEN
            var detailViewState: OrderDetailViewState? = null
            viewModel.viewStateData.observeForever { _, new -> detailViewState = new }

            viewModel.start()

            // THEN
            assertThat(detailViewState!!.orderInfo!!.receiptButtonStatus).isEqualTo(
                OrderDetailViewState.ReceiptButtonStatus.Hidden
            )
        }

    @Test
    fun `given receipt is not available, when view model started, then state with receipt is hidden emitted`() =
        testBlocking {
            // GIVEN
            whenever(paymentReceiptHelper.isReceiptAvailable(any())).thenReturn(false)
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(true)
            whenever(orderDetailRepository.getOrderNotes(any())).thenReturn(testOrderNotes)
            whenever(orderDetailRepository.getOrderShipmentTrackings(any())).thenReturn(testOrderShipmentTrackings)
            whenever(orderDetailRepository.getOrderRefunds(any())).thenReturn(emptyList())
            whenever(orderDetailRepository.getOrderShippingLabels(any())).thenReturn(emptyList())

            // WHEN
            var detailViewState: OrderDetailViewState? = null
            viewModel.viewStateData.observeForever { _, new -> detailViewState = new }

            viewModel.start()

            // THEN
            assertThat(detailViewState!!.orderInfo!!.receiptButtonStatus).isEqualTo(
                OrderDetailViewState.ReceiptButtonStatus.Hidden
            )
        }

    @Test
    fun `given an order with no products, when the screen loads, then the order is not marked as virtual`() =
        testBlocking {
            val order = order.copy(items = emptyList())
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

            viewModel.start()

            assertThat(currentViewStateValue!!.orderInfo!!.isVirtualOrder).isFalse()
        }

    @Test
    fun `given state names were fetched, when the order is fetched, then the order is reloaded with them`() =
        testBlocking {
            val sichuan = AmbiguousLocation.Defined(Location(code = "CN24", name = "Sichuan / 四川", parentCode = "CN"))
            val china = Location(code = "CN", name = "China")
            val fetchedOrder = order.copy(
                customer = order.customer?.copy(
                    billingAddress = Address.EMPTY.copy(country = china, state = AmbiguousLocation.Raw("CN24"))
                )
            )
            val reloadedOrder = fetchedOrder.copy(
                customer = fetchedOrder.customer?.copy(
                    billingAddress = fetchedOrder.billingAddress.copy(state = sichuan)
                )
            )
            doReturn(null, reloadedOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(fetchedOrder).whenever(orderDetailRepository).fetchOrderById(any())
            whenever(
                fetchMissingStateNames(listOf(fetchedOrder.billingAddress, fetchedOrder.shippingAddress))
            ).thenReturn(true)

            viewModel.start()

            assertThat(currentViewStateValue!!.orderInfo!!.order!!.billingAddress.state).isEqualTo(sichuan)
        }

    @Test
    fun `given no state names were fetched, when the order is fetched, then the order is not reloaded`() =
        testBlocking {
            doReturn(null).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            whenever(fetchMissingStateNames(listOf(order.billingAddress, order.shippingAddress))).thenReturn(false)

            viewModel.start()

            verify(orderDetailRepository, times(1)).getOrderById(any())
        }

    @Test
    fun `given an order with only virtual products, when the screen loads, then the order is marked as virtual`() =
        testBlocking {
            val item = OrderTestUtils.generateTestOrder().items.first().copy(productId = 1)
            val virtualItems = listOf(item.copy(productId = 3), item.copy(productId = 4))
            val virtualOrder = order.copy(items = virtualItems)

            doReturn(true).whenever(orderDetailRepository).hasVirtualProductsOnly(listOf(3, 4))
            doReturn(virtualOrder).whenever(orderDetailRepository).getOrderById(any())

            doReturn(testOrderRefunds).whenever(orderDetailRepository).getOrderRefunds(any())

            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())

            viewModel.start()

            assertThat(currentViewStateValue!!.orderInfo!!.isVirtualOrder).isTrue()
        }

    @Test
    fun `given an order with virtual and physical products, when the screen loads, then the order is not marked as virtual`() =
        testBlocking {
            val item = OrderTestUtils.generateTestOrder().items.first().copy(productId = 1)
            val mixedItems = listOf(item, item.copy(productId = 2))
            val mixedOrder = order.copy(items = mixedItems)

            doReturn(false).whenever(orderDetailRepository).hasVirtualProductsOnly(listOf(1, 2))
            doReturn(mixedOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(mixedOrder).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

            viewModel.start()

            assertThat(currentViewStateValue!!.orderInfo!!.isVirtualOrder).isFalse()
        }

    @Test
    fun `don't fetch products if we have all products`() =
        testBlocking {
            val item = OrderTestUtils.generateTestOrder().items.first().copy(productId = 1)
            val items = listOf(item, item.copy(productId = 2))
            val ids = items.map { it.productId }

            val order = order.copy(items = items)
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(ids.size).whenever(orderDetailRepository).getProductCountForOrder(any())
            viewModel.start()

            verify(orderDetailRepository, never()).fetchProductsByRemoteIds(ids)
        }

    @Test
    fun `fetch products if there are some missing`() =
        testBlocking {
            val item = OrderTestUtils.generateTestOrder().items.first().copy(productId = 1)
            val items = listOf(item, item.copy(productId = 2))
            val ids = items.map { it.productId }

            val order = order.copy(items = items)
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(1).whenever(orderDetailRepository).getProductCountForOrder(ids)

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

            viewModel.start()

            verify(orderDetailRepository, atLeastOnce()).fetchProductsByRemoteIds(ids)
        }

    @Test
    fun `Do not display product list when all products are refunded`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

            doReturn(testOrderRefunds).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(testOrderRefunds).whenever(orderDetailRepository).getOrderRefunds(any())

            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

            var areProductsVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                areProductsVisible = new.isProductListVisible
            }

            backgroundScope.launch { viewModel.uiState.collect {} }
            viewModel.start()

            assertThat(areProductsVisible).isFalse
            assertThat(requireNotNull(orderDetailContent()).refundedItems).isNotNull
        }

    @Test
    fun `given the legacy shipping labels, when shipping labels are available, then show products menu`() =
        testBlocking {
            whenever(getShippingLabelSupport())
                .doReturn(ShippingLabelSupport.WCS_SUPPORTED)
            whenever(orderDetailRepository.getOrderShippingLabels(any()))
                .doReturn(OrderTestUtils.generateShippingLabels(2))
            whenever(orderDetailRepository.isOrderEligibleForSLCreation(any())).doReturn(true)

            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            backgroundScope.launch { viewModel.uiState.collect {} }

            var isProductListMenuVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new -> isProductListMenuVisible = new.isProductListMenuVisible }

            viewModel.start()

            assertThat(orderDetailContent()?.legacyShippingLabels).isNotEmpty
            assertThat(isProductListMenuVisible).isTrue
        }

    @Test
    fun `given the legacy shipping labels, when no shipping labels are available, then hide products menu`() =
        testBlocking {
            whenever(getShippingLabelSupport())
                .doReturn(ShippingLabelSupport.WCS_SUPPORTED)
            whenever(orderDetailRepository.isOrderEligibleForSLCreation(any())).doReturn(true)
            whenever(orderDetailRepository.getOrderShippingLabels(any())).doReturn(emptyList())

            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            backgroundScope.launch { viewModel.uiState.collect {} }

            var isProductListMenuVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new -> isProductListMenuVisible = new.isProductListMenuVisible }

            viewModel.start()

            assertThat(requireNotNull(orderDetailContent()).legacyShippingLabels).isEmpty()
            assertThat(isProductListMenuVisible).isFalse
        }

    @Test
    fun `Do not display shipment tracking when shipping labels are available`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())

            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

            doReturn(orderShippingLabels).whenever(orderDetailRepository).getOrderShippingLabels(any())

            var orderData: OrderDetailViewState? = null
            viewModel.viewStateData.observeForever { _, new -> orderData = new }
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            assertThat(orderDetailContent()?.legacyShippingLabels).isNotEmpty
            assertThat(orderData?.isShipmentTrackingAvailable).isFalse()
        }

    @Test
    fun `Do not display shipment tracking when order is eligible for in-person payments`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())

            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
            backgroundScope.launch { viewModel.uiState.collect {} }

            var isCreateShippingLabelButtonVisible: Boolean? = null
            var isProductListMenuVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
                isProductListMenuVisible = new.isProductListMenuVisible
            }

            viewModel.start()

            assertThat(requireNotNull(orderDetailContent()).legacyShippingLabels).isEmpty()
            assertThat(isCreateShippingLabelButtonVisible).isFalse
            assertThat(isProductListMenuVisible).isFalse
        }

    @Test
    fun `Display error message on fetch order error`() = testBlocking {
        whenever(orderDetailRepository.fetchOrderById(ORDER_ID)).thenReturn(null)
        whenever(orderDetailRepository.getOrderById(ORDER_ID)).thenReturn(null)
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())

        var snackbar: ShowSnackbar? = null
        viewModel.event.observeForever {
            if (it is ShowSnackbar) snackbar = it
        }

        viewModel.start()

        verify(orderDetailRepository, times(1)).fetchOrderById(ORDER_ID)
        verify(viewModel, never()).awaitOrder()

        assertThat(snackbar).isEqualTo(ShowSnackbar(string.order_error_fetch_generic))
    }

    @Test
    fun `Shows and hides order detail skeleton correctly`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(null).whenever(orderDetailRepository).getOrderById(any())

            val isSkeletonShown = ArrayList<Boolean>()
            viewModel.viewStateData.observeForever { old, new ->
                new.isOrderDetailSkeletonShown?.takeIfNotEqualTo(old?.isOrderDetailSkeletonShown) {
                    isSkeletonShown.add(it)
                }
            }

            viewModel.start()
            assertThat(isSkeletonShown).containsExactly(true, false)
        }

    @Test
    fun `Do not fetch order from api when not connected`() = testBlocking {
        doReturn(null).whenever(orderDetailRepository).getOrderById(any())
        doReturn(false).whenever(networkStatus).isConnected()

        var snackbar: ShowSnackbar? = null
        viewModel.event.observeForever {
            if (it is ShowSnackbar) snackbar = it
        }

        viewModel.start()

        verify(orderDetailRepository, times(1)).getOrderById(ORDER_ID)
        verify(orderDetailRepository, times(0)).fetchOrderById(any())

        assertThat(snackbar).isEqualTo(ShowSnackbar(string.offline_error))
    }

    @Test
    fun `Update order status and handle undo action`() = testBlocking {
        val newOrderStatus = OrderStatus(CoreOrderStatus.PROCESSING.value, CoreOrderStatus.PROCESSING.value)

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(orderStatus).doReturn(newOrderStatus).doReturn(orderStatus).whenever(orderDetailRepository)
            .getOrderStatus(any())

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())

        doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
        doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

        var snackbar: ShowUndoSnackbar? = null
        viewModel.event.observeForever {
            if (it is ShowUndoSnackbar) snackbar = it
        }

        val orderStatusList = ArrayList<OrderStatus>()
        viewModel.viewStateData.observeForever { old, new ->
            new.orderStatus?.takeIfNotEqualTo(old?.orderStatus) { orderStatusList.add(it) }
        }

        val statusChangeCaptor = argumentCaptor<String>()

        viewModel.start()

        val initialStatus = order.status.value
        val newStatus = CoreOrderStatus.PROCESSING.value

        viewModel.onOrderStatusChanged(OrderStatusUpdateSource.Dialog(initialStatus, newStatus))
        assertThat(snackbar?.message).isEqualTo(resources.getString(string.order_status_updated))

        // simulate undo click event
        snackbar?.undoAction?.onClick(mock())
        assertThat(snackbar?.message).isEqualTo(resources.getString(string.order_status_updated))

        verify(orderDetailRepository, times(2)).updateOrderStatus(eq(order.id), statusChangeCaptor.capture())

        assertThat(listOf(initialStatus) + statusChangeCaptor.allValues).containsExactly(
            initialStatus,
            newStatus,
            initialStatus
        )
    }

    @Test
    fun `Update order status when network connected`() = testBlocking {
        val newOrderStatus = OrderStatus(CoreOrderStatus.PROCESSING.value, CoreOrderStatus.PROCESSING.value)

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(orderStatus).doReturn(newOrderStatus).whenever(orderDetailRepository).getOrderStatus(any())

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())

        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())

        doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
        doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())

        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

        var newOrder: Order? = null
        viewModel.viewStateData.observeForever { old, new ->
            new.orderInfo?.takeIfNotEqualTo(old?.orderInfo) { newOrder = it.order }
        }

        viewModel.start()
        viewModel.onOrderStatusChanged(
            OrderStatusUpdateSource.Dialog(
                oldStatus = newOrder!!.status.value,
                newStatus = CoreOrderStatus.PROCESSING.value
            )
        )

        assertThat(newOrder?.status).isEqualTo(order.status)
    }

    @Test
    fun `refresh shipping tracking items when an item is added`() = testBlocking {
        val shipmentTracking = OrderShipmentTracking(
            trackingProvider = "testProvider",
            trackingNumber = "123456",
            dateShipped = DateUtils.getCurrentDateString()
        )

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())

        val addedShipmentTrackings = testOrderShipmentTrackings.toMutableList()
        addedShipmentTrackings.add(shipmentTracking)
        doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
        doReturn(testOrderShipmentTrackings).doReturn(addedShipmentTrackings)
            .whenever(orderDetailRepository).getOrderShipmentTrackings(any())

        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())
        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())

        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()
        viewModel.onNewShipmentTrackingAdded(shipmentTracking)

        // (1) when order is loaded (2) after order is fetched (3) after shipment tracking is added
        verify(orderDetailRepository, times(3)).getOrderShipmentTrackings(any())
        assertThat(orderDetailContent()?.shipmentTrackings?.items?.map { it.remoteTrackingId })
            .containsExactlyElementsOf(addedShipmentTrackings.map { it.remoteTrackingId })
    }

    @Test
    fun `given using legacy shipping labels plugin, when order is eligible, then show shipping label creation button`() =
        testBlocking {
            whenever(getShippingLabelSupport())
                .doReturn(ShippingLabelSupport.WCS_SUPPORTED)
            whenever(orderDetailRepository.getOrderShippingLabels(any()))
                .doReturn(OrderTestUtils.generateShippingLabels(2))
            whenever(orderDetailRepository.isOrderEligibleForSLCreation(any())).doReturn(true)

            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Product>()).whenever(orderDetailRepository).fetchProductsByRemoteIds(any())

            var isCreateShippingLabelButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
            }

            viewModel.start()

            assertThat(isCreateShippingLabelButtonVisible).isTrue()
            verify(orderDetailTracker).trackOrderEligibleForShippingLabelCreation(order.status.value, false)
        }

    @Test
    fun `given using new Woo Shipping plugin, when order is eligible, then show shipments section`() = testBlocking {
        val unpaidCashOrder = order.copy(datePaid = null, isCashPayment = true)
        val shipment = ShippingLabelSampleData.getShippingLabelUIModel()
        whenever(getShippingLabelSupport())
            .doReturn(ShippingLabelSupport.WC_SHIPPING_SUPPORTED)
        whenever(getWooShippingShipments.invoke(any()))
            .doReturn(listOf(shipment))
        whenever(shippingLabelRepository.getLabels(ORDER_ID)).doReturn(emptyList())
        whenever(shippingEligibilityDataStore.observeEligibility(any())).doReturn(flowOf(true))
        whenever(shippingLabelRepository.fetchShippingEligibility(selectedSite.get(), ORDER_ID))
            .doReturn(WooResult(EligibilityResponse(isEligible = true)))
        whenever(orderDetailRepository.getOrderById(any())).doReturn(unpaidCashOrder)
        whenever(orderDetailRepository.fetchOrderById(any())).doReturn(unpaidCashOrder)
        whenever(orderDetailRepository.fetchOrderNotes(ORDER_ID)).doReturn(true)

        var isCreateShippingLabelButtonVisible: Boolean? = null
        viewModel.viewStateData.observeForever { _, new ->
            isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
        }
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        assertThat(isCreateShippingLabelButtonVisible).isFalse()
        assertThat(requireNotNull(orderDetailContent()).wooShippingShipments.map { it.localId })
            .containsExactly(shipment.localId)
        verify(shippingLabelRepository).fetchShippingEligibility(selectedSite.get(), ORDER_ID)
        verify(getWooShippingShipments, times(2)).invoke(unpaidCashOrder)
        verify(getShippingLabelSupport).invoke()
        verify(orderDetailTracker).trackOrderEligibleForShippingLabelCreation(unpaidCashOrder.status.value, true)
    }

    @Test
    fun `given using new Woo Shipping plugin, when order is ineligible, then do not track eligibility`() =
        testBlocking {
            whenever(getShippingLabelSupport())
                .doReturn(ShippingLabelSupport.WC_SHIPPING_SUPPORTED)
            whenever(shippingEligibilityDataStore.observeEligibility(any())).doReturn(flowOf(false))
            whenever(shippingLabelRepository.fetchShippingEligibility(selectedSite.get(), ORDER_ID))
                .doReturn(WooResult(EligibilityResponse(isEligible = false)))
            whenever(orderDetailRepository.getOrderById(any())).doReturn(order)
            whenever(orderDetailRepository.fetchOrderById(any())).doReturn(order)
            whenever(orderDetailRepository.fetchOrderNotes(ORDER_ID)).doReturn(true)

            backgroundScope.launch { viewModel.uiState.collect {} }
            viewModel.start()

            assertThat(requireNotNull(orderDetailContent()).wooShippingShipments).isEmpty()
            verify(shippingEligibilityDataStore, times(2)).observeEligibility(ORDER_ID)
            verify(orderDetailTracker, never()).trackOrderEligibleForShippingLabelCreation(any(), any())
        }

    @Test
    fun `hide shipping label creation if wcs is older than supported version`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.NOT_SUPPORTED)
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Product>()).whenever(orderDetailRepository).fetchProductsByRemoteIds(any())

            var isCreateShippingLabelButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
            }

            viewModel.start()

            verify(orderDetailRepository, never()).fetchSLCreationEligibility(any())
            verify(orderDetailRepository, never()).isOrderEligibleForSLCreation(any())
            assertThat(isCreateShippingLabelButtonVisible).isFalse()
        }

    @Test
    fun `hide shipping label creation if the order is not eligible`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())

            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).fetchOrderShippingLabels(any(), any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Product>()).whenever(orderDetailRepository).fetchProductsByRemoteIds(any())

            var isCreateShippingLabelButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
            }

            viewModel.start()

            assertThat(isCreateShippingLabelButtonVisible).isFalse()
        }

    @Test
    fun `hide shipping label creation if wcs plugin is not installed`() =
        testBlocking {
            whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.NOT_SUPPORTED)
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(RequestResult.SUCCESS).whenever(orderDetailRepository).fetchOrderShipmentTrackingList(any())
            doReturn(emptyList<Refund>()).whenever(orderDetailRepository).fetchOrderRefunds(any())
            doReturn(emptyList<Product>()).whenever(orderDetailRepository).fetchProductsByRemoteIds(any())

            var isCreateShippingLabelButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isCreateShippingLabelButtonVisible = new.isCreateShippingLabelButtonVisible
            }

            viewModel.start()

            verify(orderDetailRepository, never()).fetchSLCreationEligibility(any())
            verify(orderDetailRepository, never()).isOrderEligibleForSLCreation(any())
            assertThat(isCreateShippingLabelButtonVisible).isFalse()
        }

    @Test
    fun `re-fetch order when payment flow completes`() = testBlocking {
        viewModel.start()
        val orderAfterPayment = order.copy(status = Order.Status.fromDataModel(CoreOrderStatus.COMPLETED)!!)
        doReturn(orderAfterPayment).whenever(orderDetailRepository).getOrderById(any())

        viewModel.onCardReaderPaymentCompleted()

        assertThat(viewModel.awaitOrder()).isEqualTo(orderAfterPayment)
    }

    @Test
    fun `show order status updated snackbar on updating status from dialog`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            var snackbar: ShowUndoSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowUndoSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(
                OrderStatusUpdateSource.Dialog(
                    oldStatus = order.status.value,
                    newStatus = CoreOrderStatus.PROCESSING.value
                )
            )

            assertThat(snackbar?.message).isEqualTo(resources.getString(string.order_status_updated))
        }

    @Test
    fun `show order status updated snackbar on updating status to completed from dialog`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            var snackbar: ShowUndoSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowUndoSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(
                OrderStatusUpdateSource.Dialog(
                    oldStatus = order.status.value,
                    newStatus = CoreOrderStatus.COMPLETED.value
                )
            )

            assertThat(snackbar?.message).isEqualTo(resources.getString(string.order_status_updated))
        }

    @Test
    fun `show order completed snackbar on updating status to completed from fulfill screen`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            var snackbar: ShowUndoSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowUndoSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(OrderStatusUpdateSource.FullFillScreen(order.status.value))

            assertThat(snackbar?.message).isEqualTo(resources.getString(string.order_fulfill_completed))
        }

    @Test
    fun `show error changing order snackbar if updating status failed`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(orderDetailRepository.updateOrderStatus(any(), any()))
                .thenReturn(
                    flow {
                        val event = OnOrderChanged(orderError = OrderError())
                        emit(UpdateOrderResult.RemoteUpdateResult(event))
                    }
                )
            var snackbar: ShowSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(OrderStatusUpdateSource.FullFillScreen(order.status.value))

            assertThat(snackbar?.message).isEqualTo(string.order_error_update_general)
        }

    @Test
    fun `do not show error changing order snackbar if updating status failed because of cancellation`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(ContinuationWrapper.ContinuationResult.Cancellation<Boolean>(CancellationException())).whenever(
                orderDetailRepository
            ).updateOrderStatus(any(), any())
            var snackbar: ShowSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(OrderStatusUpdateSource.FullFillScreen(order.status.value))

            assertThat(snackbar?.message).isNull()
        }

    @Test
    fun `do not show error changing order snackbar if updating status did not fail`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(ContinuationWrapper.ContinuationResult.Success(true)).whenever(orderDetailRepository)
                .updateOrderStatus(any(), any())
            var snackbar: ShowSnackbar? = null
            viewModel.event.observeForever {
                if (it is ShowSnackbar) snackbar = it
            }

            viewModel.start()
            viewModel.onOrderStatusChanged(OrderStatusUpdateSource.FullFillScreen(order.status.value))

            assertThat(snackbar?.message).isNull()
        }

    @Test
    fun `given receipt url available, when user taps on see receipt, then preview receipt screen shown`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())

            viewModel.start()

            viewModel.onSeeReceiptClicked()

            assertThat(viewModel.event.value).isInstanceOf(PreviewReceipt::class.java)
        }

    @Test
    fun `when user taps on see receipt, then receipt view event is tracked`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())

            viewModel.start()

            viewModel.onSeeReceiptClicked()

            verify(orderDetailTracker).trackReceiptViewTapped(order.id, order.status)
        }

    @Test
    fun `given receipt request returns error, when user taps on see receipt, then snackbar event emitted`() =
        testBlocking {
            // GIVEN
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)

            val errorMessage = "error"
            whenever(paymentReceiptHelper.getReceiptUrl(order.id)).thenReturn(Result.failure(Exception(errorMessage)))

            // WHEN
            viewModel.start()

            viewModel.onSeeReceiptClicked()

            // THEN
            assertThat((viewModel.event.value as ShowSnackbar).message).isEqualTo(string.receipt_fetching_error)
            verify(paymentsFlowTracker).trackReceiptUrlFetchingFails(
                errorDescription = errorMessage
            )
        }

    @Test
    fun `given receipt request returns success, when user taps on see receipt, then PreviewReceipt event emitted`() =
        testBlocking {
            // GIVEN
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)
            val receiptUrl = "https://example.com"
            whenever(paymentReceiptHelper.getReceiptUrl(order.id)).thenReturn(Result.success(receiptUrl))

            // WHEN
            viewModel.start()

            viewModel.onSeeReceiptClicked()

            // THEN
            assertThat((viewModel.event.value as PreviewReceipt).orderId).isEqualTo(order.id)
            assertThat((viewModel.event.value as PreviewReceipt).receiptUrl).isEqualTo(receiptUrl)
            assertThat((viewModel.event.value as PreviewReceipt).billingEmail).isEqualTo(order.billingAddress.email)
        }

    @Test
    fun `when onSeeReceiptClicked clicked, then loading receipt status emitted`() =
        testBlocking {
            // GIVEN
            whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
            whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)
            val receiptUrl = "https://example.com"
            whenever(paymentReceiptHelper.getReceiptUrl(order.id)).thenReturn(Result.success(receiptUrl))

            // WHEN
            viewModel.start()

            val states = viewModel.viewStateData.liveData.captureValues()

            viewModel.onSeeReceiptClicked()

            // THEN
            assertThat((states.last()).orderInfo!!.receiptButtonStatus).isEqualTo(
                OrderDetailViewState.ReceiptButtonStatus.Visible
            )
            assertThat((states[states.size - 2]).orderInfo!!.receiptButtonStatus).isEqualTo(
                OrderDetailViewState.ReceiptButtonStatus.Loading
            )
        }

    @Test
    fun `given order is paid, when status is processing order complete button should be visible`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.PROCESSING)
            val orderStub = order.copy(datePaid = Date(), status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isTrue
        }

    @Test
    fun `given order is paid, when status is on hold order complete button should be visible`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.ON_HOLD)
            val orderStub = order.copy(datePaid = Date(), status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isTrue
        }

    @Test
    fun `when order is not paid, order complete button should be hidden`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.PROCESSING)
            val orderStub = order.copy(datePaid = null, status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())
            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse
        }

    @Test
    fun `when order status complete, then hide mark order complete button`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.COMPLETED)
            val orderStub = order.copy(datePaid = Date(), status = orderStatusStub!!)

            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())
            doReturn(orderStatus.copy(statusKey = CoreOrderStatus.COMPLETED.value)).whenever(
                orderDetailRepository
            ).getOrderStatus(any())
            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse()
        }

    @Test
    fun `given order is not paid, when status is on hold, order complete button should be hidden`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.ON_HOLD)
            val orderStub = order.copy(datePaid = null, status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse()
        }

    @Test
    fun `given order is not paid, when status is on failed, order complete button should be hidden`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.FAILED)
            val orderStub = order.copy(datePaid = null, status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse()
        }

    @Test
    fun `given order is not paid, when status is cacelled, order complete button should be hidden`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.CANCELLED)
            val orderStub = order.copy(datePaid = null, status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse()
        }

    @Test
    fun `given order is not paid, when status is pending, order complete button should be hidden`() =
        testBlocking {
            // Given
            val orderStatusStub = Order.Status.fromDataModel(CoreOrderStatus.PENDING)
            val orderStub = order.copy(datePaid = null, status = orderStatusStub!!)

            doReturn(orderStatus).whenever(orderDetailRepository).getOrderStatus(any())
            doReturn(orderStub).whenever(orderDetailRepository).getOrderById(any())

            var isMarkOrderCompleteButtonVisible: Boolean? = null
            viewModel.viewStateData.observeForever { _, new ->
                isMarkOrderCompleteButtonVisible = new.isMarkOrderCompleteButtonVisible
            }

            // When
            viewModel.start()

            // Then
            assertThat(isMarkOrderCompleteButtonVisible).isFalse()
        }

    @Test
    fun `when user presses collect payment button, then start card reader payment flow`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            viewModel.onCollectPaymentClicked()

            // Then
            assertThat(viewModel.event.value).isInstanceOf(OrderNavigationTarget.StartPaymentFlow::class.java)
            assertThat((viewModel.event.value as OrderNavigationTarget.StartPaymentFlow).orderReceivedAt).isNull()
        }

    @Test
    fun `given opened from order form, when view model starts payment flow, then received time is passed`() =
        testBlocking {
            createViewModel(
                OrderDetailFragmentArgs(
                    orderId = ORDER_ID,
                    startPaymentFlow = true,
                    orderReceivedAt = 5_000L,
                ).toSavedStateHandle()
            )

            assertThat((viewModel.event.value as OrderNavigationTarget.StartPaymentFlow).orderReceivedAt)
                .isEqualTo(5_000L)
        }

    @Test
    fun `when user presses collect payment button, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            viewModel.start()

            // When
            viewModel.onCollectPaymentClicked()

            // Then
            verify(paymentsFlowTracker).trackCollectPaymentTapped(any())
        }

    @Test
    fun `when user refreshes order, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            viewModel.start()

            // When
            viewModel.onRefreshRequested()

            // Then
            verify(orderDetailTracker).trackOrderDetailPulledToRefresh()
        }

    @Test
    fun `when user adds a new shipment, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            viewModel.onNewShipmentTrackingAdded(testOrderShipmentTrackings[0])

            // Then
            verify(orderDetailTracker).trackAddOrderTrackingTapped(
                order.id,
                order.status,
                testOrderShipmentTrackings[0].trackingProvider
            )
        }

    @Test
    fun `when order status is changed, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            val updateSource = OrderStatusUpdateSource.Dialog(
                oldStatus = order.status.value,
                newStatus = CoreOrderStatus.PROCESSING.value
            )
            viewModel.start()

            // When
            viewModel.onOrderStatusChanged(updateSource)

            // Then
            verify(orderDetailTracker).trackOrderStatusChanged(
                order.id,
                order.status.value,
                updateSource.newStatus
            )
        }

    @Test
    fun `when user taps a create shipping label button, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            viewModel.onCreateShippingLabelButtonTapped()

            // Then
            verify(orderDetailTracker).trackShippingLabelTapped()
        }

    @Test
    fun `when user taps a mark order complete button, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            viewModel.onMarkOrderCompleteButtonTapped()

            // Then
            verify(orderDetailTracker).trackMarkOrderAsCompleteTapped()
        }

    @Test
    fun `when user taps a view order addon button, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            viewModel.onViewOrderedAddonButtonTapped(order.items[0].itemId)

            // Then
            verify(orderDetailTracker).trackViewAddonsTapped()
        }

    @Test
    fun `when user taps add order note button, then event is tracked and add note screen opens`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()

            // When
            val event = viewModel.event.runAndCaptureValues {
                viewModel.onAddOrderNoteClicked()
            }.last()

            // Then
            verify(orderDetailTracker).trackAddOrderNoteTapped()
            assertThat(event).isEqualTo(AddOrderNote(orderId = order.id, orderNumber = order.number))
        }

    @Test
    fun `when user taps order edit button, then event tracked`() =
        testBlocking {
            // Given
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(isStoreCurrencyMatch.invoke(any())).thenReturn(
                CurrencyMatchResult(isMatch = true, storeCurrency = "USD")
            )
            viewModel.start()

            // When
            viewModel.onEditClicked()

            // Then
            verify(orderDetailTracker).trackEditButtonTapped(
                order.feesLines.size,
                order.shippingLines.size
            )
        }

    @Test
    fun `wait until all ongoing fetch request complete before fetching data again`() =
        testBlocking {
            // Given a work delay of 1s
            val mockWorkingDelay = 1_000L
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            whenever(orderDetailRepository.fetchOrderById(any())).doSuspendableAnswer {
                delay(mockWorkingDelay)
                order
            }
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(true).whenever(addonsRepository).containsAddonsFrom(any())

            // When a fetch request is submitted while a fetch request is in progress
            viewModel.run {
                start()
                onRefreshRequested()
            }

            // Then verify data is fetched only once
            verify(orderDetailRepository, times(1)).fetchOrderById(any())
            verify(orderDetailRepository, times(1)).fetchOrderNotes(any())

            // Given the fetch request is completed
            advanceTimeBy(mockWorkingDelay + 1L)

            // When another fetch request is submitted
            viewModel.onRefreshRequested()

            // Then data is fetched again
            verify(orderDetailRepository, times(2)).fetchOrderById(any())
            verify(orderDetailRepository, times(2)).fetchOrderNotes(any())
        }

    @Test
    fun `when service plugin is installed and active, then fetch plugin data`() = testBlocking {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WCS_SUPPORTED)
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository).fetchOrderShippingLabels(any(), any())
    }

    @Test
    fun `when service plugin is NOT active, then DON'T fetch plugin data`() = testBlocking {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.NOT_SUPPORTED)
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository, never()).fetchOrderShippingLabels(any(), any())
    }

    @Test
    fun `when service plugin is NOT installed, then DON'T fetch plugin data`() = testBlocking {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.NOT_SUPPORTED)
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository, never()).fetchOrderShippingLabels(any(), any())
    }

    @Test
    fun `when shipment tracking plugin is installed and active, then fetch plugin data`() = testBlocking {
        val shipmentTracking = WooCommerceStore.WooPlugin.WOO_SHIPMENT_TRACKING.pluginName
        pluginsInfo[shipmentTracking] = WooPlugin(
            isInstalled = true,
            isActive = true,
            version = "1.0.0"
        )
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository).fetchOrderShipmentTrackingList(any())
    }

    @Test
    fun `when shipment tracking plugin is NOT active, then DON'T fetch plugin data`() = testBlocking {
        val shipmentTracking = WooCommerceStore.WooPlugin.WOO_SHIPMENT_TRACKING.pluginName
        pluginsInfo[shipmentTracking] = WooPlugin(
            isInstalled = true,
            isActive = false,
            version = "1.0.0"
        )
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository, never()).fetchOrderShipmentTrackingList(any())
    }

    @Test
    fun `when shipment tracking plugin is NOT installed, then DON'T fetch plugin data`() = testBlocking {
        val shipmentTracking = WooCommerceStore.WooPlugin.WOO_SHIPMENT_TRACKING.pluginName
        pluginsInfo[shipmentTracking] = WooPlugin(
            isInstalled = false,
            isActive = false,
            version = null
        )
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailRepository, never()).fetchOrderShipmentTrackingList(any())
    }

    @Test
    fun `given all order data is fetched, when the screen starts and refreshes, then order detail waiting time is tracked once`() =
        testBlocking {
            // GIVEN
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())

            // WHEN
            viewModel.start()
            viewModel.onRefreshRequested()

            // THEN
            verify(analyticsTracker, times(1)).track(
                eq(AnalyticsEvent.ORDER_DETAIL_WAITING_TIME_LOADED),
                argThat<Map<String, *>> { get(AnalyticsTracker.KEY_WAITING_TIME) is Double }
            )
        }

    @Test
    fun `given order notes never finish fetching, when the screen starts, then order detail waiting time is not tracked`() =
        testBlocking {
            // GIVEN
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            whenever(orderDetailRepository.fetchOrderNotes(any())).doSuspendableAnswer {
                CompletableDeferred<Boolean>().await()
            }

            // WHEN
            viewModel.start()

            // THEN
            verify(analyticsTracker, never()).track(eq(AnalyticsEvent.ORDER_DETAIL_WAITING_TIME_LOADED), any())
        }

    @Test
    fun `given the screen is stopped before all order data is fetched, when the data finishes fetching, then order detail waiting time is not tracked`() =
        testBlocking {
            // GIVEN
            val orderNotesFetch = CompletableDeferred<Boolean>()
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            whenever(orderDetailRepository.fetchOrderNotes(any())).doSuspendableAnswer { orderNotesFetch.await() }
            viewModel.start()
            viewModel.onScreenStopped()

            // WHEN
            orderNotesFetch.complete(true)

            // THEN
            verify(analyticsTracker, never()).track(eq(AnalyticsEvent.ORDER_DETAIL_WAITING_TIME_LOADED), any())
        }

    @Test
    fun `when there is no info about the plugins, then optimistically fetch plugin data`() = testBlocking {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WCS_SUPPORTED)
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())

        viewModel.start()

        verify(orderDetailRepository, times(1)).fetchOrderShippingLabels(any(), any())
        verify(orderDetailRepository, times(1)).fetchOrderShipmentTrackingList(any())
    }

    @Test
    fun `when subscriptions plugin is installed and active, then fetch plugin data`() = testBlocking {
        val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
        pluginsInfo[subscriptions] = WooPlugin(
            isInstalled = true,
            isActive = true,
            version = "1.0.0"
        )
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(emptyList<Subscription>()).whenever(getOrderSubscriptions).invoke(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(getOrderSubscriptions).invoke(any())
    }

    @Test
    fun `when subscriptions plugin is NOT active, then DON'T fetch plugin data`() = testBlocking {
        val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
        pluginsInfo[subscriptions] = WooPlugin(
            isInstalled = true,
            isActive = false,
            version = "1.0.0"
        )
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(getOrderSubscriptions, never()).invoke(any())
    }

    @Test
    fun `when subscriptions fetched is NOT empty, then track subscription shown event`() = testBlocking {
        val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
        pluginsInfo[subscriptions] = WooPlugin(
            isInstalled = true,
            isActive = true,
            version = "1.0.0"
        )
        val subscription: Subscription = mock()
        val result = listOf(subscription)

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(result).whenever(getOrderSubscriptions).invoke(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker).trackOrderDetailsSubscriptionsShown()
    }

    @Test
    fun `when subscriptions fetched is empty, then DON'T track subscription shown event`() = testBlocking {
        val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
        pluginsInfo[subscriptions] = WooPlugin(
            isInstalled = true,
            isActive = true,
            version = "1.0.0"
        )
        val result = emptyList<Subscription>()

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(result).whenever(getOrderSubscriptions).invoke(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker, never()).trackOrderDetailsSubscriptionsShown()
    }

    @Test
    fun `when subscriptions fetched is null, then DON'T track subscription shown event`() = testBlocking {
        val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
        pluginsInfo[subscriptions] = WooPlugin(
            isInstalled = true,
            isActive = true,
            version = "1.0.0"
        )
        val result = null

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(result).whenever(getOrderSubscriptions).invoke(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker, never()).trackOrderDetailsSubscriptionsShown()
    }

    @Test
    fun `given order has gift cards, when order opened, then track gift cards shown event`() = testBlocking {
        val orderWithGiftCard = order.copy(
            giftCards = listOf(GiftCardSummary(id = 1, code = "ABCD-1234", used = BigDecimal.TEN))
        )
        doReturn(orderWithGiftCard).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker).trackOrderDetailsGiftCardShown()
    }

    @Test
    fun `given order has no gift cards, when order opened, then DON'T track gift cards shown event`() = testBlocking {
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker, never()).trackOrderDetailsGiftCardShown()
    }

    @Test
    fun `when the order is opened then track order loaded with right types and add-ons`() = testBlocking {
        val items = OrderTestUtils.generateTestOrderItems(count = 2)
        val testOrder = order.copy(items = items)
        val types = "simple, bundle"
        val hasAddons = true
        doReturn(testOrder).whenever(orderDetailRepository).getOrderById(any())
        doReturn(types).whenever(orderDetailRepository).getUniqueProductTypes(any())
        doReturn(hasAddons).whenever(addonsRepository).containsAddonsFrom(any())
        doReturn(testOrder).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker).trackProductsLoaded(
            order.id,
            types,
            hasAddons
        )
    }

    @Test
    fun `when the order is opened then track order loaded with right types and add-ons 2`() = testBlocking {
        val items = OrderTestUtils.generateTestOrderItems(count = 2)
        val testOrder = order.copy(items = items)
        val types = "simple, variable"
        val hasAddons = false
        doReturn(testOrder).whenever(orderDetailRepository).getOrderById(any())
        doReturn(types).whenever(orderDetailRepository).getUniqueProductTypes(any())
        doReturn(hasAddons).whenever(addonsRepository).containsAddonsFrom(any())
        doReturn(testOrder).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()

        viewModel.start()

        verify(orderDetailTracker).trackProductsLoaded(
            order.id,
            types,
            hasAddons
        )
    }

    @Test
    fun `given order ids passed, when ViewModel starts, then previous order navigations is not enabled`() =
        testBlocking {
            val newSavedState = OrderDetailFragmentArgs(
                orderId = ORDER_ID,
                allOrderIds = arrayOf(ORDER_ID, 2).toLongArray()
            ).toSavedStateHandle()

            createViewModel(newSavedState)

            viewModel.start()

            // Then
            assertThat(viewModel.previousOrderNavigationIsEnabled()).isFalse
        }

    @Test
    fun `when the order is the last one then it disables navigation to next order`() = testBlocking {
        val newSavedState = OrderDetailFragmentArgs(
            orderId = ORDER_ID,
            allOrderIds = arrayOf(2, ORDER_ID).toLongArray()
        ).toSavedStateHandle()

        createViewModel(newSavedState)

        viewModel.start()

        // Then
        assertThat(viewModel.nextOrderNavigationIsEnabled()).isFalse
    }

    @Test
    fun `when the order is in the middle then it enables navigation to previous and next order`() = testBlocking {
        val newSavedState = OrderDetailFragmentArgs(
            orderId = ORDER_ID,
            allOrderIds = arrayOf(2, ORDER_ID, 3).toLongArray()
        ).toSavedStateHandle()

        createViewModel(newSavedState)

        viewModel.start()

        assertThat(viewModel.previousOrderNavigationIsEnabled()).isTrue
        assertThat(viewModel.nextOrderNavigationIsEnabled()).isTrue
    }

    @Test
    fun `when the order is not in the list then it disables order navigation`() = testBlocking {
        val newSavedState = OrderDetailFragmentArgs(
            orderId = ORDER_ID,
            allOrderIds = arrayOf(2L, 3L).toLongArray()
        ).toSavedStateHandle()

        createViewModel(newSavedState)

        viewModel.start()

        assertThat(viewModel.orderNavigationIsEnabled()).isFalse
    }

    @Test
    fun `when there is only one order then it disables order navigation`() = testBlocking {
        val newSavedState = OrderDetailFragmentArgs(
            orderId = ORDER_ID,
            allOrderIds = arrayOf(ORDER_ID).toLongArray()
        ).toSavedStateHandle()

        createViewModel(newSavedState)

        viewModel.start()

        assertThat(viewModel.orderNavigationIsEnabled()).isFalse
    }

    @Test
    fun `when order attribution is loaded, then update state`() = testBlocking {
        val attribution = OrderAttributionInfo(
            sourceType = "referral",
            source = "Woo.com"
        )
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.getOrderAttributionInfo(ORDER_ID)).thenReturn(attribution)

        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        val attributionState = requireNotNull(requireNotNull(orderDetailContent()).attribution)

        assertThat(attributionState.sourceType).isEqualTo(attribution.sourceType)
        assertThat(attributionState.source).isEqualTo(attribution.source)
    }

    @Test
    fun `when additional checkout fields are loaded, then update state`() = testBlocking {
        val fields = AdditionalCheckoutFields(
            billing = emptyList(),
            shipping = emptyList(),
            other = listOf(
                AdditionalCheckoutField("Gift message", "Happy birthday")
            )
        )
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.getAdditionalCheckoutFields(ORDER_ID)).thenReturn(fields)

        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()

        assertThat(requireNotNull(orderDetailContent()).otherAdditionalCheckoutFields)
            .containsExactlyElementsOf(fields.other)
    }

    @Test
    fun `given fields were loaded, when refresh returns no fields, then billing fields are cleared`() = testBlocking {
        val fields = AdditionalCheckoutFields(
            billing = listOf(AdditionalCheckoutField("VAT number", "PL123")),
            shipping = emptyList(),
            other = emptyList()
        )
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(true)
        whenever(orderDetailRepository.getAdditionalCheckoutFields(ORDER_ID)).thenReturn(fields)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.start()
        assertThat(requireNotNull(orderDetailContent()).customer.billingCheckoutFields)
            .containsExactlyElementsOf(fields.billing)

        whenever(orderDetailRepository.getAdditionalCheckoutFields(ORDER_ID)).thenReturn(null)
        viewModel.onRefreshRequested()

        assertThat(requireNotNull(orderDetailContent()).customer.billingCheckoutFields).isEmpty()
    }

    @Test
    fun `when trash button is clicked, then show an alert`() = testBlocking {
        createViewModel()

        val event = viewModel.event.runAndCaptureValues {
            viewModel.onTrashOrderClicked()
        }.last()

        assertThat(event).isInstanceOf(MultiLiveEvent.Event.ShowDialog::class.java)
    }

    @Test
    fun `when trash is confirmed, then communicate event to the parent fragment`() = testBlocking {
        createViewModel()

        val dialogEvent = viewModel.event.runAndCaptureValues {
            viewModel.onTrashOrderClicked()
        }.last() as MultiLiveEvent.Event.ShowDialog
        val event = viewModel.event.runAndCaptureValues {
            dialogEvent.positiveBtnAction?.onClick(mock(), 0)
        }.last()

        assertThat(event).isEqualTo(OrderDetailViewModel.TrashOrder(ORDER_ID))
        verify(analyticsTracker).track(AnalyticsEvent.ORDER_DETAIL_TRASH_TAPPED)
    }

    @Test
    fun `given order has gift cards, when issue refund clicked, then show dialog and don't open refund flow`() =
        testBlocking {
            // GIVEN
            val orderWithGiftCard = order.copy(
                giftCards = listOf(GiftCardSummary(id = 1, code = "ABCD-1234", used = BigDecimal.TEN))
            )
            doReturn(orderWithGiftCard).whenever(orderDetailRepository).getOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            createViewModel()
            viewModel.start()

            // WHEN
            val event = viewModel.event.runAndCaptureValues {
                viewModel.onIssueOrderRefundClicked()
            }.last()

            // THEN
            assertThat(event).isInstanceOf(MultiLiveEvent.Event.ShowDialog::class.java)
            assertThat((event as MultiLiveEvent.Event.ShowDialog).messageId)
                .isEqualTo(string.order_refunds_gift_card_unsupported_message)
        }

    @Test
    fun `given order has no gift cards, when issue refund clicked, then open refund flow`() =
        testBlocking {
            // GIVEN
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            createViewModel()
            viewModel.start()

            // WHEN
            val event = viewModel.event.runAndCaptureValues {
                viewModel.onIssueOrderRefundClicked()
            }.last()

            // THEN
            assertThat(event).isInstanceOf(IssueOrderRefund::class.java)
        }

    @Test
    fun `when we can get shipping titles from the cached shipping methods then refresh is NOT call`() =
        testBlocking {
            // Given
            val shippingMethod = ShippingMethod(id = "free_shipping", title = "Free Shipping")
            val orderShippingLines = listOf(
                Order.ShippingLine(
                    itemId = 1L,
                    methodTitle = "Free",
                    methodId = shippingMethod.id,
                    total = BigDecimal.ZERO,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
                Order.ShippingLine(
                    itemId = 2L,
                    methodTitle = "Another shipping",
                    methodId = "",
                    total = BigDecimal.TEN,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
            )
            val testOrder = order.copy(shippingLines = orderShippingLines)
            val shippingMethods = listOf(shippingMethod)

            doReturn(testOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(testOrder).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(flowOf(shippingMethods)).whenever(getShippingMethodsWithOtherValue).invoke()

            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            // When
            viewModel.start()

            // Then
            val shippingLines = requireNotNull(orderDetailContent()).shippingLines
            assertThat(shippingLines).hasSize(testOrder.shippingLines.size)

            assertThat(shippingLines.map { it.methodName }).contains(shippingMethod.title)
            verify(refreshShippingMethods, never()).invoke()
        }

    @Test
    fun `when we can't get shipping titles from the cached shipping methods then refresh is call`() =
        testBlocking {
            // Given
            val orderShippingLines = listOf(
                Order.ShippingLine(
                    itemId = 1L,
                    methodTitle = "Free",
                    methodId = "free_shipping",
                    total = BigDecimal.ZERO,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
                Order.ShippingLine(
                    itemId = 2L,
                    methodTitle = "Another shipping",
                    methodId = "",
                    total = BigDecimal.TEN,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
            )
            val testOrder = order.copy(shippingLines = orderShippingLines)
            val shippingMethods = emptyList<ShippingMethod>()

            doReturn(testOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(testOrder).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(flowOf(shippingMethods)).whenever(getShippingMethodsWithOtherValue).invoke()

            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            // When
            viewModel.start()

            // Then
            val shippingLines = requireNotNull(orderDetailContent()).shippingLines
            assertThat(shippingLines).hasSize(testOrder.shippingLines.size)

            verify(refreshShippingMethods).invoke()
        }

    @Test
    fun `when we can't get shipping titles from the cached shipping methods then refresh is called one time`() =
        testBlocking {
            // Given
            val orderShippingLines = listOf(
                Order.ShippingLine(
                    itemId = 1L,
                    methodTitle = "Free",
                    methodId = "free_shipping",
                    total = BigDecimal.ZERO,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
                Order.ShippingLine(
                    itemId = 2L,
                    methodTitle = "Another shipping",
                    methodId = "",
                    total = BigDecimal.TEN,
                    totalTax = BigDecimal.ZERO,
                    taxes = emptyList()
                ),
            )
            val testOrder = order.copy(shippingLines = orderShippingLines)
            val shippingMethods = emptyList<ShippingMethod>()

            doReturn(testOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(testOrder).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(flowOf(shippingMethods, shippingMethods)).whenever(getShippingMethodsWithOtherValue).invoke()

            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            // When
            viewModel.start()

            // Then
            val shippingLines = requireNotNull(orderDetailContent()).shippingLines
            assertThat(shippingLines).hasSize(testOrder.shippingLines.size)

            verify(refreshShippingMethods).invoke()
        }

    @Test
    fun `when the order contains shipping lines then track the event`() = testBlocking {
        val shippingLines = listOf(
            Order.ShippingLine(
                methodId = "other",
                methodTitle = "Other",
                total = BigDecimal.TEN
            ),
            Order.ShippingLine(
                methodId = "free_shipping",
                methodTitle = "Free",
                total = BigDecimal.ZERO
            )
        )
        val order = order.copy(shippingLines = shippingLines)

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(flowOf(emptyList<ShippingMethod>())).whenever(getShippingMethodsWithOtherValue).invoke()

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
        doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())
        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())
        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())

        createViewModel()
        viewModel.start()

        verify(analyticsTracker).track(
            AnalyticsEvent.ORDER_DETAILS_SHIPPING_METHODS_SHOWN,
            mapOf(AnalyticsTracker.KEY_SHIPPING_LINES_COUNT to shippingLines.size)
        )
    }

    @Test
    fun `when the order DOESN'T contains shipping lines then DON'T track the event`() = testBlocking {
        val shippingLines = emptyList<Order.ShippingLine>()
        val order = order.copy(shippingLines = shippingLines)

        doReturn(order).whenever(orderDetailRepository).getOrderById(any())

        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        doReturn(testOrderNotes).whenever(orderDetailRepository).getOrderNotes(any())
        doReturn(testOrderShipmentTrackings).whenever(orderDetailRepository).getOrderShipmentTrackings(any())
        doReturn(emptyList<Refund>()).whenever(orderDetailRepository).getOrderRefunds(any())
        doReturn(emptyList<ShippingLabel>()).whenever(orderDetailRepository).getOrderShippingLabels(any())

        createViewModel()
        viewModel.start()

        verify(analyticsTracker, never()).track(
            AnalyticsEvent.ORDER_DETAILS_SHIPPING_METHODS_SHOWN,
            mapOf(AnalyticsTracker.KEY_SHIPPING_LINES_COUNT to shippingLines.size)
        )
    }

    @Test
    fun `when woo shipping is installed, then navigate to the new shipping flow`() = testBlocking {
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WC_SHIPPING_SUPPORTED)

        createViewModel()

        viewModel.start()
        viewModel.onCreateShippingLabelButtonTapped()

        assertThat(viewModel.event.value).isInstanceOf(StartWooShippingLabelCreationFlow::class.java)
    }

    @Test
    fun `when woo shipping and tax is installed, then navigate to the legacy shipping flow`() = testBlocking {
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WCS_SUPPORTED)

        createViewModel()

        viewModel.start()
        viewModel.onCreateShippingLabelButtonTapped()

        assertThat(viewModel.event.value).isInstanceOf(OrderNavigationTarget.StartShippingLabelCreationFlow::class.java)
    }

    @Test
    fun `given order and store currency mismatch, when edit clicked, then track proper event`() = testBlocking {
        // Given
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)
        whenever(isStoreCurrencyMatch.invoke(any())).thenReturn(
            CurrencyMatchResult(isMatch = false, storeCurrency = "USD")
        )
        viewModel.start()

        // When
        viewModel.onEditClicked()

        verify(orderDetailTracker).trackOrderAndStoreCurrencyMismatchWhenEditButtonTapped()
    }

    @Test
    fun `when edit clicked, then trigger EditOrder event`() = testBlocking {
        // Given
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)
        whenever(isStoreCurrencyMatch.invoke(any())).thenReturn(
            CurrencyMatchResult(isMatch = true, storeCurrency = "USD")
        )
        viewModel.start()

        // When
        viewModel.onEditClicked()

        assertThat(viewModel.event.value).isNotInstanceOf(ShowSnackbar::class.java)
        assertThat(viewModel.event.value).isInstanceOf(EditOrder::class.java)
    }

    @Test
    fun `when edit clicked, then trigger EditOrder event with order currency passed as parameter`() = testBlocking {
        // Given
        whenever(orderDetailRepository.getOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderById(any())).thenReturn(order)
        whenever(orderDetailRepository.fetchOrderNotes(any())).thenReturn(false)
        whenever(isStoreCurrencyMatch.invoke(any())).thenReturn(
            CurrencyMatchResult(isMatch = true, storeCurrency = "USD")
        )
        viewModel.start()

        // When
        viewModel.onEditClicked()

        assertThat(viewModel.event.value).isNotInstanceOf(ShowSnackbar::class.java)
        assertThat(viewModel.event.value).isInstanceOf(EditOrder::class.java)
        assertThat((viewModel.event.value as EditOrder).orderCurrency).isEqualTo(viewModel.awaitOrder().currency)
    }

    @Test
    fun `given order in db, when viewmodel start, then view state is updated with order`() = testBlocking {
        // GIVEN
        val newOrder = order.copy(
            status = Order.Status.Processing,
            number = "NewOrderNumber"
        )
        doReturn(newOrder).whenever(orderDetailRepository).getOrderById(any())

        var observedViewState: OrderDetailViewState? = null
        viewModel.viewStateData.observeForever { _, newState -> observedViewState = newState }

        // WHEN
        viewModel.start()

        // THEN
        assertThat(observedViewState!!.orderInfo!!.order).isEqualTo(newOrder)
    }

    @Test
    fun `when view model is initialized then fetchConfig is called`() = testBlocking {
        viewModel.start()

        verify(shippingLabelRepository, never()).fetchConfig(selectedSite.get(), ORDER_ID)
    }

    @Test
    fun `given the order is loaded, when uiState is collected, then screen state is Content`() = testBlocking {
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()

        assertThat(viewModel.uiState.value.screenState).isInstanceOf(OrderDetailScreenState.Content::class.java)
    }

    @Test
    fun `given the order is not cached and offline, when uiState is collected, then screen state is None`() =
        testBlocking {
            doReturn(false).whenever(networkStatus).isConnected()
            doReturn(null).whenever(orderDetailRepository).getOrderById(any())
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            assertThat(viewModel.uiState.value.screenState).isEqualTo(OrderDetailScreenState.None)
        }

    @Test
    fun `given shipping methods are not cached, when the order is shown, then refresh runs once`() = testBlocking {
        doReturn(orderWithUncachedShippingLine()).whenever(orderDetailRepository).getOrderById(any())
        doReturn(flowOf(emptyList<ShippingMethod>())).whenever(getShippingMethodsWithOtherValue).invoke()
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()

        verify(refreshShippingMethods, times(1)).invoke()
    }

    @Test
    fun `given shipping methods are cached, when the fetched order adds an uncached one, then refresh runs once`() =
        testBlocking {
            val fetchedOrder = orderWithUncachedShippingLine()
            val cachedLine = fetchedOrder.shippingLines.first().copy(itemId = 100L, methodId = "cached_method")
            val cachedOrder = fetchedOrder.copy(shippingLines = listOf(cachedLine))
            doReturn(cachedOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(fetchedOrder).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            doReturn(flowOf(listOf(ShippingMethod(id = "cached_method", title = "Cached"))))
                .whenever(getShippingMethodsWithOtherValue).invoke()
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            verify(refreshShippingMethods, times(1)).invoke()
        }

    @Test
    fun `given a shipping methods refresh is running, when the order is shown, then details still display`() =
        testBlocking {
            doReturn(orderWithUncachedShippingLine()).whenever(orderDetailRepository).getOrderById(any())
            doReturn(flowOf(emptyList<ShippingMethod>())).whenever(getShippingMethodsWithOtherValue).invoke()
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(refreshShippingMethods.invoke()).doSuspendableAnswer { awaitCancellation() }
            createViewModel()

            viewModel.start()

            assertThat(currentViewStateValue?.orderInfo?.order).isNotNull
            assertThat(currentViewStateValue?.isProductListVisible).isTrue()
        }

    @Test
    fun `given addons are enabled and the item gains addons on refresh, when uiState is collected, then hasAddons flips`() =
        testBlocking {
            val item = simpleItem(itemId = 1, productId = 10)
            doReturn(order.copy(items = listOf(item))).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(appPrefsWrapper.isProductAddonsEnabled).thenReturn(true)
            doReturn(false, true).whenever(addonsRepository).containsAddonsFrom(any())
            createViewModel()
            val addonFlags = mutableListOf<Boolean>()
            backgroundScope.launch {
                viewModel.uiState.collect { state -> firstProductHasAddons(state)?.let { addonFlags.add(it) } }
            }

            viewModel.start()
            viewModel.onRefreshRequested()

            assertThat(addonFlags).containsSubsequence(false, true)
            assertThat(addonFlags.last()).isTrue()
        }

    @Test
    fun `given addons are disabled, when the item reports addons, then hasAddons stays false`() = testBlocking {
        val item = simpleItem(itemId = 1, productId = 10)
        doReturn(order.copy(items = listOf(item))).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        whenever(appPrefsWrapper.isProductAddonsEnabled).thenReturn(false)
        doReturn(true).whenever(addonsRepository).containsAddonsFrom(any())
        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()

        assertThat(productRows().single().hasAddons).isFalse()
    }

    @Test
    fun `given product images resolve at different times, when uiState is collected, then they emit as they arrive`() =
        testBlocking {
            val gate = CompletableDeferred<Unit>()
            val first = simpleItem(itemId = 1, productId = 10)
            val second = simpleItem(itemId = 2, productId = 20)
            doReturn(order.copy(items = listOf(first, second))).whenever(orderDetailRepository).getOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(productImageMap.get(10L)).doReturn("https://img/10")
            whenever(productImageMap.get(20L)).doSuspendableAnswer {
                gate.await()
                "https://img/20"
            }
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            assertThat(productRows().map { it.imageUrl }).containsExactly("https://img/10", null)

            gate.complete(Unit)

            assertThat(productRows().map { it.imageUrl }).containsExactly("https://img/10", "https://img/20")
        }

    @Test
    fun `given six uncached product images, when uiState is collected, then at most four lookups run at once`() =
        testBlocking {
            val gates = (1L..6L).associateWith { CompletableDeferred<Unit>() }
            val inFlight = AtomicInteger(0)
            val maxInFlight = AtomicInteger(0)
            doReturn(order.copy(items = (1L..6L).map { simpleItem(itemId = it, productId = it * 10) }))
                .whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            gates.forEach { (id, gate) ->
                whenever(productImageMap.get(id * 10)).doSuspendableAnswer {
                    maxInFlight.accumulateAndGet(inFlight.incrementAndGet()) { a, b -> maxOf(a, b) }
                    gate.await()
                    inFlight.decrementAndGet()
                    "https://img/$id"
                }
            }
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            assertThat(maxInFlight.get()).isEqualTo(MAX_CONCURRENT_LOOKUPS)
            assertThat(inFlight.get()).isEqualTo(MAX_CONCURRENT_LOOKUPS)

            gates.values.forEach { it.complete(Unit) }

            assertThat(maxInFlight.get()).isEqualTo(MAX_CONCURRENT_LOOKUPS)
            assertThat(productRows().map { it.imageUrl }).containsExactly(
                "https://img/1",
                "https://img/2",
                "https://img/3",
                "https://img/4",
                "https://img/5",
                "https://img/6",
            )
        }

    @Test
    fun `given lookups queued behind the limit, when uiState collection is cancelled, then they never start`() =
        testBlocking {
            val gate = CompletableDeferred<Unit>()
            doReturn(order.copy(items = (1L..6L).map { simpleItem(itemId = it, productId = it * 10) }))
                .whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            (1L..6L).forEach { id ->
                whenever(productImageMap.get(id * 10)).doSuspendableAnswer {
                    gate.await()
                    "https://img/$id"
                }
            }
            createViewModel()
            val collection = backgroundScope.launch { viewModel.uiState.collect {} }
            viewModel.start()
            verify(productImageMap, times(MAX_CONCURRENT_LOOKUPS)).get(any())

            collection.cancel()
            advanceTimeBy(SHARING_TIMEOUT_MS + 1)
            gate.complete(Unit)
            runCurrent()

            verify(productImageMap, never()).get(50L)
            verify(productImageMap, never()).get(60L)
        }

    @Test
    fun `given subscriptions are shown on start and refresh, when both run, then the shown event tracks once`() =
        testBlocking {
            val subscriptions = WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName
            pluginsInfo[subscriptions] = WooPlugin(isInstalled = true, isActive = true, version = "1.0.0")
            val subscription = Subscription(
                id = 1L,
                status = Subscription.Status.Active,
                billingPeriod = SubscriptionPeriod.Month,
                billingInterval = 1,
                total = BigDecimal.TEN,
                startDate = LocalDate.of(2026, 1, 1),
                endDate = null,
                currency = "USD",
            )
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(listOf(subscription)).whenever(getOrderSubscriptions).invoke(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            createViewModel()

            viewModel.start()
            viewModel.onRefreshRequested()

            verify(orderDetailTracker, times(1)).trackOrderDetailsSubscriptionsShown()
        }

    @Test
    fun `given a full refund leaves no visible products, when the order reloads, then AI thank you note hides`() =
        testBlocking {
            val atomicSite = SiteModel().apply {
                id = 1
                siteId = 1
                selfHostedSiteId = 1
                name = "https://www.testname.com"
                setIsWPComAtomic(true)
            }
            doReturn(atomicSite).whenever(selectedSite).getIfExists()
            val completedOrder = order.copy(status = Order.Status.Completed, items = listOf(simpleItem(1, 10)))
            doReturn(completedOrder).whenever(orderDetailRepository).getOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            createViewModel()
            viewModel.start()
            assertThat(currentViewStateValue?.isAIThankYouNoteButtonShown).isTrue()

            doReturn(listOf(fullRefundOf(productId = 10L, orderItemId = 1L)))
                .whenever(orderDetailRepository).getOrderRefunds(any())
            viewModel.onOrderItemRefunded()

            assertThat(currentViewStateValue?.isAIThankYouNoteButtonShown).isFalse()
        }

    @Test
    fun `given a product image is pending, when an unrelated order note is added, then the lookup is not repeated`() =
        testBlocking {
            doReturn(order.copy(items = listOf(simpleItem(itemId = 1, productId = 10))))
                .whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(productImageMap.get(10L)).thenReturn(null)
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }
            viewModel.start()
            val invocationsBeforeNote = mockingDetails(productImageMap).invocations.size

            viewModel.onNewOrderNoteAdded(OrderNote(remoteNoteId = 9, isCustomerNote = false, note = "note"))

            assertThat(mockingDetails(productImageMap).invocations.size).isEqualTo(invocationsBeforeNote)
        }

    @Test
    fun `given an image lookup returned null, when the order refreshes, then only that lookup is retried`() =
        testBlocking {
            doReturn(
                order.copy(
                    items = listOf(simpleItem(itemId = 1, productId = 10), simpleItem(itemId = 2, productId = 20))
                )
            ).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            whenever(productImageMap.get(10L)).thenReturn(null, "https://img/10")
            whenever(productImageMap.get(20L)).thenReturn("https://img/20")
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }
            viewModel.start()
            assertThat(productRows().map { it.imageUrl }).containsExactly(null, "https://img/20")

            viewModel.onRefreshRequested()

            assertThat(productRows().map { it.imageUrl }).containsExactly("https://img/10", "https://img/20")
            verify(productImageMap, times(2)).get(10L)
            verify(productImageMap, times(1)).get(20L)
        }

    @Test
    fun `given a legacy shipping label product, when uiState is collected, then its image resolves`() = testBlocking {
        doReturn(order.copy(items = listOf(simpleItem(itemId = 1, productId = 10))))
            .whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
        doReturn(OrderTestUtils.generateShippingLabels(1).map { it.copy(productIds = listOf(10L)) })
            .whenever(orderDetailRepository).getOrderShippingLabels(any())
        whenever(productImageMap.get(10L)).thenReturn("https://img/label")
        createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.start()

        val label = viewModel.uiState.value.let { state ->
            (state.screenState as OrderDetailScreenState.Content).sections.legacyShippingLabels.single()
        } as OrderDetailShippingLabelUi.PurchasedLabel
        assertThat(label.products.single().imageUrl).isEqualTo("https://img/label")
    }

    @Test
    fun `given the order is not cached, when the fetch is pending, then screen state is Loading until it completes`() =
        testBlocking {
            val gate = CompletableDeferred<Unit>()
            whenever(orderDetailRepository.fetchOrderById(any())).doSuspendableAnswer {
                gate.await()
                order
            }
            doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
            createViewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()
            assertThat(viewModel.uiState.value.screenState).isEqualTo(OrderDetailScreenState.Loading)

            gate.complete(Unit)

            assertThat(viewModel.uiState.value.screenState)
                .isInstanceOf(OrderDetailScreenState.Content::class.java)
        }

    @Test
    fun `given a legacy label with a blank customs invoice, when print customs form clicked, then nothing is shown`() =
        testBlocking {
            stubLegacyShippingLabels(OrderTestUtils.generateShippingLabels(1))
            val events = collectEvents()
            viewModel.start()

            viewModel.onPrintCustomsFormClicked(labelId = OrderTestUtils.generateShippingLabels(1).first().id)

            assertThat(events.filterIsInstance<ViewPrintCustomsForm>()).isEmpty()
        }

    @Test
    fun `given a legacy label with a customs invoice, when print customs form clicked, then the invoice is shown`() =
        testBlocking {
            val labels = OrderTestUtils.generateShippingLabels(1).map { it.copy(commercialInvoiceUrl = INVOICE_URL) }
            stubLegacyShippingLabels(labels)
            val events = collectEvents()
            viewModel.start()

            viewModel.onPrintCustomsFormClicked(labelId = labels.first().id)

            assertThat(events.filterIsInstance<ViewPrintCustomsForm>())
                .containsExactly(ViewPrintCustomsForm(listOf(INVOICE_URL), isReprint = true))
        }

    @Test
    fun `given no legacy label matches, when print customs form clicked, then no customs form is shown`() =
        testBlocking {
            stubLegacyShippingLabels(
                OrderTestUtils.generateShippingLabels(1).map { it.copy(commercialInvoiceUrl = INVOICE_URL) }
            )
            val events = collectEvents()
            viewModel.start()

            viewModel.onPrintCustomsFormClicked(labelId = UNKNOWN_LABEL_ID)

            assertThat(events.filterIsInstance<ViewPrintCustomsForm>()).isEmpty()
        }

    @Test
    fun `given a purchased woo shipping label, when view label clicked, then the label creation flow opens with its shipment id`() =
        testBlocking {
            val purchasedShipment = ShippingLabelSampleData.getShippingLabelUIModel(purchased = true)
            val shipment = purchasedShipment.copy(
                label = purchasedShipment.label?.copy(shipmentId = WOO_SHIPMENT_ID.toString())
            )
            stubWooShippingShipments(listOf(shipment))
            val events = collectEvents()
            viewModel.start()

            viewModel.onViewShippingLabelClicked(shipment.localId)

            assertThat(events.filterIsInstance<StartWooShippingLabelCreationFlow>()).containsExactly(
                StartWooShippingLabelCreationFlow(orderId = ORDER_ID, shipmentId = WOO_SHIPMENT_ID)
            )
        }

    @Test
    fun `given a woo shipping shipment without a label, when view label clicked, then no flow opens`() = testBlocking {
        val shipment = ShippingLabelSampleData.getShippingLabelUIModel().copy(label = null)
        stubWooShippingShipments(listOf(shipment))
        val events = collectEvents()
        viewModel.start()

        viewModel.onViewShippingLabelClicked(shipment.localId)

        assertThat(events.filterIsInstance<StartWooShippingLabelCreationFlow>()).isEmpty()
    }

    @Test
    fun `when view addons is tapped for an item, then addons are shown for that item and product`() = testBlocking {
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
        val item = order.items.first()
        val events = collectEvents()
        viewModel.start()

        viewModel.onViewOrderedAddonButtonTapped(item.itemId)

        assertThat(events.filterIsInstance<ViewOrderedAddons>())
            .containsExactly(ViewOrderedAddons(ORDER_ID, item.itemId, item.productId))
        verify(orderDetailTracker).trackViewAddonsTapped()
    }

    @Test
    fun `when edit customer note is tapped, then the note editor opens`() = testBlocking {
        startWithCustomerOrder()
        val events = collectEvents()

        viewModel.onEditCustomerNoteClicked()

        assertThat(events.filterIsInstance<EditCustomerNote>()).containsExactly(EditCustomerNote(ORDER_ID))
    }

    @Test
    fun `when edit shipping address is tapped, then the shipping address editor opens`() = testBlocking {
        startWithCustomerOrder()
        val events = collectEvents()

        viewModel.onEditShippingAddressClicked()

        assertThat(events.filterIsInstance<EditShippingAddress>())
            .containsExactly(EditShippingAddress(customerOrder.shippingAddress))
    }

    @Test
    fun `when edit billing address is tapped, then the billing address editor opens`() = testBlocking {
        startWithCustomerOrder()
        val events = collectEvents()

        viewModel.onEditBillingAddressClicked()

        assertThat(events.filterIsInstance<EditBillingAddress>())
            .containsExactly(EditBillingAddress(customerOrder.billingAddress))
    }

    @Test
    fun `when billing expansion changes, then the expansion is tracked`() {
        viewModel.onBillingExpandedChanged(true)
        viewModel.onBillingExpandedChanged(false)

        verify(orderDetailTracker).trackCustomerBillingExpanded(true)
        verify(orderDetailTracker).trackCustomerBillingExpanded(false)
    }

    @Test
    fun `when the customer email is tapped, then the email is tracked and the email action is triggered`() =
        testBlocking {
            startWithCustomerOrder()
            val events = collectEvents()

            viewModel.onEmailCustomerClicked()

            verify(orderDetailTracker).trackCustomerEmailTapped()
            assertThat(events.filterIsInstance<OrderDetailViewModel.CustomerAction.EmailCustomer>())
                .containsExactly(OrderDetailViewModel.CustomerAction.EmailCustomer(customerOrder, CUSTOMER_EMAIL))
        }

    @Test
    fun `given the customer has no email, when the email is tapped, then nothing is tracked or triggered`() =
        testBlocking {
            doReturn(order).whenever(orderDetailRepository).getOrderById(any())
            doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
            doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
            viewModel.start()
            val events = collectEvents()

            viewModel.onEmailCustomerClicked()

            verify(orderDetailTracker, never()).trackCustomerEmailTapped()
            assertThat(events.filterIsInstance<OrderDetailViewModel.CustomerAction.EmailCustomer>()).isEmpty()
        }

    @Test
    fun `when the customer phone options are tapped, then each option is tracked and triggers its action`() =
        testBlocking {
            startWithCustomerOrder()
            val events = collectEvents()

            viewModel.onCallCustomerClicked()
            viewModel.onMessageCustomerClicked()
            viewModel.onWhatsAppCustomerClicked()
            viewModel.onTelegramCustomerClicked()

            verify(orderDetailTracker).trackCustomerPhoneOptionTapped(PhoneContactOption.CALL)
            verify(orderDetailTracker).trackCustomerPhoneOptionTapped(PhoneContactOption.SMS)
            verify(orderDetailTracker).trackCustomerPhoneOptionTapped(PhoneContactOption.WHATSAPP)
            verify(orderDetailTracker).trackCustomerPhoneOptionTapped(PhoneContactOption.TELEGRAM)
            assertThat(events.filterIsInstance<OrderDetailViewModel.CustomerAction>()).containsExactly(
                OrderDetailViewModel.CustomerAction.CallCustomer(customerOrder, CUSTOMER_PHONE),
                OrderDetailViewModel.CustomerAction.SmsCustomer(customerOrder, CUSTOMER_PHONE),
                OrderDetailViewModel.CustomerAction.OpenWhatsApp(CUSTOMER_PHONE),
                OrderDetailViewModel.CustomerAction.OpenTelegram(CUSTOMER_PHONE),
            )
        }

    @Test
    fun `when the customer has an account, then view customer orders triggers the filter action`() = testBlocking {
        startWithCustomerOrder()
        val events = collectEvents()

        viewModel.onViewCustomerOrdersClicked()

        assertThat(events.filterIsInstance<OrderDetailViewModel.CustomerAction.ViewCustomerOrders>())
            .containsExactly(OrderDetailViewModel.CustomerAction.ViewCustomerOrders(CUSTOMER_ID))
    }

    @Test
    fun `when the order product is tapped, then the product tap is tracked`() {
        viewModel.onProductTapped()

        verify(orderDetailTracker).trackOrderProductTapped()
    }

    @Test
    fun `given a label that was refunded and bought again, when loading the order, then the timeline shows both`() =
        testBlocking {
            val shipment = ShippingLabelSampleData.getShippingLabelUIModel(purchased = true)
            val label = requireNotNull(shipment.label).copy(createdDate = Date())
            stubWooShippingShipments(listOf(shipment))
            whenever(shippingLabelRepository.getLabels(ORDER_ID)).doReturn(listOf(label, label.copy(labelId = 2)))
            backgroundScope.launch { viewModel.uiState.collect {} }

            viewModel.start()

            val timeline = requireNotNull(orderDetailContent()).timeline
            assertThat(timeline.groups.flatMap { it.entries }.map { it.content })
                .filteredOn { it is OrderDetailTimelineContentUi.ShippingLabel }
                .hasSize(2)
        }

    @Test
    fun `when the tracking number is copied, then the copy is tracked`() {
        viewModel.onCopyTrackingNumberClicked()

        verify(orderDetailTracker).trackShipmentTrackingCopy()
    }

    @Test
    fun `when the shipment is tracked, then the track action is tracked`() {
        viewModel.onTrackShipmentClicked()

        verify(orderDetailTracker).trackShipmentTrackingTrack()
    }

    private fun collectEvents(): MutableList<MultiLiveEvent.Event> {
        val events = mutableListOf<MultiLiveEvent.Event>()
        viewModel.event.observeForever { events.add(it) }
        return events
    }

    private suspend fun stubLegacyShippingLabels(labels: List<ShippingLabel>) {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WCS_SUPPORTED)
        whenever(orderDetailRepository.isOrderEligibleForSLCreation(any())).doReturn(true)
        whenever(orderDetailRepository.getOrderShippingLabels(any())).doReturn(labels)
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(true).whenever(orderDetailRepository).fetchOrderNotes(any())
    }

    private suspend fun stubWooShippingShipments(shipments: List<ShipmentUIModel>) {
        whenever(getShippingLabelSupport()).doReturn(ShippingLabelSupport.WC_SHIPPING_SUPPORTED)
        whenever(getWooShippingShipments.invoke(any())).doReturn(shipments)
        whenever(shippingLabelRepository.getLabels(ORDER_ID)).doReturn(shipments.mapNotNull { it.label })
        whenever(shippingEligibilityDataStore.observeEligibility(any())).doReturn(flowOf(true))
        whenever(shippingLabelRepository.fetchShippingEligibility(selectedSite.get(), ORDER_ID))
            .doReturn(WooResult(EligibilityResponse(isEligible = true)))
        doReturn(order).whenever(orderDetailRepository).getOrderById(any())
        doReturn(order).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
    }

    private suspend fun startWithCustomerOrder() {
        doReturn(customerOrder).whenever(orderDetailRepository).getOrderById(any())
        doReturn(customerOrder).whenever(orderDetailRepository).fetchOrderById(any())
        doReturn(false).whenever(orderDetailRepository).fetchOrderNotes(any())
        viewModel.start()
    }

    private fun simpleItem(itemId: Long, productId: Long) = Order.Item.EMPTY.copy(
        itemId = itemId,
        productId = productId,
        name = "Item $itemId",
        price = BigDecimal.TEN,
        total = BigDecimal.TEN,
        quantity = 1f,
        attributesList = emptyList(),
    )

    private fun orderWithUncachedShippingLine() = order.copy(
        shippingLines = listOf(
            Order.ShippingLine(
                itemId = 1,
                methodId = "flat_rate",
                methodTitle = "Flat rate",
                totalTax = BigDecimal.ZERO,
                total = BigDecimal.TEN,
                taxes = emptyList(),
            )
        )
    )

    private fun fullRefundOf(productId: Long, orderItemId: Long) = Refund(
        id = 1L,
        dateCreated = Date(),
        amount = BigDecimal.TEN,
        reason = null,
        automaticGatewayRefund = false,
        items = listOf(Refund.Item(productId = productId, quantity = 1, orderItemId = orderItemId)),
        shippingLines = emptyList(),
        feeLines = emptyList(),
    )

    private fun orderDetailContent() =
        (viewModel.uiState.value.screenState as? OrderDetailScreenState.Content)?.sections

    private fun productRows() = (viewModel.uiState.value.screenState as OrderDetailScreenState.Content)
        .sections.products.let { requireNotNull(it) }.items.map { (it as OrderDetailProductRowUi.Simple).item }

    private fun firstProductHasAddons(state: OrderDetailUiState): Boolean? =
        (
            (state.screenState as? OrderDetailScreenState.Content)?.sections?.products?.items?.firstOrNull()
                as? OrderDetailProductRowUi.Simple
            )?.item?.hasAddons
}
