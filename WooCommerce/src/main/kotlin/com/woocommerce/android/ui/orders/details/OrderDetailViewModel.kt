package com.woocommerce.android.ui.orders.details

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.distinctUntilChanged
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.google.android.material.snackbar.Snackbar
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R.string
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_DETAIL_WAITING_TIME_LOADED
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_SHIPPING_LINES_COUNT
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IsScreenInTwoPaneLayout
import com.woocommerce.android.analytics.ScreenLoadTimeTracker
import com.woocommerce.android.analytics.deviceTypeToAnalyticsString
import com.woocommerce.android.extensions.whenNotNullNorEmpty
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.model.Refund
import com.woocommerce.android.model.RequestResult.SUCCESS
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.model.WooPlugin
import com.woocommerce.android.model.getNonRefundedProducts
import com.woocommerce.android.model.getRefundedShippingLines
import com.woocommerce.android.model.toShippingLabelModel
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.ProductImageMap
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.IsStoreCurrencyMatch
import com.woocommerce.android.ui.orders.OrderNavigationTarget
import com.woocommerce.android.ui.orders.OrderNavigationTarget.AddOrderNote
import com.woocommerce.android.ui.orders.OrderNavigationTarget.AddOrderShipmentTracking
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditBillingAddress
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditCustomerNote
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditOrder
import com.woocommerce.android.ui.orders.OrderNavigationTarget.EditShippingAddress
import com.woocommerce.android.ui.orders.OrderNavigationTarget.IssueOrderRefund
import com.woocommerce.android.ui.orders.OrderNavigationTarget.PreviewReceipt
import com.woocommerce.android.ui.orders.OrderNavigationTarget.PrintShippingLabel
import com.woocommerce.android.ui.orders.OrderNavigationTarget.RefundShippingLabel
import com.woocommerce.android.ui.orders.OrderNavigationTarget.StartPaymentFlow
import com.woocommerce.android.ui.orders.OrderNavigationTarget.StartShippingLabelCreationFlow
import com.woocommerce.android.ui.orders.OrderNavigationTarget.StartWooShippingLabelCreationFlow
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewCreateShippingLabelInfo
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewOrderFulfillInfo
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewOrderStatusSelector
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewOrderedAddons
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewPrintCustomsForm
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewPrintingInstructions
import com.woocommerce.android.ui.orders.OrderNavigationTarget.ViewRefundedProducts
import com.woocommerce.android.ui.orders.OrderStatusUpdateSource
import com.woocommerce.android.ui.orders.creation.shipping.GetShippingMethodsWithOtherValue
import com.woocommerce.android.ui.orders.creation.shipping.RefreshShippingMethods
import com.woocommerce.android.ui.orders.creation.shipping.ShippingLineDetails
import com.woocommerce.android.ui.orders.creation.shipping.ShippingMethodsRepository
import com.woocommerce.android.ui.orders.wooshippinglabels.GetShipments
import com.woocommerce.android.ui.orders.wooshippinglabels.datasource.WooShippingEligibilityDataStore
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.fillProducts
import com.woocommerce.android.ui.orders.wooshippinglabels.networking.WooShippingLabelRepository
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptHelper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.products.addons.AddonRepository
import com.woocommerce.android.ui.products.details.ProductDetailRepository
import com.woocommerce.android.util.PhoneContactOption
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import com.woocommerce.android.viewmodel.LiveDataDelegate
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUndoSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart.LAZY
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.wordpress.android.fluxc.model.OrderAttributionInfo
import org.wordpress.android.fluxc.store.WCOrderStore.UpdateOrderResult.OptimisticUpdateResult
import org.wordpress.android.fluxc.store.WCOrderStore.UpdateOrderResult.RemoteUpdateResult
import org.wordpress.android.fluxc.store.WooCommerceStore
import javax.inject.Inject

@HiltViewModel
@Suppress("LargeClass", "LongParameterList", "TooManyFunctions")
class OrderDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val appPrefs: AppPrefs,
    private val networkStatus: NetworkStatus,
    private val resourceProvider: ResourceProvider,
    private val orderDetailRepository: OrderDetailRepository,
    private val addonsRepository: AddonRepository,
    private val selectedSite: SelectedSite,
    private val paymentsFlowTracker: PaymentsFlowTracker,
    private val tracker: OrderDetailTracker,
    private val getShippingLabelSupport: GetShippingLabelSupport,
    private val shippingLabelRepository: WooShippingLabelRepository,
    private val eligibilityDataStore: WooShippingEligibilityDataStore,
    private val getWooShippingShipments: GetShipments,
    private val getOrderSubscriptions: GetOrderSubscriptions,
    private val orderProductMapper: OrderProductMapper,
    private val productDetailRepository: ProductDetailRepository,
    private val paymentReceiptHelper: PaymentReceiptHelper,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    private val refreshShippingMethods: RefreshShippingMethods,
    private val isStoreCurrencyMatch: IsStoreCurrencyMatch,
    private val fetchMissingStateNames: FetchMissingStateNames,
    getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue,
    private val uiMapper: OrderDetailUiMapper,
    private val productImageMap: ProductImageMap,
) : ScopedViewModel(savedState) {
    private val navArgs: OrderDetailFragmentArgs by savedState.navArgs()
    private val shippingPluginSupport = async(start = LAZY) { getShippingLabelSupport() }

    private val waitingTimeTracker = ScreenLoadTimeTracker(
        event = ORDER_DETAIL_WAITING_TIME_LOADED,
        conditions = LoadCondition.entries.toSet(),
        analyticsTracker = analyticsTracker
    )

    private val _order = MutableStateFlow<Order?>(null)

    // Do NOT store the ViewState in SavedState bundle - it can be easily recreated on process death.
    val viewStateData = LiveDataDelegate(OrderDetailViewState())
    private var viewState: OrderDetailViewState
        get() = viewStateData.getValue(this, this::viewState)
        set(value) {
            viewStateData.setValue(this, this::viewState, value)
            rawUiInput.update { it.copy(viewState = value) }
        }

    private val rawUiInput = MutableStateFlow(
        OrderDetailRawUiInput(
            viewState = viewState,
            isOrderNavigationVisible = orderNavigationIsEnabled(),
            isPreviousOrderEnabled = previousOrderNavigationIsEnabled(),
            isNextOrderEnabled = nextOrderNavigationIsEnabled(),
        )
    )

    private val _orderNotes = MutableLiveData<List<OrderNote>>()

    private val _orderRefunds = MutableLiveData<List<Refund>>()
    val orderRefunds = _orderRefunds.map { refunds ->
        OrderDetailViewState.RefundsState(
            refunds = refunds,
            refundedProductsCount = refunds.sumOf { refund -> refund.items.sumOf { it.quantity } },
            shippingLines = refunds.getRefundedShippingLines()
        )
    }

    private val _productList = MutableLiveData<List<OrderProduct>>()

    private val _feeLineList = MutableLiveData<List<Order.FeeLine>>()

    private val _shipmentTrackings = MutableLiveData<List<OrderShipmentTracking>>()

    private val _wooShippingShipments = MutableLiveData<List<ShipmentUIModel>>()
    val wooShippingShipments: LiveData<List<ShipmentUIModel>> = _wooShippingShipments

    // Legacy Woo Tax shipping labels
    private val _shippingLabels = MutableLiveData<List<ShippingLabelModel>>()

    private val _subscriptions = MutableLiveData<List<Subscription>>()

    private val _orderAttributionInfo = MutableLiveData<OrderAttributionInfo>()
    val orderAttributionInfo: LiveData<OrderAttributionInfo> = _orderAttributionInfo

    private val _additionalCheckoutFields = MutableStateFlow<AdditionalCheckoutFields?>(null)
    val additionalCheckoutFields: StateFlow<AdditionalCheckoutFields?> = _additionalCheckoutFields.asStateFlow()

    private val _shippingLineList = MutableStateFlow<List<Order.ShippingLine>>(emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val resolvedShippingLinesFlow: Flow<List<ShippingLineDetails>> =
        _shippingLineList.flatMapLatest { shippingLines ->
            if (shippingLines.isEmpty()) {
                flowOf(emptyList())
            } else {
                getShippingMethodsWithOtherValue().map { shippingMethods ->
                    val shippingMethodsMap = shippingMethods.associateBy { it.id }
                    shippingLines.map { shippingLine ->
                        val method = shippingLine.methodId?.let {
                            if (it == " ") {
                                shippingMethodsMap[ShippingMethodsRepository.NA_ID]
                            } else {
                                shippingMethodsMap[it]
                            }
                        }
                        ShippingLineDetails(
                            id = shippingLine.itemId,
                            name = shippingLine.methodTitle,
                            shippingMethod = method,
                            amount = shippingLine.total
                        )
                    }
                }
            }
        }

    val shippingLineList: LiveData<List<ShippingLineDetails>> =
        resolvedShippingLinesFlow.filter { it.isNotEmpty() }.asLiveData()

    private val productImageUrls = MutableStateFlow<Map<Long, String>>(emptyMap())
    private val productImageIdsTrigger = MutableSharedFlow<Set<Long>>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val productImageUrlsFlow: Flow<Map<Long, String>> = productImageIdsTrigger
        .onStart { if (productImageIdsTrigger.replayCache.isEmpty()) emit(emptySet()) }
        .flatMapLatest { uniqueIds -> resolveProductImages(uniqueIds) }
        .conflate()
        .distinctUntilChanged()

    val uiState: StateFlow<OrderDetailUiState> = combine(
        rawUiInput,
        resolvedShippingLinesFlow,
        additionalCheckoutFields,
        productImageUrlsFlow,
    ) { raw, shippingLines, checkoutFields, productImageUrls ->
        uiMapper.map(raw, shippingLines, checkoutFields, productImageUrls)
    }.toStateFlow(OrderDetailUiState.Initial)

    private fun productImageIds(raw: OrderDetailRawUiInput): Set<Long> {
        val productItems = raw.productList.flatMap { product ->
            when (product) {
                is OrderProduct.GroupedProductItem -> listOf(product.product) + product.children.map { it.product }
                is OrderProduct.ProductItem -> listOf(product.product)
            }
        }
        return (productItems + raw.shippingLabels.flatMap { it.products }).map { it.uniqueId }.toSet()
    }

    private fun resolveProductImages(uniqueIds: Set<Long>): Flow<Map<Long, String>> = channelFlow {
        send(productImageUrls.value)
        val missingIds = uniqueIds.filterNot { it in productImageUrls.value }
        if (missingIds.isEmpty()) return@channelFlow
        val semaphore = Semaphore(MAX_CONCURRENT_PRODUCT_IMAGE_LOOKUPS)
        missingIds.forEach { uniqueId ->
            launch {
                semaphore.withPermit {
                    productImageMap.get(uniqueId)?.let { url ->
                        send(productImageUrls.updateAndGet { it + (uniqueId to url) })
                    }
                }
            }
        }
    }

    private fun triggerProductImageRefresh() {
        productImageIdsTrigger.tryEmit(productImageIds(rawUiInput.value))
    }

    private var isFetchingData = false
    private var isGiftCardShownTracked = false
    private var isSubscriptionsShownTracked = false

    private val productListObserver = Observer<List<OrderProduct>> { products ->
        launch {
            trackProductsLoaded(products)
        }
    }

    private var pluginsInformation: Map<String, WooPlugin> = HashMap()

    init {
        waitingTimeTracker.start()
        launch {
            pluginsInformation = orderDetailRepository.getOrderDetailsPluginsInfo()
        }
        _productList.distinctUntilChanged().observeForever(productListObserver)
        mirrorLiveDataIntoRawUiInput()

        if (navArgs.startPaymentFlow) {
            triggerEvent(
                StartPaymentFlow(
                    orderId = navArgs.orderId,
                    paymentTypeFlow = CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.ORDER_CREATION,
                    orderReceivedAt = navArgs.orderReceivedAt.takeIf { it != -1L }
                )
            )
        }
        launch {
            val shippingLines = _shippingLineList.drop(1).filter { it.isNotEmpty() }.first()
            if (shippingLines.isNotEmpty()) {
                analyticsTracker.track(
                    AnalyticsEvent.ORDER_DETAILS_SHIPPING_METHODS_SHOWN,
                    mapOf(KEY_SHIPPING_LINES_COUNT to shippingLines.size)
                )
            }
        }

        launch {
            val shippingLines = _shippingLineList.filter { it.isNotEmpty() }.first()
            val cachedMethodIds = getShippingMethodsWithOtherValue().firstOrNull()?.map { it.id }?.toSet()
                ?: return@launch
            val hasUncachedMethod = shippingLines.mapNotNull { it.methodId }
                .filter { it.isNotEmpty() }
                .any { methodId ->
                    (if (methodId == " ") ShippingMethodsRepository.NA_ID else methodId) !in cachedMethodIds
                }
            if (hasUncachedMethod) refreshShippingMethods()
        }

        updateViewStateOnOrderChange()
    }

    private fun mirrorLiveDataIntoRawUiInput() {
        _orderNotes.observeForever { orderNotes -> rawUiInput.update { it.copy(orderNotes = orderNotes) } }
        _orderRefunds.observeForever { orderRefunds -> rawUiInput.update { it.copy(orderRefunds = orderRefunds) } }
        _productList.observeForever { productList ->
            rawUiInput.update {
                it.copy(
                    productList = productList,
                    addonProductItemIds = if (appPrefs.isProductAddonsEnabled) {
                        productList
                            .filter { product -> product.product.containsAddons }
                            .map { product -> product.product.itemId }
                            .toSet()
                    } else {
                        emptySet()
                    },
                )
            }
            triggerProductImageRefresh()
        }
        _feeLineList.observeForever { feeLines -> rawUiInput.update { it.copy(feeLines = feeLines) } }
        _shipmentTrackings.observeForever { trackings ->
            rawUiInput.update { it.copy(shipmentTrackings = trackings) }
        }
        _wooShippingShipments.observeForever { shipments ->
            rawUiInput.update { it.copy(wooShippingShipments = shipments) }
        }
        _shippingLabels.observeForever { labels ->
            rawUiInput.update { it.copy(shippingLabels = labels) }
            if (labels.isNotEmpty()) triggerProductImageRefresh()
        }
        _subscriptions.observeForever { subscriptions -> rawUiInput.update { it.copy(subscriptions = subscriptions) } }
        _orderAttributionInfo.observeForever { info -> rawUiInput.update { it.copy(orderAttributionInfo = info) } }
    }

    fun start() {
        if (navArgs.orderId != -1L) {
            launch {
                orderDetailRepository.getOrderById(navArgs.orderId)?.let {
                    _order.value = it
                    displayOrderDetails()
                    fetchOrder(showSkeleton = false)
                } ?: fetchOrder(showSkeleton = true)
            }
        } else {
            viewState = viewState.copy(isOrderDetailSkeletonShown = true)
        }
    }

    fun hasOrder() = viewState.orderInfo?.order != null

    private suspend fun displayOrderDetails() {
        val isVirtualOrder = hasVirtualProductsOnly(awaitOrder())
        updateOrderState(isVirtualOrder)
        loadOrderNotes()
        displayProductAndShippingDetails(isVirtualOrder)
        displayCustomAmounts()
        trackGiftCardShownIfNeeded()
    }

    private suspend fun trackGiftCardShownIfNeeded() {
        if (!isGiftCardShownTracked && awaitOrder().giftCards.isNotEmpty()) {
            isGiftCardShownTracked = true
            tracker.trackOrderDetailsGiftCardShown()
        }
    }

    private suspend fun fetchOrder(showSkeleton: Boolean) {
        // Prevent re-fetch data when a fetching request is ongoing
        if (isFetchingData) return

        if (networkStatus.isConnected()) {
            viewState = viewState.copy(
                isOrderDetailSkeletonShown = showSkeleton
            )

            isFetchingData = true
            awaitAll(
                fetchOrderAsync(),
                fetchOrderNotesAsync(),
                fetchShipmentsAsync(),
                fetchOrderShippingLabelsAsync(),
                fetchShipmentTrackingAsync(),
                fetchOrderRefundsAsync(),
                fetchSLCreationEligibilityAsync(),
            )
            isFetchingData = false

            if (hasOrder()) {
                displayOrderDetails()
                fetchOrderSubscriptionsAsync().await()
            }

            viewState = viewState.copy(
                isOrderDetailSkeletonShown = false,
                isRefreshing = false
            )
        } else {
            triggerEvent(ShowSnackbar(string.offline_error))
            viewState = viewState.copy(
                isOrderDetailSkeletonShown = false,
                isRefreshing = false
            )
        }
    }

    /**
     * User clicked the button to view custom fields
     */
    fun onCustomFieldsButtonClicked() {
        tracker.trackCustomFieldsTapped()
        triggerEvent(OrderNavigationTarget.ViewCustomFields(navArgs.orderId))
    }

    fun onBackPressed() {
        triggerEvent(MultiLiveEvent.Event.Exit)
    }

    fun onRefreshRequested() {
        tracker.trackOrderDetailPulledToRefresh()
        viewState = viewState.copy(isRefreshing = true)
        launch { fetchOrder(false) }
    }

    private suspend fun hasVirtualProductsOnly(order: Order): Boolean =
        if (order.items.isNotEmpty()) {
            orderDetailRepository.hasVirtualProductsOnly(order.getProductIds())
        } else {
            false
        }

    fun onEditOrderStatusSelected() {
        viewState.orderStatus?.let { orderStatus ->
            launch {
                triggerEvent(
                    ViewOrderStatusSelector(
                        currentStatus = orderStatus.statusKey,
                        orderStatusList = orderDetailRepository.getOrderStatusOptions().toTypedArray()
                    )
                )
            }
        }
    }

    fun onIssueOrderRefundClicked() {
        viewModelScope.launch {
            val order = awaitOrder()
            // In-app refunds can't restore gift-card credit, so block orders paid with a gift card
            // and point the merchant to the store admin. Gift cards arrive with the order itself.
            if (order.giftCards.isNotEmpty()) {
                triggerEvent(
                    MultiLiveEvent.Event.ShowDialog(
                        titleId = string.order_refunds_gift_card_unsupported_title,
                        messageId = string.order_refunds_gift_card_unsupported_message,
                        positiveButtonId = string.dialog_ok
                    )
                )
            } else {
                triggerEvent(IssueOrderRefund(remoteOrderId = order.id))
            }
        }
    }

    fun onEditClicked() {
        launch {
            val isCurrencyMatch = isStoreCurrencyMatch(awaitOrder().currency)
            if (!isCurrencyMatch.isMatch) {
                tracker.trackOrderAndStoreCurrencyMismatchWhenEditButtonTapped()
            }
            handleEditClick()
        }
    }

    private fun handleEditClick() {
        launch {
            val order = awaitOrder()
            tracker.trackEditButtonTapped(order.feesLines.size, order.shippingLines.size)
            triggerEvent(
                EditOrder(
                    orderId = order.id,
                    orderCurrency = order.currency
                )
            )
        }
    }

    fun orderNavigationIsEnabled() = navArgs.allOrderIds?.let {
        it.contains(navArgs.orderId) && it.count() > 1
    } ?: false

    fun onPreviousOrderClicked() {
        if (!previousOrderNavigationIsEnabled()) return

        navArgs.allOrderIds?.let {
            val previousIndex = it.indexOf(navArgs.orderId) - 1
            val previousOrderId = it.get(previousIndex)
            triggerEvent(OrderNavigationTarget.ShowOrder(previousOrderId, it))
        }
    }

    fun previousOrderNavigationIsEnabled() = navArgs.allOrderIds?.let {
        it.contains(navArgs.orderId) && it.first() != navArgs.orderId
    } ?: false

    fun onNextOrderClicked() {
        if (!nextOrderNavigationIsEnabled()) return

        navArgs.allOrderIds?.let {
            val nextIndex = it.indexOf(navArgs.orderId) + 1
            val nextOrderId = it.get(nextIndex)
            triggerEvent(OrderNavigationTarget.ShowOrder(nextOrderId, it))
        }
    }

    fun nextOrderNavigationIsEnabled() = navArgs.allOrderIds?.let {
        it.contains(navArgs.orderId) && it.last() != navArgs.orderId
    } ?: false

    fun onCollectPaymentClicked(isTablet: Boolean = false) {
        paymentsFlowTracker.trackCollectPaymentTapped(
            IsScreenInTwoPaneLayout(isTablet).deviceTypeToAnalyticsString
        )
        triggerEvent(
            StartPaymentFlow(
                orderId = navArgs.orderId,
                paymentTypeFlow = CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.ORDER
            )
        )
    }

    fun onSeeReceiptClicked() {
        launch {
            tracker.trackReceiptViewTapped(awaitOrder().id, awaitOrder().status)

            viewState = viewState.copy(
                orderInfo = viewState.orderInfo?.copy(
                    receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Loading
                )
            )

            val receiptResult = paymentReceiptHelper.getReceiptUrl(awaitOrder().id)

            viewState = viewState.copy(
                orderInfo = viewState.orderInfo?.copy(
                    receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Visible
                )
            )

            if (receiptResult.isSuccess) {
                triggerEvent(
                    PreviewReceipt(
                        awaitOrder().billingAddress.email,
                        receiptResult.getOrThrow(),
                        awaitOrder().id
                    )
                )
            } else {
                paymentsFlowTracker.trackReceiptUrlFetchingFails(
                    errorDescription = receiptResult.exceptionOrNull()?.message ?: "Unknown error",
                )
                triggerEvent(ShowSnackbar(string.receipt_fetching_error))
            }
        }
    }

    fun onPrintingInstructionsClicked() {
        triggerEvent(ViewPrintingInstructions)
    }

    /**
     * This is triggered when the user taps "Done" on any of the order editing fragments
     */
    fun onOrderEdited() {
        reloadOrderDetails()
    }

    /**
     * This is triggered when the above network request to edit an order fails
     */
    fun onOrderEditFailed(@StringRes message: Int) {
        reloadOrderDetails()
        triggerEvent(ShowSnackbar(message))
    }

    fun onViewRefundedProductsClicked() {
        launch {
            triggerEvent(ViewRefundedProducts(orderId = awaitOrder().id))
        }
    }

    fun onAddOrderNoteClicked() {
        tracker.trackAddOrderNoteTapped()
        launch {
            triggerEvent(AddOrderNote(orderId = awaitOrder().id, orderNumber = awaitOrder().number))
        }
    }

    fun onRefundShippingLabelClick(shippingLabelId: Long) {
        launch {
            triggerEvent(
                RefundShippingLabel(
                    remoteOrderId = awaitOrder().id,
                    shippingLabelId = shippingLabelId,
                    isRevampWooShippingEnabled = isRevampWooShippingEnabled()
                )
            )
        }
    }

    fun onPrintShippingLabelClicked(shippingLabelId: Long) {
        launch {
            triggerEvent(PrintShippingLabel(remoteOrderId = awaitOrder().id, shippingLabelId = shippingLabelId))
        }
    }

    fun onPrintCustomsFormClicked(labelId: Long) {
        _shippingLabels.value?.firstOrNull { it.labelId == labelId }?.commercialInvoiceUrl?.takeIf {
            it.isNotBlank()
        }?.let {
            triggerEvent(ViewPrintCustomsForm(listOf(it), isReprint = true))
        }
    }

    fun onViewShippingLabelClicked(shipmentLocalId: String) {
        val shippingLabel = _wooShippingShipments.value
            ?.firstOrNull { it.localId == shipmentLocalId }
            ?.label
            ?: return
        launch {
            if (isRevampWooShippingEnabled()) {
                triggerEvent(
                    StartWooShippingLabelCreationFlow(
                        orderId = awaitOrder().id,
                        shipmentId = shippingLabel.shipmentId?.toIntOrNull()
                    )
                )
            } else {
                triggerEvent(StartShippingLabelCreationFlow(orderId = awaitOrder().id))
            }
        }
    }

    fun onAddShipmentTrackingClicked() {
        launch {
            triggerEvent(
                AddOrderShipmentTracking(
                    orderId = awaitOrder().id,
                    orderTrackingProvider = appPrefs.getSelectedShipmentTrackingProviderName(),
                    isCustomProvider = appPrefs.getIsSelectedShipmentTrackingProviderCustom()
                )
            )
        }
    }

    fun onNewShipmentTrackingAdded(shipmentTracking: OrderShipmentTracking) {
        launch {
            tracker.trackAddOrderTrackingTapped(
                awaitOrder().id,
                awaitOrder().status,
                shipmentTracking.trackingProvider
            )
            refreshShipmentTracking()
        }
    }

    fun refreshShipmentTracking() {
        launch {
            _shipmentTrackings.value = orderDetailRepository.getOrderShipmentTrackings(awaitOrder().id)
        }
    }

    fun onShippingLabelRefunded() {
        launch {
            fetchOrderShippingLabelsAsync().await()
            displayOrderDetails()
        }
    }

    fun onShippingLabelsPurchased() {
        launch {
            // Refresh UI from the database, as new labels are cached by FluxC after the purchase,
            // if for any reason, the order wasn't found, refetch it
            orderDetailRepository.getOrderById(navArgs.orderId)?.let {
                _order.value = it
                displayOrderDetails()
            } ?: fetchOrder(true)
        }
    }

    fun onOrderItemRefunded() {
        launch { fetchOrder(false) }
    }

    fun onOrderStatusChanged(updateSource: OrderStatusUpdateSource) {
        launch {
            tracker.trackOrderStatusChanged(awaitOrder().id, awaitOrder().status.value, updateSource.newStatus)
        }

        val snackbarMessage = when (updateSource) {
            is OrderStatusUpdateSource.FullFillScreen -> string.order_fulfill_completed
            else -> string.order_status_updated
        }

        triggerEvent(
            ShowUndoSnackbar(
                message = resourceProvider.getString(snackbarMessage),
                undoAction = {
                    updateOrderStatus(updateSource.oldStatus)
                },
            )
        )

        updateOrderStatus(updateSource.newStatus)
    }

    fun onNewOrderNoteAdded(orderNote: OrderNote) {
        val orderNotes = _orderNotes.value?.toMutableList() ?: mutableListOf()
        orderNotes.add(0, orderNote)
        _orderNotes.value = orderNotes
    }

    fun onDeleteShipmentTrackingClicked(trackingNumber: String) {
        if (networkStatus.isConnected()) {
            launch {
                orderDetailRepository.getOrderShipmentTrackingByTrackingNumber(
                    awaitOrder().id,
                    trackingNumber
                )?.let { deletedShipmentTracking ->
                    val shipmentTrackings = _shipmentTrackings.value?.toMutableList() ?: mutableListOf()
                    shipmentTrackings.remove(deletedShipmentTracking)
                    _shipmentTrackings.value = shipmentTrackings

                    triggerEvent(
                        ShowUndoSnackbar(
                            message = resourceProvider.getString(string.order_shipment_tracking_delete_snackbar_msg),
                            undoAction = { onDeleteShipmentTrackingReverted(deletedShipmentTracking) },
                            dismissAction = object : Snackbar.Callback() {
                                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                                    super.onDismissed(transientBottomBar, event)
                                    if (event != DISMISS_EVENT_ACTION) {
                                        // delete the shipment only if user has not clicked on the undo snackbar
                                        deleteOrderShipmentTracking(deletedShipmentTracking)
                                    }
                                }
                            }
                        )
                    )
                }
            }
        } else {
            triggerEvent(ShowSnackbar(string.offline_error))
        }
    }

    private fun onDeleteShipmentTrackingReverted(shipmentTracking: OrderShipmentTracking) {
        val shipmentTrackings = _shipmentTrackings.value?.toMutableList() ?: mutableListOf()
        shipmentTrackings.add(shipmentTracking)
        _shipmentTrackings.value = shipmentTrackings
    }

    private fun deleteOrderShipmentTracking(shipmentTracking: OrderShipmentTracking) {
        launch {
            val onOrderChanged = orderDetailRepository.deleteOrderShipmentTracking(
                navArgs.orderId,
                shipmentTracking.toDataModel()
            )
            if (!onOrderChanged.isError) {
                tracker.trackOrderTrackingDeleteSucceeded()
                triggerEvent(ShowSnackbar(string.order_shipment_tracking_delete_success))
            } else {
                tracker.trackOrderTrackingDeleteFailed(onOrderChanged.error)
                onDeleteShipmentTrackingReverted(shipmentTracking)
                triggerEvent(ShowSnackbar(string.order_shipment_tracking_delete_error))
            }
        }
    }

    private fun updateOrderStatus(newStatus: String) {
        if (networkStatus.isConnected()) {
            launch {
                orderDetailRepository.updateOrderStatus(awaitOrder().id, newStatus)
                    .collect { result ->
                        reloadOrderDetails()
                        when (result) {
                            is OptimisticUpdateResult -> {
                                // no-op. We reload order details in any case
                            }

                            is RemoteUpdateResult -> {
                                if (result.event.isError) {
                                    triggerEvent(ShowSnackbar(string.order_error_update_general))
                                    tracker.trackOrderStatusChangeFailed(result.event.error)
                                } else {
                                    tracker.trackOrderStatusChangeSucceeded()
                                }
                            }
                        }
                    }
            }
        } else {
            triggerEvent(ShowSnackbar(string.offline_error))
        }
    }

    fun onShippingLabelNoticeTapped() {
        triggerEvent(ViewCreateShippingLabelInfo)
    }

    fun onCreateShippingLabelButtonTapped(shipmentId: Int? = null) {
        tracker.trackShippingLabelTapped()
        launch {
            if (isRevampWooShippingEnabled()) {
                triggerEvent(StartWooShippingLabelCreationFlow(awaitOrder().id, shipmentId))
            } else {
                triggerEvent(StartShippingLabelCreationFlow(awaitOrder().id))
            }
        }
    }

    fun onMarkOrderCompleteButtonTapped() {
        tracker.trackMarkOrderAsCompleteTapped()
        launch {
            triggerEvent(ViewOrderFulfillInfo(awaitOrder().id))
        }
    }

    fun onViewOrderedAddonButtonTapped(itemId: Long) {
        val orderItem = viewState.orderInfo?.order?.items?.firstOrNull { it.itemId == itemId } ?: return
        tracker.trackViewAddonsTapped()
        triggerEvent(
            ViewOrderedAddons(
                navArgs.orderId,
                orderItem.itemId,
                orderItem.productId
            )
        )
    }

    fun onEditCustomerNoteClicked() {
        launch {
            triggerEvent(EditCustomerNote(awaitOrder().id))
        }
    }

    fun onEditShippingAddressClicked() {
        launch {
            triggerEvent(EditShippingAddress(awaitOrder().shippingAddress))
        }
    }

    fun onEditBillingAddressClicked() {
        launch {
            triggerEvent(EditBillingAddress(awaitOrder().billingAddress))
        }
    }

    fun onBillingExpandedChanged(isExpanded: Boolean) {
        tracker.trackCustomerBillingExpanded(isExpanded)
    }

    fun onEmailCustomerClicked() {
        launch {
            val order = awaitOrder()
            val email = order.billingAddress.email
            if (email.isEmpty()) return@launch
            tracker.trackCustomerEmailTapped()
            triggerEvent(CustomerAction.EmailCustomer(order, email))
        }
    }

    fun onCallCustomerClicked() {
        triggerPhoneContactAction(PhoneContactOption.CALL) { order, phone -> CustomerAction.CallCustomer(order, phone) }
    }

    fun onMessageCustomerClicked() {
        triggerPhoneContactAction(PhoneContactOption.SMS) { order, phone -> CustomerAction.SmsCustomer(order, phone) }
    }

    fun onWhatsAppCustomerClicked() {
        triggerPhoneContactAction(PhoneContactOption.WHATSAPP) { _, phone -> CustomerAction.OpenWhatsApp(phone) }
    }

    fun onTelegramCustomerClicked() {
        triggerPhoneContactAction(PhoneContactOption.TELEGRAM) { _, phone -> CustomerAction.OpenTelegram(phone) }
    }

    fun onViewCustomerOrdersClicked() {
        launch {
            val customerId = awaitOrder().customer?.customerId?.takeIf { it > 0 } ?: return@launch
            triggerEvent(CustomerAction.ViewCustomerOrders(customerId))
        }
    }

    fun onProductTapped() {
        tracker.trackOrderProductTapped()
    }

    fun onCopyTrackingNumberClicked() {
        tracker.trackShipmentTrackingCopy()
    }

    fun onTrackShipmentClicked() {
        tracker.trackShipmentTrackingTrack()
    }

    private fun triggerPhoneContactAction(
        option: PhoneContactOption,
        actionFactory: (Order, String) -> CustomerAction,
    ) {
        launch {
            val order = awaitOrder()
            val phone = order.billingAddress.phone
            if (phone.isEmpty()) return@launch
            tracker.trackCustomerPhoneOptionTapped(option)
            triggerEvent(actionFactory(order, phone))
        }
    }

    fun onTrashOrderClicked() {
        triggerEvent(
            MultiLiveEvent.Event.ShowDialog(
                messageId = string.order_detail_trash_order_dialog_message,
                positiveButtonId = string.order_detail_move_to_trash,
                positiveBtnAction = { _, _ ->
                    analyticsTracker.track(AnalyticsEvent.ORDER_DETAIL_TRASH_TAPPED)
                    triggerEvent(TrashOrder(navArgs.orderId))
                },
                negativeButtonId = string.cancel
            )
        )
    }

    private suspend fun updateOrderState(isVirtualOrder: Boolean) {
        val order = awaitOrder()
        val orderStatus = orderDetailRepository.getOrderStatus(order.status.value)
        viewState = viewState.copy(
            orderInfo = OrderDetailViewState.OrderInfo(
                order = order,
                isVirtualOrder = isVirtualOrder,
                receiptButtonStatus = if (paymentReceiptHelper.isReceiptAvailable(order.id) && order.isOrderPaid) {
                    OrderDetailViewState.ReceiptButtonStatus.Visible
                } else {
                    OrderDetailViewState.ReceiptButtonStatus.Hidden
                }
            ),
            orderStatus = orderStatus,
            toolbarTitle = resourceProvider.getString(
                string.orderdetail_orderstatus_ordernum, order.number
            ),
        )
    }

    private fun loadOrderNotes() {
        launch {
            _orderNotes.value = orderDetailRepository.getOrderNotes(navArgs.orderId)
        }
    }

    private fun fetchOrderAsync() = async {
        val fetchedOrder = orderDetailRepository.fetchOrderById(navArgs.orderId)
        waitingTimeTracker.onLoaded(LoadCondition.ORDER_FETCHED)
        if (fetchedOrder != null) {
            _order.value = fetchedOrder
            loadMissingStateNames(fetchedOrder)
            fetchOrderProducts()
        } else {
            triggerEvent(ShowSnackbar(string.order_error_fetch_generic))
        }
    }

    private fun loadMissingStateNames(order: Order) = launch {
        if (fetchMissingStateNames(listOf(order.billingAddress, order.shippingAddress))) {
            reloadOrderDetails()
        }
    }

    private fun fetchOrderNotesAsync() = async {
        if (!orderDetailRepository.fetchOrderNotes(navArgs.orderId)) {
            triggerEvent(ShowSnackbar(string.order_error_fetch_notes_generic))
        }
        waitingTimeTracker.onLoaded(LoadCondition.NOTES_FETCHED)
    }

    private suspend fun loadOrderRefunds(): ListInfo<Refund> {
        return ListInfo(list = orderDetailRepository.getOrderRefunds(navArgs.orderId))
    }

    private suspend fun loadOrderProducts(
        refunds: ListInfo<Refund>
    ): ListInfo<OrderProduct> {
        val products = refunds.list.getNonRefundedProducts(awaitOrder().items)
        checkAddonAvailability(products)
        val orderProducts = orderProductMapper.toOrderProducts(_productList.value ?: emptyList(), products)
        return ListInfo(isVisible = orderProducts.isNotEmpty(), list = orderProducts)
    }

    private suspend fun trackProductsLoaded(orderProducts: List<OrderProduct>) {
        if (orderProducts.isEmpty()) return
        val ids = orderProducts.map { orderProduct -> orderProduct.product.productId }
        val productTypes = orderDetailRepository.getUniqueProductTypes(ids)
        val hasAddons = orderProducts.any { orderProduct -> orderProduct.product.containsAddons }
        tracker.trackProductsLoaded(awaitOrder().id, productTypes, hasAddons)
    }

    private suspend fun checkAddonAvailability(products: List<Order.Item>) {
        products.forEach { it.containsAddons = addonsRepository.containsAddonsFrom(it) }
    }

    // the database might be missing certain products, so we need to fetch the ones we don't have
    private suspend fun fetchOrderProducts() {
        val productIds = awaitOrder().getProductIds()
        val numLocalProducts = orderDetailRepository.getProductCountForOrder(productIds)
        if (numLocalProducts != awaitOrder().items.size) {
            orderDetailRepository.fetchProductsByRemoteIds(productIds)
        }
    }

    private fun fetchSLCreationEligibilityAsync() = async {
        val support = shippingPluginSupport.await()
        if (support.isWooShippingSupported()) {
            shippingLabelRepository.fetchShippingEligibility(selectedSite.get(), navArgs.orderId)
        } else if (support.isWooTaxLegacySupported()) {
            orderDetailRepository.fetchSLCreationEligibility(navArgs.orderId)
        }
        waitingTimeTracker.onLoaded(LoadCondition.PACKAGE_CREATION_ELIGIBLE_FETCHED)
    }

    private suspend fun loadShipmentTracking(
        shippingLabels: ListInfo<ShippingLabelModel>,
        isVirtualOrder: Boolean
    ): ListInfo<OrderShipmentTracking> {
        val trackingList = orderDetailRepository.getOrderShipmentTrackings(navArgs.orderId)
        return if (!appPrefs.isTrackingExtensionAvailable() || shippingLabels.isVisible || isVirtualOrder) {
            ListInfo(isVisible = false)
        } else {
            ListInfo(list = trackingList)
        }
    }

    private fun fetchOrderRefundsAsync() = async {
        orderDetailRepository.fetchOrderRefunds(navArgs.orderId)
        waitingTimeTracker.onLoaded(LoadCondition.REFUNDS_FETCHED)
    }

    private fun fetchShipmentTrackingAsync() = async {
        val plugin = pluginsInformation[WooCommerceStore.WooPlugin.WOO_SHIPMENT_TRACKING.pluginName]

        if (plugin == null || plugin.isOperational) {
            val result = orderDetailRepository.fetchOrderShipmentTrackingList(navArgs.orderId)
            appPrefs.setTrackingExtensionAvailable(result == SUCCESS)
        }

        waitingTimeTracker.onLoaded(LoadCondition.SHIPMENT_TRACKINGS_FETCHED)
    }

    private fun fetchShipmentsAsync() = async {
        if (isRevampWooShippingEnabled()) {
            shippingLabelRepository.fetchConfig(selectedSite.get(), navArgs.orderId)
        }
        waitingTimeTracker.onLoaded(LoadCondition.SHIPMENTS_FETCHED)
    }

    private fun fetchOrderShippingLabelsAsync() = async {
        if (shippingPluginSupport.await().isWooTaxLegacySupported()) {
            orderDetailRepository.fetchOrderShippingLabels(navArgs.orderId, isRevampWooShippingEnabled())
        }
        waitingTimeTracker.onLoaded(LoadCondition.SHIPPING_LABEL_FETCHED)
    }

    private fun fetchOrderSubscriptionsAsync() = async {
        val plugin = pluginsInformation[WooCommerceStore.WooPlugin.WOO_SUBSCRIPTIONS.pluginName]
        if (plugin != null && plugin.isOperational) {
            getOrderSubscriptions(navArgs.orderId).getOrNull()?.let { subscription ->
                _subscriptions.value = subscription
                if (subscription.isNotEmpty() && !isSubscriptionsShownTracked) {
                    isSubscriptionsShownTracked = true
                    tracker.trackOrderDetailsSubscriptionsShown()
                }
            }
        }
        waitingTimeTracker.onLoaded(LoadCondition.SUBSCRIPTIONS_FETCHED)
    }

    private suspend fun loadWooShippingShipments(): ListInfo<ShipmentUIModel> {
        if (!isRevampWooShippingEnabled() ||
            eligibilityDataStore.observeEligibility(navArgs.orderId).first() != true
        ) {
            return ListInfo(isVisible = false)
        }

        return ListInfo(isVisible = true, list = getWooShippingShipments(awaitOrder()))
    }

    private suspend fun loadOrderShippingLabels(): ListInfo<ShippingLabelModel> {
        if (isRevampWooShippingEnabled()) return ListInfo(isVisible = false)
        orderDetailRepository.getOrderShippingLabels(navArgs.orderId)
            .map { it.toShippingLabelModel() }
            .fillProducts(awaitOrder().items)
            .whenNotNullNorEmpty { return ListInfo(list = it) }

        return ListInfo(isVisible = false)
    }

    private suspend fun displayProductAndShippingDetails(isVirtualOrder: Boolean) {
        val wooShippingShipments = loadWooShippingShipments()
        val shippingLabels = loadOrderShippingLabels()
        val shipmentTracking = loadShipmentTracking(shippingLabels, isVirtualOrder)
        val orderRefunds = loadOrderRefunds()
        val orderProducts = loadOrderProducts(orderRefunds)

        if (wooShippingShipments.isVisible && _wooShippingShipments.value.isNullOrEmpty()) {
            tracker.trackOrderEligibleForShippingLabelCreation(awaitOrder().status.value, true)
        }
        _wooShippingShipments.value = wooShippingShipments.let { if (it.isVisible) it.list else emptyList() }

        _shippingLabels.value = shippingLabels.let { if (it.isVisible) it.list else emptyList() }

        if (orderProducts.isVisible) {
            _productList.value = orderProducts.list
        }

        if (orderRefunds.isVisible) {
            _orderRefunds.value = orderRefunds.list
        }

        if (shipmentTracking.isVisible) {
            _shipmentTrackings.value = shipmentTracking.list
        }

        _shippingLineList.value = awaitOrder().shippingLines

        _orderAttributionInfo.value = orderDetailRepository.getOrderAttributionInfo(navArgs.orderId)
        _additionalCheckoutFields.value = orderDetailRepository.getAdditionalCheckoutFields(navArgs.orderId)

        val isOrderEligibleForLegacySLCreation = isOrderEligibleForLegacySLCreation()

        if (isOrderEligibleForLegacySLCreation &&
            viewState.isCreateShippingLabelButtonVisible != true &&
            viewState.isProductListMenuVisible != true
        ) {
            // we check against the viewstate to avoid sending the event multiple times
            // if the eligibility was cached, and we had the same value after re-fetching it
            tracker.trackOrderEligibleForShippingLabelCreation(awaitOrder().status.value, isRevampWooShippingEnabled())
        }

        viewState = viewState.copy(
            isCreateShippingLabelButtonVisible = isOrderEligibleForLegacySLCreation,
            isProductListMenuVisible = isOrderEligibleForLegacySLCreation && shippingLabels.isVisible,
            isShipmentTrackingAvailable = shipmentTracking.isVisible,
            isProductListVisible = orderProducts.isVisible,
            isAIThankYouNoteButtonShown = shouldShowThankYouNoteButton(
                hasVisibleProducts = orderProducts.isVisible
            )
        )
    }

    private suspend fun isOrderEligibleForLegacySLCreation() =
        !isRevampWooShippingEnabled() &&
            shippingPluginSupport.await().isSupported() &&
            orderDetailRepository.isOrderEligibleForSLCreation(awaitOrder().id)

    private suspend fun shouldShowThankYouNoteButton(hasVisibleProducts: Boolean) =
        selectedSite.getIfExists()?.isWPComAtomic == true &&
            awaitOrder().status == Order.Status.Completed &&
            hasVisibleProducts

    private fun displayCustomAmounts() {
        launch {
            _feeLineList.value = awaitOrder().feesLines
        }
    }

    private fun updateViewStateOnOrderChange() {
        launch {
            _order.collect { newOrder ->
                newOrder?.let {
                    val isVirtualOrder = hasVirtualProductsOnly(it)
                    viewState = viewState.copy(
                        orderInfo = viewState.orderInfo?.copy(
                            order = it,
                            isVirtualOrder = isVirtualOrder,
                        ) ?: OrderDetailViewState.OrderInfo(
                            it,
                            isVirtualOrder = isVirtualOrder,
                        )
                    )
                }
            }
        }
    }

    fun onCardReaderPaymentCompleted() {
        reloadOrderDetails()
    }

    private fun reloadOrderDetails() {
        launch {
            orderDetailRepository.getOrderById(navArgs.orderId)?.let {
                _order.value = it
            } ?: WooLog.w(T.ORDERS, "Order ${navArgs.orderId} not found in the database.")
            displayOrderDetails()
        }
    }

    suspend fun awaitOrder(): Order = _order.filterNotNull().first()

    fun onAIThankYouNoteButtonClicked() {
        launch {
            val orderRefunds = loadOrderRefunds()
            val orderProducts = loadOrderProducts(orderRefunds)

            val firstProductId = when (val first = orderProducts.list.first()) {
                is OrderProduct.GroupedProductItem -> first.product.productId
                is OrderProduct.ProductItem -> first.product.productId
            }

            val product = productDetailRepository.getProduct(firstProductId)
            product?.let {
                triggerEvent(
                    OrderNavigationTarget.AIThankYouNote(
                        customerName = awaitOrder().billingAddress.firstName,
                        productName = it.name,
                        productDescription = it.description
                    )
                )
            }
        }
    }

    fun showEmptyView() {
        viewState = viewState.copy(
            isOrderDetailEmpty = true,
            isRefreshing = false,
            isOrderDetailSkeletonShown = false,
            toolbarTitle = ""
        )
    }

    fun showLoadingView() {
        viewState = viewState.copy(
            isOrderDetailEmpty = false,
            isOrderDetailSkeletonShown = true
        )
    }

    fun onOrdersLoaded() {
        viewState = viewState.copy(
            isOrderDetailEmpty = false,
            isOrderDetailSkeletonShown = false
        )
    }

    fun onScreenStopped() = waitingTimeTracker.abort()

    private suspend fun isRevampWooShippingEnabled() = shippingPluginSupport.await().isWooShippingSupported()

    data class ListInfo<T>(val isVisible: Boolean = true, val list: List<T> = emptyList())
    data class TrashOrder(val orderId: Long) : MultiLiveEvent.Event()

    sealed class CustomerAction : MultiLiveEvent.Event() {
        data class EmailCustomer(val order: Order, val email: String) : CustomerAction()
        data class CallCustomer(val order: Order, val phone: String) : CustomerAction()
        data class SmsCustomer(val order: Order, val phone: String) : CustomerAction()
        data class OpenWhatsApp(val phone: String) : CustomerAction()
        data class OpenTelegram(val phone: String) : CustomerAction()
        data class ViewCustomerOrders(val customerId: Long) : CustomerAction()
    }

    private enum class LoadCondition {
        ORDER_FETCHED,
        SHIPMENTS_FETCHED,
        SHIPPING_LABEL_FETCHED,
        NOTES_FETCHED,
        REFUNDS_FETCHED,
        SHIPMENT_TRACKINGS_FETCHED,
        PACKAGE_CREATION_ELIGIBLE_FETCHED,
        SUBSCRIPTIONS_FETCHED,
    }

    companion object {
        private const val MAX_CONCURRENT_PRODUCT_IMAGE_LOOKUPS = 4
    }
}
