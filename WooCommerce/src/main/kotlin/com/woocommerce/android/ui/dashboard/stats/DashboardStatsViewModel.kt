package com.woocommerce.android.ui.dashboard.stats

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.DASHBOARD_STORE_TIMEZONE_DIFFER_FROM_DEVICE
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.extensions.offsetInHours
import com.woocommerce.android.model.DashboardWidget
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.analytics.ranges.toDashBoardTrackingGranularityString
import com.woocommerce.android.ui.dashboard.DashboardStatsUsageTracksEventEmitter
import com.woocommerce.android.ui.dashboard.DashboardTransactionLauncher
import com.woocommerce.android.ui.dashboard.DashboardViewModel
import com.woocommerce.android.ui.dashboard.DashboardViewModel.RefreshEvent
import com.woocommerce.android.ui.dashboard.data.StatsCustomDateRangeDataStore
import com.woocommerce.android.ui.dashboard.data.StatsRepository
import com.woocommerce.android.ui.dashboard.domain.DashboardDateRangeFormatter
import com.woocommerce.android.ui.dashboard.domain.ObserveLastUpdate
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.util.TimezoneProvider
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.commons.stats.StatsTimeRange
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.model.WCRevenueStatsModel
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.utils.putIfNotNull
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = DashboardStatsViewModel.Factory::class)
@Suppress("LongParameterList")
class DashboardStatsViewModel @AssistedInject constructor(
    savedStateHandle: SavedStateHandle,
    @Assisted private val parentViewModel: DashboardViewModel,
    private val selectedSite: SelectedSite,
    private val getStats: GetStats,
    private val statsRepository: StatsRepository,
    private val customDateRangeDataStore: StatsCustomDateRangeDataStore,
    getSelectedDateRange: GetSelectedRangeForDashboardStats,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val networkStatus: NetworkStatus,
    private val dashboardTransactionLauncher: DashboardTransactionLauncher,
    private val timezoneProvider: TimezoneProvider,
    private val observeLastUpdate: ObserveLastUpdate,
    private val wooCommerceStore: WooCommerceStore,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val dateRangeFormatter: DashboardDateRangeFormatter,
    val usageTracksEventEmitter: DashboardStatsUsageTracksEventEmitter,
    val dateUtils: DateUtils,
    val currencyFormatter: CurrencyFormatter
) : ScopedViewModel(savedStateHandle) {
    private val selectedDateRange = getSelectedDateRange()
        .onEach {
            // Reset selected chart date when date range changes
            selectedChartDate.value = null
        }
        .shareIn(viewModelScope, started = SharingStarted.WhileSubscribed(), replay = 1)

    private val selectedChartDate = MutableStateFlow<String?>(null)

    val dateRangeState = combine(
        selectedDateRange,
        customDateRangeDataStore.dateRange,
        selectedChartDate
    ) { selectedRange, custom, selectedDate ->
        DateRangeState(
            rangeSelection = selectedRange,
            customRange = custom,
            rangeFormatted = dateRangeFormatter.formatRangeDate(selectedRange),
            selectedDateFormatted = selectedDate?.let { dateRangeFormatter.formatSelectedDate(it, selectedRange) }
        )
    }.asLiveData()

    private var _revenueStatsState = MutableLiveData<RevenueStatsViewState>()
    val revenueStatsState: LiveData<RevenueStatsViewState> = _revenueStatsState

    private var _visitorStatsState = MutableLiveData<VisitorStatsViewState>()
    val visitorStatsState: LiveData<VisitorStatsViewState> = _visitorStatsState

    private var _lastUpdateStats = MutableLiveData<Long?>()
    val lastUpdateStats: LiveData<Long?> = _lastUpdateStats

    private val _selectedRevenueStatsType = MutableLiveData(
        RevenueStatsType.fromName(appPrefsWrapper.getDashboardRevenueStatsType())
    )
    val selectedRevenueStatsType: LiveData<RevenueStatsType> = _selectedRevenueStatsType

    private val _orderDateTypeState = MutableStateFlow(OrderDateTypeUiState())
    val orderDateTypeState = _orderDateTypeState.asStateFlow()

    private val refreshTrigger = MutableSharedFlow<RefreshEvent>(extraBufferCapacity = 1)

    init {
        viewModelScope.launch {
            selectedDateRange.flatMapLatest { selectedRange ->
                merge(refreshTrigger, parentViewModel.refreshTrigger).onStart { emit(RefreshEvent()) }.map {
                    Pair(selectedRange, it.isForced)
                }
            }.collectLatest { (selectedRange, isForceRefresh) ->
                loadStoreStats(selectedRange, isForceRefresh)
            }
        }
        fetchOrderDateType()
        trackLocalTimezoneDifferenceFromStore()
    }

    fun onRangeChanged(selectionType: SelectionType) {
        usageTracksEventEmitter.interacted()
        if (selectionType != SelectionType.CUSTOM) {
            parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
            trackRangeChangeIfNeeded(selectionType)
            appPrefsWrapper.setActiveStatsTab(selectionType.name)
        } else {
            when {
                dateRangeState.value?.customRange == null -> onEditCustomRangeTapped()
                else -> {
                    parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
                    trackRangeChangeIfNeeded(SelectionType.CUSTOM)
                    appPrefsWrapper.setActiveStatsTab(SelectionType.CUSTOM.name)
                }
            }
        }
    }

    fun onEditCustomRangeTapped() {
        parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
        if (dateRangeState.value?.customRange == null) {
            analyticsTrackerWrapper.track(AnalyticsEvent.DASHBOARD_STATS_CUSTOM_RANGE_ADD_BUTTON_TAPPED)
        } else {
            analyticsTrackerWrapper.track(AnalyticsEvent.DASHBOARD_STATS_CUSTOM_RANGE_EDIT_BUTTON_TAPPED)
        }
        val siteToday = dateUtils.getCurrentDateInSiteTimeZone() ?: Date()
        triggerEvent(
            OpenDatePicker(
                fromDate = dateRangeState.value?.customRange?.start ?: siteToday,
                toDate = dateRangeState.value?.customRange?.end ?: siteToday
            )
        )
    }

    fun onCustomRangeSelected(range: StatsTimeRange) {
        analyticsTrackerWrapper.track(
            AnalyticsEvent.DASHBOARD_STATS_CUSTOM_RANGE_CONFIRMED,
            mapOf(
                AnalyticsTracker.KEY_IS_EDITING to (dateRangeState.value?.customRange != null),
            )
        )

        val isRangeChanged = dateRangeState.value?.rangeSelection?.selectionType != SelectionType.CUSTOM ||
            dateRangeState.value?.customRange != range
        if (isRangeChanged) trackRangeChange(SelectionType.CUSTOM)

        viewModelScope.launch {
            customDateRangeDataStore.updateDateRange(range)
            if (dateRangeState.value?.rangeSelection?.selectionType != SelectionType.CUSTOM) {
                appPrefsWrapper.setActiveStatsTab(SelectionType.CUSTOM.name)
            }
        }
    }

    fun onViewAnalyticsClicked() {
        parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
        AnalyticsTracker.track(AnalyticsEvent.DASHBOARD_SEE_MORE_ANALYTICS_TAPPED)
        dateRangeState.value?.rangeSelection?.let {
            triggerEvent(OpenAnalytics(it))
        }
    }

    fun onChartDateSelected(date: String?) {
        selectedChartDate.value = date
    }

    fun onRevenueStatsTypeSelected(type: RevenueStatsType) {
        if (_selectedRevenueStatsType.value == type) return

        _selectedRevenueStatsType.value = type
        appPrefsWrapper.setDashboardRevenueStatsType(type.name)
        selectedChartDate.value = null
        usageTracksEventEmitter.interacted()
        parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
        trackEventForStatsCard(
            AnalyticsEvent.DASHBOARD_STATS_REVENUE_TYPE_SELECTED,
            mapOf(AnalyticsTracker.KEY_OPTION to type.trackingValue)
        )
    }

    fun onOrderDateTypeSelectorTapped() {
        _orderDateTypeState.update { it.copy(hasUpdateError = false) }
        usageTracksEventEmitter.interacted()
        parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
        trackEventForStatsCard(AnalyticsEvent.DASHBOARD_STATS_ORDER_DATE_TYPE_SELECTOR_TAPPED)
    }

    fun onOrderDateTypeSelected(orderDateType: WCAnalyticsOrderDateType, onSuccess: () -> Unit) {
        if (_orderDateTypeState.value.selectedType == orderDateType) {
            onSuccess()
            return
        }

        launch {
            _orderDateTypeState.update {
                it.copy(
                    updatingType = orderDateType,
                    hasUpdateError = false
                )
            }

            statsRepository.updateAnalyticsOrderDateType(orderDateType)
                .onSuccess { updatedType ->
                    _orderDateTypeState.update {
                        it.copy(
                            selectedType = updatedType,
                            updatingType = null,
                            hasUpdateError = false
                        )
                    }
                    selectedChartDate.value = null
                    usageTracksEventEmitter.interacted()
                    parentViewModel.trackCardInteracted(DashboardWidget.Type.STATS.trackingIdentifier)
                    trackEventForStatsCard(
                        AnalyticsEvent.DASHBOARD_STATS_ORDER_DATE_TYPE_SELECTED,
                        mapOf(AnalyticsTracker.KEY_OPTION to updatedType.value)
                    )
                    refreshTrigger.tryEmit(RefreshEvent(isForced = true))
                    onSuccess()
                }
                .onFailure { error ->
                    _orderDateTypeState.update {
                        it.copy(
                            updatingType = null,
                            hasUpdateError = true
                        )
                    }
                    trackEventForStatsCard(
                        AnalyticsEvent.DASHBOARD_STATS_ORDER_DATE_TYPE_UPDATE_FAILED,
                        mapOf(
                            AnalyticsTracker.KEY_OPTION to orderDateType.value,
                            AnalyticsTracker.KEY_ERROR_TYPE to error::class.java.simpleName,
                            AnalyticsTracker.KEY_ERROR_DESC to (error.message ?: "")
                        )
                    )
                }
        }
    }

    fun onRefresh() {
        trackEventForStatsCard(AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_RETRY_TAPPED)
        refreshTrigger.tryEmit(RefreshEvent(isForced = true))
    }

    private suspend fun loadStoreStats(selectedRange: StatsTimeRangeSelection, forceRefresh: Boolean) = coroutineScope {
        if (!networkStatus.isConnected()) {
            _revenueStatsState.value = RevenueStatsViewState.GenericError
            _visitorStatsState.value = VisitorStatsViewState.NotLoaded
            return@coroutineScope
        }

        trackEventForStatsCard(AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_DATA_LOADING_STARTED)
        getStats(forceRefresh, selectedRange, _orderDateTypeState.value.selectedType)
            .collect {
                when (it) {
                    is LoadStatsResult.RevenueStatsSuccess -> onRevenueStatsSuccess(it, selectedRange)
                    is LoadStatsResult.RevenueStatsError -> {
                        _revenueStatsState.value = RevenueStatsViewState.GenericError
                        parentViewModel.hideRefreshingIndicator()
                        trackEventForStatsCard(
                            AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_DATA_LOADING_FAILED,
                            properties = mapOf(AnalyticsTracker.KEY_ERROR to it.toString())
                        )
                    }

                    is LoadStatsResult.VisitorStatsLoading -> {
                        _visitorStatsState.value = VisitorStatsViewState.NotLoaded
                    }

                    is LoadStatsResult.RevenueStatsLoading -> {
                        _revenueStatsState.value = RevenueStatsViewState.Loading(isForced = forceRefresh)
                    }

                    LoadStatsResult.PluginNotActive -> {
                        _revenueStatsState.value = RevenueStatsViewState.WCAnalyticsInactive
                        parentViewModel.hideRefreshingIndicator()
                        trackEventForStatsCard(
                            AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_DATA_LOADING_FAILED,
                            properties = mapOf(
                                AnalyticsTracker.KEY_ERROR to RevenueStatsViewState.WCAnalyticsInactive.toString()
                            )
                        )
                    }

                    is LoadStatsResult.VisitorsStatsSuccess -> onVisitorsStatsSuccess(it)

                    is LoadStatsResult.VisitorsStatsError -> {
                        _visitorStatsState.value = VisitorStatsViewState.Error
                        parentViewModel.hideRefreshingIndicator()
                        trackEventForStatsCard(
                            AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_DATA_LOADING_FAILED,
                            properties = mapOf(AnalyticsTracker.KEY_ERROR to it.toString())
                        )
                    }

                    is LoadStatsResult.VisitorStatUnavailable -> {
                        _visitorStatsState.value = VisitorStatsViewState.Unavailable(
                            showJetpackIcon = !appPrefsWrapper.isSiteWPComSuspended
                        )
                        parentViewModel.hideRefreshingIndicator()
                    }
                }
                dashboardTransactionLauncher.onStoreStatisticsFetched()
            }

        observeLastUpdate(selectedRange)
    }

    private fun fetchOrderDateType() {
        launch {
            _orderDateTypeState.update { it.copy(isLoading = true, hasUpdateError = false) }
            statsRepository.fetchAnalyticsOrderDateType()
                .onSuccess { orderDateType ->
                    val previousType = _orderDateTypeState.value.selectedType
                    _orderDateTypeState.update {
                        it.copy(
                            selectedType = orderDateType,
                            isLoading = false,
                            hasUpdateError = false
                        )
                    }
                    if (previousType != orderDateType) {
                        selectedChartDate.value = null
                        refreshTrigger.tryEmit(RefreshEvent(isForced = true))
                    }
                }
                .onFailure {
                    _orderDateTypeState.update { it.copy(isLoading = false) }
                }
        }
    }

    private fun observeLastUpdate(selectedRange: StatsTimeRangeSelection) {
        launch {
            observeLastUpdate(
                selectedRange,
                listOf(
                    AnalyticsUpdateDataStore.AnalyticData.REVENUE,
                    AnalyticsUpdateDataStore.AnalyticData.VISITORS
                ),
                false
            ).collect { lastUpdateMillis -> _lastUpdateStats.value = lastUpdateMillis }
        }
    }

    private fun onVisitorsStatsSuccess(result: LoadStatsResult.VisitorsStatsSuccess) {
        val isPreviousValOutdated = (_visitorStatsState.value as? VisitorStatsViewState.Content)?.isOutdated ?: false
        when {
            result.isOutdated && isPreviousValOutdated.not() -> {
                parentViewModel.displayRefreshingIndicator()
            }

            result.isOutdated.not() -> parentViewModel.hideRefreshingIndicator()
        }
        _visitorStatsState.value = VisitorStatsViewState.Content(
            stats = result.stats,
            totalVisitorCount = result.totalVisitorCount,
            isOutdated = result.isOutdated
        )
    }

    private suspend fun onRevenueStatsSuccess(
        result: LoadStatsResult.RevenueStatsSuccess,
        selectedRange: StatsTimeRangeSelection
    ) {
        val isPreviousValOutdated = (_revenueStatsState.value as? RevenueStatsViewState.Content)?.isOutdated ?: false
        when {
            result.isOutdated && isPreviousValOutdated.not() -> {
                parentViewModel.displayRefreshingIndicator()
            }

            result.isOutdated.not() -> parentViewModel.hideRefreshingIndicator()
        }

        _revenueStatsState.value = RevenueStatsViewState.Content(
            revenueStats = result.stats?.toStoreStatsUiModel(),
            statsRangeSelection = selectedRange,
            isOutdated = result.isOutdated
        )
        analyticsTrackerWrapper.track(
            AnalyticsEvent.DASHBOARD_MAIN_STATS_LOADED,
            buildMap {
                put(AnalyticsTracker.KEY_RANGE, selectedRange.selectionType.identifier)
                putIfNotNull(AnalyticsTracker.KEY_ID to result.stats?.rangeId)
            }
        )
        trackEventForStatsCard(AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_DATA_LOADING_COMPLETED)
    }

    private fun trackLocalTimezoneDifferenceFromStore() {
        val selectedSite = selectedSite.getIfExists() ?: return
        val siteTimezone = selectedSite.timezone.takeIf { it.isNotNullOrEmpty() } ?: return
        val localTimeZoneOffset = timezoneProvider.deviceTimezone.offsetInHours.toString()

        val shouldTriggerTimezoneTrack = appPrefsWrapper.isTimezoneTrackEventNeverTriggeredFor(
            siteId = selectedSite.siteId,
            localTimezone = localTimeZoneOffset,
            storeTimezone = siteTimezone
        ) && selectedSite.timezone != localTimeZoneOffset

        if (shouldTriggerTimezoneTrack) {
            analyticsTrackerWrapper.track(
                stat = DASHBOARD_STORE_TIMEZONE_DIFFER_FROM_DEVICE,
                properties = mapOf(
                    AnalyticsTracker.KEY_STORE_TIMEZONE to siteTimezone,
                    AnalyticsTracker.KEY_LOCAL_TIMEZONE to localTimeZoneOffset
                )
            )
            appPrefsWrapper.setTimezoneTrackEventTriggeredFor(
                siteId = selectedSite.siteId,
                localTimezone = localTimeZoneOffset,
                storeTimezone = siteTimezone
            )
        }
    }

    private suspend fun WCRevenueStatsModel.toStoreStatsUiModel(): RevenueStatsUiModel {
        val totals = parseTotal()
        return RevenueStatsUiModel(
            intervalList = getIntervalList().toStatsIntervalUiModelList(),
            totalOrdersCount = totals?.ordersCount,
            grossSales = totals?.grossSales,
            netSales = totals?.netRevenue,
            totalSales = totals?.totalSales,
            currencyCode = wooCommerceStore.getSiteSettings(selectedSite.get())?.currencyCode,
            rangeId = rangeId
        )
    }

    private fun List<WCRevenueStatsModel.Interval>.toStatsIntervalUiModelList() =
        map {
            StatsIntervalUiModel(
                it.interval,
                it.subtotals?.ordersCount,
                it.subtotals?.totalSales,
                it.subtotals?.grossSales,
                it.subtotals?.netRevenue
            )
        }

    private fun trackRangeChangeIfNeeded(selectionType: SelectionType) {
        if (dateRangeState.value?.rangeSelection?.selectionType != selectionType) {
            trackRangeChange(selectionType)
        }
    }

    private fun trackRangeChange(selectionType: SelectionType) {
        analyticsTrackerWrapper.track(
            AnalyticsEvent.DASHBOARD_MAIN_STATS_DATE,
            mapOf(AnalyticsTracker.KEY_RANGE to selectionType.toDashBoardTrackingGranularityString())
        )
    }

    private fun trackEventForStatsCard(event: AnalyticsEvent, properties: Map<String, Any> = emptyMap()) {
        analyticsTrackerWrapper.track(
            stat = event,
            properties = properties + mapOf(AnalyticsTracker.KEY_TYPE to DashboardWidget.Type.STATS.trackingIdentifier)
        )
    }

    sealed class RevenueStatsViewState {
        data class Loading(val isForced: Boolean) : RevenueStatsViewState()
        data object GenericError : RevenueStatsViewState()
        data object WCAnalyticsInactive : RevenueStatsViewState()
        data class Content(
            val revenueStats: RevenueStatsUiModel?,
            val statsRangeSelection: StatsTimeRangeSelection,
            val isOutdated: Boolean = false
        ) : RevenueStatsViewState()
    }

    sealed class VisitorStatsViewState {
        data object Error : VisitorStatsViewState()
        data object NotLoaded : VisitorStatsViewState()
        data class Unavailable(val showJetpackIcon: Boolean) : VisitorStatsViewState()

        data class Content(
            val stats: Map<String, Int>,
            val totalVisitorCount: Int?,
            val isOutdated: Boolean = false
        ) : VisitorStatsViewState()
    }

    data class DateRangeState(
        val rangeSelection: StatsTimeRangeSelection,
        val customRange: StatsTimeRange?,
        val rangeFormatted: String,
        val selectedDateFormatted: String?
    )

    data class OrderDateTypeUiState(
        val selectedType: WCAnalyticsOrderDateType = WCAnalyticsOrderDateType.PAID,
        val isLoading: Boolean = false,
        val updatingType: WCAnalyticsOrderDateType? = null,
        val hasUpdateError: Boolean = false
    )

    data class RevenueStatsUiModel(
        val intervalList: List<StatsIntervalUiModel> = emptyList(),
        val totalOrdersCount: Int? = null,
        val grossSales: Double? = null,
        val netSales: Double? = null,
        val totalSales: Double? = null,
        val currencyCode: String?,
        val rangeId: String
    ) {
        fun salesFor(type: RevenueStatsType): Double? = when (type) {
            RevenueStatsType.GROSS -> grossSales
            RevenueStatsType.NET -> netSales
            RevenueStatsType.TOTAL -> totalSales
        }
    }

    data class StatsIntervalUiModel(
        val interval: String? = null,
        val ordersCount: Long? = null,
        val sales: Double? = null,
        val grossSales: Double? = null,
        val netSales: Double? = null
    ) {
        fun salesFor(type: RevenueStatsType): Double? = when (type) {
            RevenueStatsType.GROSS -> grossSales
            RevenueStatsType.NET -> netSales
            RevenueStatsType.TOTAL -> sales
        }
    }

    enum class RevenueStatsType(@StringRes val labelRes: Int, val trackingValue: String) {
        GROSS(R.string.dashboard_stats_revenue_type_gross, "gross"),
        NET(R.string.dashboard_stats_revenue_type_net, "net"),
        TOTAL(R.string.dashboard_stats_revenue_type_total, "total");

        companion object {
            val DEFAULT = TOTAL
            val OPTIONS = listOf(TOTAL, GROSS, NET)

            fun fromName(name: String): RevenueStatsType =
                entries.find { it.name == name } ?: DEFAULT
        }
    }

    data class OpenDatePicker(val fromDate: Date, val toDate: Date) : MultiLiveEvent.Event()
    data class OpenAnalytics(val analyticsPeriod: StatsTimeRangeSelection) : MultiLiveEvent.Event()

    @AssistedFactory
    interface Factory {
        fun create(parentViewModel: DashboardViewModel): DashboardStatsViewModel
    }
}
