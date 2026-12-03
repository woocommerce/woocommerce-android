package com.woocommerce.android.ui.orders.list

import android.os.Parcelable
import android.view.View
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import androidx.paging.PagedList
import com.google.android.material.snackbar.Snackbar
import com.woocommerce.android.AppConstants
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.BuildConfig
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.ORDERS_LIST_AUTOMATIC_TIMEOUT_RETRY
import com.woocommerce.android.analytics.AnalyticsEvent.ORDERS_LIST_TOP_BANNER_TROUBLESHOOT_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_LIST_PRODUCT_BARCODE_SCANNING_TAPPED
import com.woocommerce.android.analytics.AnalyticsEvent.ORDER_LIST_WAITING_TIME_LOADED
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_HORIZONTAL_SIZE_CLASS
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IsScreenInTwoPaneLayout
import com.woocommerce.android.analytics.ScreenLoadTimeTracker
import com.woocommerce.android.analytics.deviceTypeToAnalyticsString
import com.woocommerce.android.extensions.NotificationReceivedEvent
import com.woocommerce.android.extensions.drop
import com.woocommerce.android.extensions.filter
import com.woocommerce.android.extensions.filterNotNull
import com.woocommerce.android.extensions.runWithContext
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.RequestResult.SUCCESS
import com.woocommerce.android.network.ConnectionChangeReceiver.ConnectionChangeEvent
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.NotificationChannelsHandler.NewOrderNotificationSoundStatus
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.barcodescanner.BarcodeScanningTracker
import com.woocommerce.android.ui.orders.OrderStatusUpdateSource
import com.woocommerce.android.ui.orders.creation.CodeScannerStatus
import com.woocommerce.android.ui.orders.creation.GoogleBarcodeFormatMapper.BarcodeFormat
import com.woocommerce.android.ui.orders.creation.ScanningSource
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.orders.filters.domain.GetSelectedOrderFiltersCount
import com.woocommerce.android.ui.orders.filters.domain.GetWCOrderListDescriptorWithFilters
import com.woocommerce.android.ui.orders.filters.domain.GetWCOrderListDescriptorWithFiltersAndSearchQuery
import com.woocommerce.android.ui.orders.list.OrderListViewModel.OrderListEvent.RetryLoadingOrders
import com.woocommerce.android.ui.orders.list.OrderListViewModel.OrderListEvent.ShowErrorSnack
import com.woocommerce.android.ui.orders.list.OrderListViewModel.OrderListEvent.ShowOrderFilters
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.util.ThrottleLiveData
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.viewmodel.LiveDataDelegate
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import com.woocommerce.android.widgets.WCEmptyView.EmptyViewType
import dagger.Lazy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode.MAIN
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.model.WCOrderListDescriptor
import org.wordpress.android.fluxc.model.WCOrderStatusModel
import org.wordpress.android.fluxc.model.list.PagedListWrapper
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkingMode
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.CoreOrderStatus
import org.wordpress.android.fluxc.store.ListStore
import org.wordpress.android.fluxc.store.ListStore.ListErrorType.PARSE_ERROR
import org.wordpress.android.fluxc.store.ListStore.ListErrorType.TIMEOUT_ERROR
import org.wordpress.android.fluxc.store.WCOrderStore
import org.wordpress.android.fluxc.store.WCOrderStore.OnOrderSummariesFetched
import java.util.Locale
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private const val EMPTY_VIEW_THROTTLE = 250L

typealias PagedOrdersList = PagedList<OrderListItemUIType>

@Suppress("LargeClass")
@HiltViewModel
class OrderListViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val dispatchers: CoroutineDispatchers,
    private val orderListRepository: OrderListRepository,
    private val orderDetailRepository: OrderDetailRepository,
    private val listStore: ListStore,
    private val networkStatus: NetworkStatus,
    private val dispatcher: Dispatcher,
    private val selectedSite: SelectedSite,
    private val resourceProvider: ResourceProvider,
    private val getWCOrderListDescriptorWithFilters: GetWCOrderListDescriptorWithFilters,
    private val getWCOrderListDescriptorWithFiltersAndSearchQuery: GetWCOrderListDescriptorWithFiltersAndSearchQuery,
    private val getSelectedOrderFiltersCount: GetSelectedOrderFiltersCount,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    private val barcodeScanningTracker: BarcodeScanningTracker,
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val appPrefs: AppPrefsWrapper,
    private val showTestNotification: ShowTestNotification,
    private val dateUtils: DateUtils,
    private val shouldUpdateOrdersList: ShouldUpdateOrdersList,
    private val observeOrdersListLastUpdate: ObserveOrdersListLastUpdate,
    private val dataSourceLazyProvider: Lazy<OrderListItemDataSource>,
) : ScopedViewModel(savedState), LifecycleOwner {
    companion object {
        const val BULK_UPDATE_COUNT_LIMIT = 100
        private const val KEY_GUEST_SEARCH_QUERY = "guest_search_query"
        private const val KEY_PENDING_BULK_UPDATE_ORDER_IDS = "pending_bulk_update_order_ids"
        private const val KEY_SELECTED_ORDER_IDS = "selected_order_ids"
        private const val MIN_SEARCH_QUERY_LENGTH = 3
    }

    private val lifecycleRegistry: LifecycleRegistry by lazy {
        LifecycleRegistry(this)
    }

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private val waitingTimeTracker = ScreenLoadTimeTracker(
        event = ORDER_LIST_WAITING_TIME_LOADED,
        conditions = setOf(LoadCondition.FIRST_PAGE),
        analyticsTracker = analyticsTracker
    )

    internal var ordersPagedListWrapper: PagedListWrapper<OrderListItemUIType>? = null
    internal var activePagedListWrapper: PagedListWrapper<OrderListItemUIType>? = null

    private val dataSource
        get() = dataSourceLazyProvider.get()

    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    @Suppress("OPT_IN_USAGE")
    val viewStateLiveData = LiveDataDelegate(savedState, ViewState(filterCount = getSelectedOrderFiltersCount()))
    internal var viewState by viewStateLiveData

    private val savedSelectedOrderIds = savedState.getStateFlow(
        scope = this,
        initialValue = linkedSetOf<Long>(),
        key = KEY_SELECTED_ORDER_IDS
    )
    val selectedOrderIds: StateFlow<Set<Long>> = savedSelectedOrderIds

    private val pendingBulkUpdateOrderIds = savedState.getStateFlow(
        scope = this,
        initialValue = linkedSetOf<Long>(),
        key = KEY_PENDING_BULK_UPDATE_ORDER_IDS
    )

    private val _pagedListData = MediatorLiveData<PagedOrdersList?>()
    val pagedListData: LiveData<PagedOrdersList?> = _pagedListData

    private val _isLoadingMore = MediatorLiveData<Boolean>()
    val isLoadingMore: LiveData<Boolean> = _isLoadingMore

    private val _isFetchingFirstPage = MediatorLiveData<Boolean>()
    val isFetchingFirstPage: LiveData<Boolean> = _isFetchingFirstPage

    private val _orderStatusOptions = MutableLiveData<Map<String, WCOrderStatusModel>>()
    val orderStatusOptions: LiveData<Map<String, WCOrderStatusModel>> = _orderStatusOptions

    private val _orderListContentRevision = MutableStateFlow(0L)
    val orderListContentRevision: StateFlow<Long> = _orderListContentRevision

    private val _isEmpty = MediatorLiveData<Boolean>()
    val isEmpty: LiveData<Boolean> = _isEmpty

    val orderId: LiveData<Long> = savedState.getLiveData<Long>("orderId")

    private val _emptyViewType: ThrottleLiveData<EmptyViewType?> by lazy {
        ThrottleLiveData(
            offset = EMPTY_VIEW_THROTTLE,
            coroutineScope = this,
            mainDispatcher = dispatchers.main,
            backgroundDispatcher = dispatchers.computation
        )
    }
    val emptyViewType: LiveData<EmptyViewType?> = _emptyViewType

    private var activeWCOrderListDescriptor: WCOrderListDescriptor? = null
    private var isOrderListPresentationSuppressed = false

    private var dismissListErrors = false
    private var searchJob: Job? = null

    /**
     * The query the guest-orders filter was activated for. Restored searches use this to keep the
     * guest filter active as long as the query hasn't changed.
     */
    private var guestSearchQuery: String?
        get() = savedState[KEY_GUEST_SEARCH_QUERY]
        set(value) {
            savedState[KEY_GUEST_SEARCH_QUERY] = value
        }

    private var _lastUpdateOrdersList = MutableStateFlow<Long?>(null)
    val lastUpdateOrdersList: LiveData<String?> = _lastUpdateOrdersList
        .map { lastUpdateMillis ->
            if (lastUpdateMillis == null) return@map null
            String.format(
                Locale.getDefault(),
                resourceProvider.getString(R.string.last_update),
                dateUtils.getDateOrTimeFromMillis(lastUpdateMillis)
            )
        }.asLiveData()

    fun isSelecting() = selectedOrderIds.value.isNotEmpty()

    internal fun onOrderActivated(orderId: Long): OrderActivation {
        return if (isSelecting()) {
            toggleOrderSelection(orderId)
            OrderActivation.SELECTION_CHANGED
        } else {
            OrderActivation.OPEN_DETAIL
        }
    }

    init {
        waitingTimeTracker.start()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        lifecycleRegistry.currentState = Lifecycle.State.STARTED

        EventBus.getDefault().register(this)
        dispatcher.register(this)

        launch {
            // Populate any cached order status options immediately since we use this
            // value in many different places in the order list view.
            _orderStatusOptions.value = orderListRepository.getCachedOrderStatusOptions()

            _emptyViewType.value = EmptyViewType.ORDER_LIST_LOADING
            if (selectedSite.exists()) {
                loadOrders()
            } else {
                WooLog.w(
                    WooLog.T.ORDERS,
                    "Order list can't fetch site plugins, no selected site " +
                        "- siteId ${selectedSite.getSelectedSiteId()}$"
                )
            }
        }

        displayOrdersBannerOrJitm()

        isFetchingFirstPage.filter { !it }
            .observeForever {
                // When first page is fetched
                waitingTimeTracker.onLoaded(LoadCondition.FIRST_PAGE)
                checkChaChingSoundSettings()
            }
    }

    fun loadOrders() {
        if (viewState.isSearching) {
            cancelPendingSearch()
            if (viewState.searchQuery.length < MIN_SEARCH_QUERY_LENGTH) {
                clearOrderListPresentation()
                return
            }
            executeSearch(viewState.searchQuery, shouldTrackSearch = false)
            return
        }

        val listDescriptor = getWCOrderListDescriptorWithFilters()
        // When filters haven't changed (e.g. returning from order detail), avoid recreating the
        // PagedListWrapper — clearing/re-binding its LiveData sources causes the list to flash.
        if (listDescriptor == activeWCOrderListDescriptor && ordersPagedListWrapper != null) {
            restoreClearedOrderListPresentation()
            launch {
                if (shouldUpdateOrdersList(listDescriptor)) {
                    fetchOrdersAndOrderDependencies()
                }
            }
            return
        }
        activeWCOrderListDescriptor = listDescriptor
        val pagedListWrapper = listStore.getList(listDescriptor, dataSource, lifecycle)
        ordersPagedListWrapper = pagedListWrapper
        viewState = viewState.copy(
            filterCount = getSelectedOrderFiltersCount(),
            isErrorFetchingDataBannerVisible = false
        )
        activatePagedListWrapper(
            pagedListWrapper = pagedListWrapper,
            shouldRetry = true
        )
        val listId = listDescriptor.uniqueIdentifier.value
        launch {
            if (shouldUpdateOrdersList(listDescriptor)) {
                fetchOrdersAndOrderDependencies()
            } else {
                // List is displayed from cache
                waitingTimeTracker.onLoaded(LoadCondition.FIRST_PAGE)
            }
            observeOrdersListLastUpdate(listId).collect {
                _lastUpdateOrdersList.value = it
            }
        }
    }

    private fun restoreClearedOrderListPresentation() {
        isOrderListPresentationSuppressed = false
        if (_pagedListData.value != null) return

        ordersPagedListWrapper?.let { wrapper ->
            wrapper.data.value?.let { _pagedListData.value = it }
            createAndPostEmptyViewType(wrapper)
        }
    }

    fun onSearchOpened() {
        if (viewState.isSearching) return

        analyticsTracker.track(AnalyticsEvent.ORDERS_LIST_MENU_SEARCH_TAPPED)
        viewState = viewState.copy(isSearching = true)
        clearOrderListPresentation()
    }

    fun onSearchQueryChanged(query: String) {
        if (!viewState.isSearching) return

        if (query.isEmpty()) {
            onSearchCleared()
            return
        }

        viewState = viewState.copy(searchQuery = query)
        cancelPendingSearch()
        if (query.length < MIN_SEARCH_QUERY_LENGTH) {
            clearOrderListPresentation()
            return
        }

        searchJob = launch {
            delay(AppConstants.SEARCH_TYPING_DELAY_MS)
            if (viewState.isSearching && viewState.searchQuery == query) {
                executeSearch(query, shouldTrackSearch = true)
            }
        }
    }

    fun onSearchSubmitted(query: String) {
        if (!viewState.isSearching) return

        cancelPendingSearch()
        viewState = viewState.copy(searchQuery = query)
        if (query.isEmpty()) {
            onSearchCleared()
        } else {
            executeSearch(query, shouldTrackSearch = true)
        }
    }

    fun onSearchCleared() {
        cancelPendingSearch()
        guestSearchQuery = null
        viewState = viewState.copy(searchQuery = "")
        loadOrders()
    }

    fun onSearchClosed() {
        cancelPendingSearch()
        guestSearchQuery = null
        viewState = viewState.copy(
            isSearching = false,
            searchQuery = ""
        )
        loadOrders()
    }

    private fun executeSearch(
        searchQuery: String,
        searchGuestOrders: Boolean = false,
        shouldTrackSearch: Boolean
    ) {
        clearOrderListPresentation()
        val sanitizedQuery = sanitizeSearchQuery(searchQuery)
        val isGuestSearch = searchGuestOrders || sanitizedQuery == guestSearchQuery
        guestSearchQuery = sanitizedQuery.takeIf { isGuestSearch }
        val listDescriptor = getWCOrderListDescriptorWithFiltersAndSearchQuery(
            searchQuery = sanitizedQuery,
            searchGuestOrders = isGuestSearch
        )
        activeWCOrderListDescriptor = listDescriptor
        val pagedListWrapper = listStore.getList(listDescriptor, dataSource, lifecycle)
        activatePagedListWrapper(pagedListWrapper, isFirstInit = true)
        if (shouldTrackSearch) {
            analyticsTracker.track(
                AnalyticsEvent.ORDERS_LIST_SEARCH,
                mapOf(AnalyticsTracker.KEY_SEARCH to searchQuery)
            )
        }
    }

    private fun cancelPendingSearch() {
        searchJob?.cancel()
        searchJob = null
    }

    private fun clearOrderListPresentation() {
        isOrderListPresentationSuppressed = true
        _pagedListData.value = null
        _emptyViewType.value = null
    }

    /**
     * Called from the search empty view when the query matches the Guest label shown on order rows.
     * That label is not stored on guest orders, so a text search can't find them — re-submit the
     * search as an explicit guest-orders filter instead.
     */
    fun onSearchGuestOrdersClicked() {
        cancelPendingSearch()
        executeSearch(
            searchQuery = viewState.searchQuery,
            searchGuestOrders = true,
            shouldTrackSearch = false
        )
    }

    fun changeTroubleshootingBannerVisibility(show: Boolean) {
        viewState = viewState.copy(
            shouldDisplayTroubleshootingBanner = show,
        )
    }

    /**
     * Removes the `#` from the start of the search keyword, if present.
     *
     *  This allows searching for an order with `#123` and getting the results for order `123`.
     *  See https://github.com/woocommerce/woocommerce-android/issues/2621
     *
     */
    private fun sanitizeSearchQuery(searchQuery: String): String {
        if (searchQuery.startsWith("#")) {
            return searchQuery.drop(1)
        }
        return searchQuery
    }

    /**
     * Refresh the active order list with fresh data from the API as well as refresh order status
     * options and payment gateways if the network is available.
     */
    fun fetchOrdersAndOrderDependencies() {
        if (networkStatus.isConnected()) {
            viewState = viewState.copy(isErrorFetchingDataBannerVisible = false)
            launch(dispatchers.main) {
                activePagedListWrapper?.fetchFirstPage()
                fetchOrderStatusOptions()
                fetchPaymentGateways()
            }
        } else {
            viewState = viewState.copy(isRefreshPending = true, isErrorFetchingDataBannerVisible = false)
            showOfflineSnack()
        }
    }

    fun onPullToRefresh() {
        analyticsTracker.track(AnalyticsEvent.ORDERS_LIST_PULLED_TO_REFRESH)
        fetchOrdersAndOrderDependencies()
    }

    /**
     * Fetch payment gateways so they are available for order refunds later
     */
    suspend fun fetchPaymentGateways() {
        if (networkStatus.isConnected() && !viewState.arePaymentGatewaysFetched) {
            when (orderListRepository.fetchPaymentGateways()) {
                SUCCESS -> {
                    viewState = viewState.copy(arePaymentGatewaysFetched = true)
                }

                else -> {
                    /* do nothing */
                }
            }
        }
    }

    /**
     * Refresh the order count by order status list with fresh data from the API
     */
    fun fetchOrderStatusOptions() {
        launch(dispatchers.main) {
            // Fetch and load order status options
            when (orderListRepository.fetchOrderStatusOptionsFromApi()) {
                SUCCESS -> _orderStatusOptions.value = orderListRepository.getCachedOrderStatusOptions()
                else -> {
                    /* do nothing */
                }
            }
        }
    }

    fun onScanClicked() {
        trackScanClickedEvent()
        triggerEvent(OrderListEvent.OpenBarcodeScanningFragment)
    }

    private fun trackScanClickedEvent() {
        analyticsTracker.track(ORDER_LIST_PRODUCT_BARCODE_SCANNING_TAPPED)
    }

    fun trackConnectivityTroubleshootClicked() {
        analyticsTracker.track(ORDERS_LIST_TOP_BANNER_TROUBLESHOOT_TAPPED)
    }

    fun onHardwareBarcodeScanned(status: CodeScannerStatus.Success) {
        triggerEvent(OrderListEvent.OnBarcodeScanned(status.code, status.format))
    }

    fun handleBarcodeScannedStatus(status: CodeScannerStatus) {
        when (status) {
            is CodeScannerStatus.Failure -> {
                barcodeScanningTracker.trackScanFailure(
                    ScanningSource.ORDER_LIST,
                    status.type
                )
                triggerEvent(
                    OrderListEvent.OnAddingProductViaScanningFailed(
                        R.string.order_list_barcode_scanning_scanning_failed
                    ) {
                        triggerEvent(OrderListEvent.OpenBarcodeScanningFragment)
                    }
                )
            }

            is CodeScannerStatus.Success -> {
                barcodeScanningTracker.trackSuccess(ScanningSource.ORDER_LIST)
                triggerEvent(
                    OrderListEvent.OnBarcodeScanned(status.code, status.format)
                )
            }

            CodeScannerStatus.NotFound -> {
                // do nothing
            }
        }
    }

    /**
     * Track user clicked to open an order and the status of that order, along with some
     * data about the order custom fields
     */
    fun trackOrderClickEvent(orderId: Long, orderStatus: String, isTwoPaneLayout: Boolean) {
        AnalyticsTracker.track(
            AnalyticsEvent.ORDER_OPEN,
            mapOf(
                AnalyticsTracker.KEY_ID to orderId,
                AnalyticsTracker.KEY_STATUS to orderStatus,
                KEY_HORIZONTAL_SIZE_CLASS to getScreenSizeClassNameForAnalytics(isTwoPaneLayout)
            )
        )
    }

    private fun getScreenSizeClassNameForAnalytics(isTwoPaneLayout: Boolean) =
        IsScreenInTwoPaneLayout(isTwoPaneLayout).deviceTypeToAnalyticsString

    /**
     * Activates the provided list by first removing the LiveData sources for the active list,
     * then creating new LiveData sources for the provided [pagedListWrapper] and setting it as
     * the active list. If [isFirstInit] is true, then this [pagedListWrapper] is freshly created
     * so we'll need to call `fetchOrdersAndOrderDependencies` to initialize it.
     */
    private fun activatePagedListWrapper(
        pagedListWrapper: PagedListWrapper<OrderListItemUIType>,
        isFirstInit: Boolean = false,
        shouldRetry: Boolean = false
    ) {
        // This flag is used to ensure that we only retry the first time a timeout happens
        var noTimeoutHappened = true

        isOrderListPresentationSuppressed = false

        // Clear any of the data sources assigned to the current wrapper, then
        // create a new one.
        clearLiveDataSources(this.activePagedListWrapper)

        listenToEmptyViewStateLiveData(pagedListWrapper)

        _pagedListData.addSource(pagedListWrapper.data) { pagedList ->
            if (isOrderListPresentationSuppressed) return@addSource

            viewState = viewState.copy(isBulkUpdating = false)
            pagedList?.let {
                displayOrdersBannerOrJitm()
                _pagedListData.value = it
            }
        }
        _isFetchingFirstPage.addSource(pagedListWrapper.isFetchingFirstPage) {
            _isFetchingFirstPage.value = it
        }
        _isEmpty.addSource(pagedListWrapper.isEmpty) {
            _isEmpty.value = it
        }
        _isLoadingMore.addSource(pagedListWrapper.isLoadingMore) {
            _isLoadingMore.value = it
        }

        pagedListWrapper.listError
            .filter { !dismissListErrors }
            .filterNotNull()
            .observe(this) { error ->
                when (error.type) {
                    PARSE_ERROR -> {
                        viewState = viewState.copy(
                            isErrorFetchingDataBannerVisible = true,
                        )
                    }

                    TIMEOUT_ERROR -> {
                        when {
                            shouldRetry && noTimeoutHappened -> {
                                analyticsTracker.track(ORDERS_LIST_AUTOMATIC_TIMEOUT_RETRY)
                                triggerEvent(RetryLoadingOrders)
                            }

                            else -> changeTroubleshootingBannerVisibility(show = true)
                        }
                        noTimeoutHappened = false
                    }

                    else -> triggerEvent(ShowErrorSnack(R.string.orderlist_error_fetch_generic))
                }
            }
        this.activePagedListWrapper = pagedListWrapper

        if (isFirstInit) {
            fetchOrdersAndOrderDependencies()
        } else {
            pagedListWrapper.invalidateData()
        }
    }

    private fun displayOrdersBannerOrJitm() {
        viewModelScope.launch {
            when {
                !viewState.shouldDisplayTroubleshootingBanner -> {
                    viewState = viewState.copy(
                        jitmEnabled = true
                    )
                }
            }
        }
    }

    private fun clearLiveDataSources(pagedListWrapper: PagedListWrapper<OrderListItemUIType>?) {
        pagedListWrapper?.apply {
            _pagedListData.removeSource(data)
            _emptyViewType.removeSource(pagedListData)
            _emptyViewType.removeSource(isEmpty)
            _emptyViewType.removeSource(listError)
            _emptyViewType.removeSource(isFetchingFirstPage)
            _isEmpty.removeSource(isEmpty)
            _isFetchingFirstPage.removeSource(isFetchingFirstPage)
            _isLoadingMore.removeSource(isLoadingMore)

            _isFetchingFirstPage.value = false
            _isEmpty.value = false
            _isLoadingMore.value = false
        }
    }

    /**
     * Builds the function for handling empty view state scenarios and links the various [LiveData] feeds as
     * a source for the [_emptyViewType] LivData object.
     */
    private fun listenToEmptyViewStateLiveData(wrapper: PagedListWrapper<OrderListItemUIType>) {
        _emptyViewType.addSource(wrapper.isEmpty) { createAndPostEmptyViewType(wrapper) }
        _emptyViewType.addSource(wrapper.isFetchingFirstPage) { createAndPostEmptyViewType(wrapper) }
        _emptyViewType.addSource(wrapper.listError) { createAndPostEmptyViewType(wrapper) }
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    @Suppress("NestedBlockDepth", "ComplexMethod")
    fun createAndPostEmptyViewType(wrapper: PagedListWrapper<OrderListItemUIType>) {
        val isLoadingData = wrapper.isFetchingFirstPage.value ?: false ||
            wrapper.data.value == null
        val isListEmpty = wrapper.isEmpty.value ?: true
        val isError = wrapper.listError.value != null

        viewModelScope.launch {
            if (isOrderListPresentationSuppressed) {
                _emptyViewType.postValue(null)
                return@launch
            }

            val newEmptyViewType: EmptyViewType? = if (isListEmpty) {
                when {
                    isError -> EmptyViewType.NETWORK_ERROR
                    isLoadingData -> {
                        // don't show intermediate screen when loading search results
                        if (viewState.isSearching) {
                            null
                        } else {
                            EmptyViewType.ORDER_LIST_LOADING
                        }
                    }

                    viewState.isSearching && viewState.searchQuery.isNotEmpty() -> {
                        if (isGuestLabelSearch() && activeWCOrderListDescriptor?.customerId == null) {
                            EmptyViewType.SEARCH_RESULTS_GUEST
                        } else {
                            EmptyViewType.SEARCH_RESULTS
                        }
                    }

                    viewState.filterCount > 0 -> EmptyViewType.ORDER_LIST_FILTERED
                    else -> when {
                        !networkStatus.isConnected() -> EmptyViewType.NETWORK_OFFLINE
                        else -> EmptyViewType.ORDER_LIST
                    }
                }
            } else {
                null
            }
            _emptyViewType.postValue(newEmptyViewType)
        }
    }

    private fun isGuestLabelSearch(): Boolean =
        viewState.searchQuery.trim().equals(
            resourceProvider.getString(R.string.orderdetail_customer_name_default),
            ignoreCase = true
        )

    private fun showOfflineSnack() {
        // Network is not connected
        triggerEvent(ShowErrorSnack(R.string.offline_error))
    }

    fun onScreenStopped() = waitingTimeTracker.abort()

    override fun onCleared() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        clearLiveDataSources(activePagedListWrapper)
        EventBus.getDefault().unregister(this)
        dispatcher.unregister(this)
        orderListRepository.onCleanup()
        super.onCleared()
    }

    @Suppress("unused")
    @Subscribe(threadMode = MAIN)
    fun onEventMainThread(event: ConnectionChangeEvent) {
        if (event.isConnected) {
            // Refresh data now that a connection is active if needed
            if (viewState.isRefreshPending) {
                if (viewState.isSearching) {
                    activePagedListWrapper?.fetchFirstPage()
                }
                ordersPagedListWrapper?.fetchFirstPage()
            }
        } else {
            // Invalidate the list data so that orders that have not
            // yet been downloaded (the "loading" items) can be removed
            // from the current list view.
            if (viewState.isSearching) {
                activePagedListWrapper?.invalidateData()
            }
            ordersPagedListWrapper?.invalidateData()
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = MAIN)
    fun onNotificationReceived(event: NotificationReceivedEvent) {
        if (event.channel == NotificationChannelType.NEW_ORDER && viewState.isSearching) {
            activePagedListWrapper?.fetchFirstPage()
        }
    }

    @SuppressWarnings("unused")
    @Subscribe(threadMode = MAIN)
    fun onOrderSummariesFetched(event: OnOrderSummariesFetched) {
        fun WPAPINetworkingMode.toTrackingValue(): String {
            return when (this) {
                is WPAPINetworkingMode.ApplicationPasswords -> "app_passwords"
                is WPAPINetworkingMode.ApplicationPasswordsWithJetpack -> "app_passwords_with_jetpack"
                is WPAPINetworkingMode.JetpackTunnel -> "jetpack_tunnel"
            }
        }

        // Only track if this is not from a search query
        if (!event.listDescriptor.searchQuery.isNullOrEmpty()) {
            return
        }

        if (event.isError) {
            AnalyticsTracker.track(
                AnalyticsEvent.ORDER_LIST_LOAD_ERROR,
                errorType = event.error.type.name,
                errorContext = this::class.simpleName,
                errorDescription = event.error.message,
            )
        } else {
            launch {
                val totalDurationInSeconds = event.duration.toDouble() / 1_000
                val totalCompletedOrders = orderListRepository
                    .getCachedOrderStatusOptions()[CoreOrderStatus.COMPLETED.value]?.statusCount
                AnalyticsTracker.track(
                    AnalyticsEvent.ORDERS_LIST_LOADED,
                    mapOf(
                        AnalyticsTracker.KEY_TOTAL_DURATION to totalDurationInSeconds,
                        AnalyticsTracker.KEY_STATUS to event.listDescriptor.statusFilter,
                        AnalyticsTracker.KEY_TOTAL_COMPLETED_ORDERS to totalCompletedOrders,
                        "request_type" to event.networkingMode?.toTrackingValue()
                    )
                )
            }
        }
    }

    fun onFiltersButtonTapped() {
        AnalyticsTracker.track(AnalyticsEvent.ORDERS_LIST_VIEW_FILTER_OPTIONS_TAPPED)
        triggerEvent(ShowOrderFilters)
    }

    private fun updateOrderDisplayedStatus(orderId: Long, status: String) {
        val order = _pagedListData.value
            ?.firstOrNull { item ->
                item is OrderListItemUIType.OrderListItemUI && item.orderId == orderId
            } as? OrderListItemUIType.OrderListItemUI
            ?: return
        order.status = status
        _orderListContentRevision.value += 1
    }

    fun clearOrderId() {
        savedState["orderId"] = -1L
    }

    fun onSwipeToComplete(orderId: Long) {
        if (isSelecting()) return

        val order = _pagedListData.value
            ?.snapshot()
            ?.filterIsInstance<OrderListItemUIType.OrderListItemUI>()
            ?.firstOrNull { it.orderId == orderId }
            ?: return

        onSwipeStatusUpdate(
            OrderStatusUpdateSource.SwipeToCompleteGesture(
                orderId = order.orderId,
                oldStatus = order.status,
            )
        )
    }

    fun onSwipeStatusUpdate(gestureSource: OrderStatusUpdateSource.SwipeToCompleteGesture) {
        dismissListErrors = true

        AnalyticsTracker.track(
            AnalyticsEvent.ORDER_STATUS_CHANGE,
            mapOf(
                AnalyticsTracker.KEY_ID to gestureSource.orderId,
                AnalyticsTracker.KEY_FROM to gestureSource.oldStatus,
                AnalyticsTracker.KEY_TO to gestureSource.newStatus,
                AnalyticsTracker.KEY_FLOW to AnalyticsTracker.VALUE_FLOW_LIST
            )
        )

        optimisticUpdateOrderStatus(
            orderId = gestureSource.orderId,
            status = gestureSource.newStatus,
            onOptimisticSuccess = { swipeStatusUpdateOptimisticSuccess(gestureSource) },
            onFail = { swipeStatusUpdateFails(gestureSource) }
        )
    }

    private fun swipeStatusUpdateOptimisticSuccess(gestureSource: OrderStatusUpdateSource.SwipeToCompleteGesture) {
        val dismissAction = object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                super.onDismissed(transientBottomBar, event)
                if (event != DISMISS_EVENT_ACTION && event != DISMISS_EVENT_CONSECUTIVE) {
                    dismissListErrors = false
                }
            }
        }

        updateOrderDisplayedStatus(gestureSource.orderId, gestureSource.newStatus)
        triggerEvent(
            Event.ShowUndoSnackbar(
                message = resourceProvider.getString(
                    R.string.orderlist_mark_completed_success,
                    gestureSource.orderId
                ),
                undoAction = {
                    analyticsTracker.track(
                        AnalyticsEvent.ORDER_STATUS_CHANGE_UNDO,
                        mapOf(
                            AnalyticsTracker.KEY_ID to gestureSource.orderId,
                            AnalyticsTracker.KEY_FLOW to AnalyticsTracker.VALUE_FLOW_LIST
                        )
                    )
                    undoSwipeStatusUpdate(gestureSource)
                },
                dismissAction = dismissAction
            )
        )
    }

    private fun swipeStatusUpdateFails(gestureSource: OrderStatusUpdateSource.SwipeToCompleteGesture) {
        triggerEvent(
            OrderListEvent.ShowRetryErrorSnack(
                message = resourceProvider.getString(
                    R.string.orderlist_updating_order_error,
                    gestureSource.orderId
                ),
                retry = { onSwipeStatusUpdate(gestureSource) }
            )
        )
    }

    private fun undoSwipeStatusUpdate(gestureSource: OrderStatusUpdateSource.SwipeToCompleteGesture) {
        dismissListErrors = true
        optimisticUpdateOrderStatus(
            orderId = gestureSource.orderId,
            status = gestureSource.oldStatus,
            onOptimisticSuccess = {
                updateOrderDisplayedStatus(gestureSource.orderId, gestureSource.oldStatus)
            },
            onFail = {
                triggerEvent(
                    OrderListEvent.ShowRetryErrorSnack(
                        message = resourceProvider.getString(
                            R.string.orderlist_updating_order_error,
                            gestureSource.orderId
                        ),
                        retry = { undoSwipeStatusUpdate(gestureSource) }
                    )
                )
            },
            onSuccess = {
                dismissListErrors = false
            }
        )
    }

    private fun optimisticUpdateOrderStatus(
        orderId: Long,
        status: String,
        onOptimisticSuccess: () -> Unit = {},
        onFail: () -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        launch {
            orderDetailRepository.updateOrderStatus(orderId, status).collect { result ->
                when {
                    result is WCOrderStore.UpdateOrderResult.OptimisticUpdateResult -> onOptimisticSuccess()
                    result is WCOrderStore.UpdateOrderResult.RemoteUpdateResult && result.event.isError -> onFail()
                    result is WCOrderStore.UpdateOrderResult.RemoteUpdateResult && !result.event.isError -> onSuccess()
                }
            }
        }
    }

    private fun checkChaChingSoundSettings() {
        if (notificationChannelsHandler.checkNewOrderNotificationSound() == NewOrderNotificationSoundStatus.DISABLED &&
            !appPrefs.chaChingSoundIssueDialogDismissed
        ) {
            var shouldShowFallbackDialog = false
            analyticsTracker.track(AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_SHOWN)
            triggerEvent(
                Event.ShowDialog(
                    titleId = R.string.cha_ching_sound_issue_dialog_title,
                    messageId = R.string.cha_ching_sound_issue_dialog_message,
                    positiveButtonId = R.string.cha_ching_sound_issue_dialog_turn_on_sound,
                    negativeButtonId = R.string.cha_ching_sound_issue_dialog_keep_silent,
                    positiveBtnAction = { _, _ ->
                        shouldShowFallbackDialog = !recreateOrderNotificationChannel()
                    },
                    negativeBtnAction = { _, _ ->
                        analyticsTracker.track(AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_DISMISSED)
                        appPrefs.chaChingSoundIssueDialogDismissed = true
                    },
                    cancelable = false,
                    // WooDialog ignores a second dialog while the first one is still registered, so the fallback
                    // is shown once the first dialog has been dismissed
                    onDismiss = {
                        if (shouldShowFallbackDialog) showChaChingSoundFallbackDialog()
                    }
                )
            )
        }
    }

    private fun recreateOrderNotificationChannel(): Boolean {
        appPrefs.chaChingSoundIssueDialogDismissed = true
        notificationChannelsHandler.recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
        val isSoundRestored = notificationChannelsHandler.checkNewOrderNotificationSound() ==
            NewOrderNotificationSoundStatus.DEFAULT
        analyticsTracker.track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to "order_list",
                AnalyticsTracker.KEY_RESULT to if (isSoundRestored) {
                    AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_RESTORED
                } else {
                    AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_FAILED
                }
            )
        )
        if (isSoundRestored) {
            triggerEvent(
                Event.ShowActionStringSnackbar(
                    message = resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar),
                    actionText = resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar_action),
                    action = {
                        launch {
                            showTestNotification(
                                title = resourceProvider.getString(R.string.cha_ching_sound_test_notification_title),
                                message = resourceProvider.getString(
                                    R.string.cha_ching_sound_test_notification_message
                                ),
                                channelType = NotificationChannelType.NEW_ORDER,
                                dismissDelay = 10.seconds
                            )
                        }
                    }
                )
            )
        }
        return isSoundRestored
    }

    private fun showChaChingSoundFallbackDialog() {
        triggerEvent(
            Event.ShowDialog(
                titleId = R.string.cha_ching_sound_fallback_dialog_title,
                messageId = R.string.cha_ching_sound_fallback_dialog_message,
                positiveButtonId = R.string.cha_ching_sound_fallback_dialog_open_settings,
                negativeButtonId = R.string.cancel,
                positiveBtnAction = { _, _ ->
                    triggerEvent(
                        OrderListEvent.OpenNotificationChannelSettings(
                            with(notificationChannelsHandler) { NotificationChannelType.NEW_ORDER.getChannelId() }
                        )
                    )
                }
            )
        )
    }

    fun trashOrder(orderId: Long) {
        fun updateExcludedOrders(excludedOrderIds: List<Long>?) {
            val listDescriptor = activeWCOrderListDescriptor?.copy(
                excludedIds = excludedOrderIds?.takeIf { it.isNotEmpty() }
            ) ?: return
            activeWCOrderListDescriptor = listDescriptor
            val pagedListWrapper = listStore.getList(listDescriptor, dataSource, lifecycle)
            activatePagedListWrapper(pagedListWrapper)
        }

        fun excludeOrder() = updateExcludedOrders(
            excludedOrderIds = (activeWCOrderListDescriptor?.excludedIds ?: emptyList()) + orderId
        )

        fun cancelExcludingOrder() = updateExcludedOrders(activeWCOrderListDescriptor?.excludedIds?.minus(orderId))

        fun handleTrashing() {
            launch {
                orderListRepository
                    .trashOrder(orderId)
                    .onFailure { triggerEvent(ShowErrorSnack(R.string.orderlist_order_trashed_error)) }

                cancelExcludingOrder()
            }
        }

        excludeOrder()

        triggerEvent(
            Event.ShowUndoSnackbar(
                message = resourceProvider.getString(R.string.orderlist_order_trashed, orderId),
                undoAction = {
                    viewState = viewState.copy(restoredOrderIdPendingReveal = orderId)
                    cancelExcludingOrder()
                },
                dismissAction = object : Snackbar.Callback() {
                    override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                        if (event != DISMISS_EVENT_ACTION) {
                            handleTrashing()
                        }
                    }
                }
            )
        )
    }

    fun onRestoredOrderRevealHandled(orderId: Long) {
        if (viewState.restoredOrderIdPendingReveal != orderId) return

        viewState = viewState.copy(restoredOrderIdPendingReveal = null)
    }

    fun onOrderLongPressed(orderId: Long): Boolean {
        if (orderId in selectedOrderIds.value) return true

        return selectOrder(orderId)
    }

    fun toggleOrderSelection(orderId: Long): Boolean {
        if (orderId !in selectedOrderIds.value) {
            return selectOrder(orderId)
        }

        updateSelectedOrderIds(selectedOrderIds.value - orderId)
        return true
    }

    fun clearOrderSelection() {
        updateSelectedOrderIds(emptySet())
    }

    private fun selectOrder(orderId: Long): Boolean {
        if (selectedOrderIds.value.size >= BULK_UPDATE_COUNT_LIMIT) return false

        val updatedOrderIds = LinkedHashSet(selectedOrderIds.value).apply {
            add(orderId)
        }
        updateSelectedOrderIds(updatedOrderIds)
        if (updatedOrderIds.size == BULK_UPDATE_COUNT_LIMIT) {
            showMaximumBulkSelectionNotice()
        }
        return true
    }

    private fun updateSelectedOrderIds(orderIds: Collection<Long>) {
        val updatedOrderIds = LinkedHashSet(orderIds)
        val wasSelecting = isSelecting()
        if (updatedOrderIds == selectedOrderIds.value) return

        savedSelectedOrderIds.value = updatedOrderIds
        if (!wasSelecting && updatedOrderIds.isNotEmpty()) {
            analyticsTracker.track(AnalyticsEvent.ORDERS_LIST_BULK_UPDATE_SELECTION_ENABLED)
        }
    }

    private fun showMaximumBulkSelectionNotice() {
        val message = resourceProvider.getString(
            R.string.orderlist_bulk_update_maximum_reached,
            BULK_UPDATE_COUNT_LIMIT
        )
        triggerEvent(OrderListEvent.ShowSnackbarString(message))
    }

    fun onBulkUpdateStatusClicked() {
        val orderIds = selectedOrderIds.value
        if (orderIds.isEmpty()) return

        pendingBulkUpdateOrderIds.value = LinkedHashSet(orderIds)
        analyticsTracker.track(
            AnalyticsEvent.ORDERS_LIST_BULK_UPDATE_REQUESTED,
            mapOf(
                AnalyticsTracker.KEY_PROPERTY to AnalyticsTracker.VALUE_STATUS,
                AnalyticsTracker.KEY_SELECTED_ORDERS_COUNT to orderIds.size
            )
        )

        launch(dispatchers.io) {
            orderDetailRepository
                .getOrderStatusOptions().toTypedArray()
                .runWithContext(dispatchers.main) {
                    triggerEvent(
                        OrderListEvent.ShowUpdateStatusDialog(
                            currentStatus = "", // Intentionally set as empty string to show no status selected
                            orderStatusList = it
                        )
                    )
                }
        }
    }

    fun onBulkOrderStatusChanged(newStatus: Order.Status) {
        val orderIds = pendingBulkUpdateOrderIds.value.toList()
        pendingBulkUpdateOrderIds.value = linkedSetOf()
        if (networkStatus.isConnected()) {
            if (orderIds.isEmpty()) {
                val errorMessage = "Trying to bulk update order status but order Ids list is empty"
                trackBulkOrderUpdateFailure()
                if (BuildConfig.DEBUG) {
                    throw IllegalStateException(errorMessage)
                } else {
                    WooLog.e(WooLog.T.ORDERS, errorMessage)
                }
            } else {
                analyticsTracker.track(
                    AnalyticsEvent.ORDERS_LIST_BULK_UPDATE_CONFIRMED,
                    mapOf(
                        AnalyticsTracker.KEY_PROPERTY to AnalyticsTracker.VALUE_STATUS,
                        AnalyticsTracker.KEY_SELECTED_ORDERS_COUNT to orderIds.size
                    )
                )

                viewState = viewState.copy(isBulkUpdating = true)
                launch {
                    val result = orderListRepository.bulkUpdateOrderStatus(
                        orderIds = orderIds,
                        newStatus = newStatus
                    )

                    handleBulkUpdateResult(result)
                }
            }
        } else {
            trackBulkOrderUpdateFailure()
            triggerEvent(Event.ShowSnackbar(R.string.offline_error))
        }
        clearOrderSelection()
    }

    private fun handleBulkUpdateResult(result: BulkUpdateOrderResult) {
        when (result) {
            is BulkUpdateOrderResult.AllSuccess,
            is BulkUpdateOrderResult.PartialSuccess -> {
                // Prepare to show a success message after the list has been updated
                val observable = ordersPagedListWrapper?.data?.drop(1)
                observable?.observe(
                    this,
                    object : Observer<PagedOrdersList> {
                        override fun onChanged(value: PagedOrdersList) {
                            val message = when (result) {
                                is BulkUpdateOrderResult.AllSuccess -> resourceProvider.getString(
                                    R.string.orderlist_bulk_update_status_updated
                                )

                                is BulkUpdateOrderResult.PartialSuccess -> resourceProvider.getString(
                                    R.string.orderlist_bulk_update_result_partial_success,
                                    result.successCount,
                                    result.failureCount
                                )

                                is BulkUpdateOrderResult.AllFailed,
                                is BulkUpdateOrderResult.NoOrdersUpdated,
                                is BulkUpdateOrderResult.Error -> resourceProvider.getString(
                                    R.string.orderlist_bulk_update_status_updated
                                )
                            }
                            triggerEvent(OrderListEvent.ShowSnackbarString(message))
                            observable.removeObserver(this)
                        }
                    }
                )

                ordersPagedListWrapper?.fetchFirstPage()
                trackBulkOrderUpdateSuccess()
            }

            is BulkUpdateOrderResult.NoOrdersUpdated,
            is BulkUpdateOrderResult.AllFailed,
            is BulkUpdateOrderResult.Error -> {
                viewState = viewState.copy(isBulkUpdating = false)
                trackBulkOrderUpdateFailure()
                val messageRes = when (result) {
                    is BulkUpdateOrderResult.NoOrdersUpdated ->
                        R.string.orderlist_bulk_update_result_no_orders_updated

                    is BulkUpdateOrderResult.AllFailed -> R.string.orderlist_bulk_update_result_all_failed
                    is BulkUpdateOrderResult.Error -> R.string.error_generic
                    is BulkUpdateOrderResult.AllSuccess,
                    is BulkUpdateOrderResult.PartialSuccess -> R.string.error_generic
                }
                triggerEvent(Event.ShowSnackbar(messageRes))
            }
        }
    }

    private fun trackBulkOrderUpdateSuccess() {
        analyticsTracker.track(
            AnalyticsEvent.ORDERS_LIST_BULK_UPDATE_SUCCESS,
            mapOf(
                AnalyticsTracker.KEY_PROPERTY to AnalyticsTracker.VALUE_STATUS,
            )
        )
    }

    private fun trackBulkOrderUpdateFailure() {
        analyticsTracker.track(
            AnalyticsEvent.ORDERS_LIST_BULK_UPDATE_FAILURE,
            mapOf(
                AnalyticsTracker.KEY_PROPERTY to AnalyticsTracker.VALUE_STATUS,
            )
        )
    }

    sealed class OrderListEvent : Event() {
        data class ShowErrorSnack(@StringRes val messageRes: Int) : OrderListEvent()
        data class ShowSnackbarString(val message: String) : OrderListEvent()
        object ShowOrderFilters : OrderListEvent()
        data class OpenPurchaseCardReaderLink(
            val url: String,
            @StringRes val titleRes: Int,
        ) : OrderListEvent()

        data class ShowRetryErrorSnack(
            val message: String,
            val retry: View.OnClickListener
        ) : OrderListEvent()

        object OpenBarcodeScanningFragment : OrderListEvent()

        data class OnBarcodeScanned(
            val code: String,
            val barcodeFormat: BarcodeFormat
        ) : OrderListEvent()

        data class OnAddingProductViaScanningFailed(
            val message: Int,
            val retry: View.OnClickListener,
        ) : Event()

        data class VMKilledWhenScanningInProgress(@StringRes val message: Int) : Event()

        data object RetryLoadingOrders : OrderListEvent()

        data class OpenNotificationChannelSettings(val channelId: String) : OrderListEvent()

        data class ShowUpdateStatusDialog(
            val currentStatus: String,
            val orderStatusList: Array<Order.OrderStatus>
        ) : OrderListEvent() {
            override fun equals(other: Any?): Boolean {
                if (this === other) return true
                if (javaClass != other?.javaClass) return false

                other as ShowUpdateStatusDialog

                if (currentStatus != other.currentStatus) return false
                if (!orderStatusList.contentEquals(other.orderStatusList)) return false

                return true
            }

            override fun hashCode(): Int {
                var result = currentStatus.hashCode()
                result = 31 * result + orderStatusList.contentHashCode()
                return result
            }
        }
    }

    internal enum class OrderActivation {
        OPEN_DETAIL,
        SELECTION_CHANGED,
    }

    @Parcelize
    data class ViewState(
        val isRefreshPending: Boolean = false,
        val arePaymentGatewaysFetched: Boolean = false,
        val filterCount: Int = 0,
        val jitmEnabled: Boolean = false,
        val isErrorFetchingDataBannerVisible: Boolean = false,
        val shouldDisplayTroubleshootingBanner: Boolean = false,
        val isSearching: Boolean = false,
        val searchQuery: String = "",
        val isBulkUpdating: Boolean = false,
        val restoredOrderIdPendingReveal: Long? = null,
    ) : Parcelable {
        @IgnoredOnParcel
        val isFilteringActive = filterCount > 0
    }

    private enum class LoadCondition {
        FIRST_PAGE,
    }
}
