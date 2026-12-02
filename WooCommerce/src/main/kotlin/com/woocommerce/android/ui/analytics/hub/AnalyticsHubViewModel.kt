package com.woocommerce.android.ui.analytics.hub

import androidx.annotation.VisibleForTesting
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.AppUrls.GOOGLE_ADMIN_CAMPAIGN_CREATION_SUFFIX
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.ANALYTICS_HUB_WAITING_TIME_LOADED
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.KEY_GOOGLEADS_SOURCE
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_GOOGLEADS_ENTRY_POINT_TYPE_ANALYTICS_HUB
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.ScreenLoadTimeTracker
import com.woocommerce.android.extensions.adminUrlOrDefault
import com.woocommerce.android.model.AnalyticCardConfiguration
import com.woocommerce.android.model.AnalyticsCards
import com.woocommerce.android.model.BundleStat
import com.woocommerce.android.model.DeltaPercentage
import com.woocommerce.android.model.FeatureFeedbackSettings
import com.woocommerce.android.model.GiftCardsStat
import com.woocommerce.android.model.GoogleAdsStat
import com.woocommerce.android.model.GoogleAdsStatUIData
import com.woocommerce.android.model.GoogleStatsFilterOptions
import com.woocommerce.android.model.OrdersStat
import com.woocommerce.android.model.ProductsStat
import com.woocommerce.android.model.RevenueStat
import com.woocommerce.android.model.SessionStat
import com.woocommerce.android.model.StatType
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubCustomSelectionListViewState.CustomListViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubCustomSelectionListViewState.LoadingAdsViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubCustomSelectionListViewState.ShowCTAState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubInformationViewState.DataViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubInformationViewState.LoadingViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubInformationViewState.NoDataState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubInformationViewState.NoSupportedState
import com.woocommerce.android.ui.analytics.hub.AnalyticsViewEvent.OpenGoogleAdsCreation
import com.woocommerce.android.ui.analytics.hub.RefreshIndicator.NotShowIndicator
import com.woocommerce.android.ui.analytics.hub.RefreshIndicator.ShowIndicator
import com.woocommerce.android.ui.analytics.hub.daterangeselector.AnalyticsHubDateRangeSelectorViewState
import com.woocommerce.android.ui.analytics.hub.informationcard.AnalyticsHubInformationSectionViewState
import com.woocommerce.android.ui.analytics.hub.listcard.AnalyticsHubListCardItemViewState
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsHubUpdateState.Finished
import com.woocommerce.android.ui.analytics.hub.sync.BundlesState
import com.woocommerce.android.ui.analytics.hub.sync.GiftCardsState
import com.woocommerce.android.ui.analytics.hub.sync.GoogleAdsState
import com.woocommerce.android.ui.analytics.hub.sync.OrdersState
import com.woocommerce.android.ui.analytics.hub.sync.ProductsState
import com.woocommerce.android.ui.analytics.hub.sync.RevenueState
import com.woocommerce.android.ui.analytics.hub.sync.SessionState
import com.woocommerce.android.ui.analytics.hub.sync.UpdateAnalyticsHubStats
import com.woocommerce.android.ui.analytics.hub.sync.toAnalyticData
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.DashboardStatsUsageTracksEventEmitter
import com.woocommerce.android.ui.dashboard.domain.ObserveLastUpdate
import com.woocommerce.android.ui.feedback.FeedbackRepository
import com.woocommerce.android.util.CalendarHelper
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.util.locale.LocaleProvider
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubListViewState as ListViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubListViewState.LoadingViewState as LoadingListViewState
import com.woocommerce.android.ui.analytics.hub.AnalyticsHubListViewState.NoDataState as ListNoDataState

@HiltViewModel
@SuppressWarnings("LargeClass")
class AnalyticsHubViewModel @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val currencyFormatter: CurrencyFormatter,
    private val usageTracksEventEmitter: DashboardStatsUsageTracksEventEmitter,
    private val updateStats: UpdateAnalyticsHubStats,
    private val observeLastUpdate: ObserveLastUpdate,
    private val localeProvider: LocaleProvider,
    private val feedbackRepository: FeedbackRepository,
    private val tracker: AnalyticsTrackerWrapper,
    private val dateUtils: DateUtils,
    private val selectedSite: SelectedSite,
    private val getReportUrl: GetReportUrl,
    private val calendarHelper: CalendarHelper,
    private val observeAnalyticsCardsConfiguration: ObserveAnalyticsCardsConfiguration,
    savedState: SavedStateHandle
) : ScopedViewModel(savedState) {

    private val navArgs: AnalyticsHubFragmentArgs by savedState.navArgs()

    private val waitingTimeTracker = ScreenLoadTimeTracker(
        event = ANALYTICS_HUB_WAITING_TIME_LOADED,
        conditions = LoadCondition.entries.toSet(),
        analyticsTracker = tracker
    )

    private val rangeSelectionState: MutableStateFlow<StatsTimeRangeSelection> = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = navArgs.rangeSelection
    )

    private val mutableState = MutableStateFlow(
        AnalyticsViewState(
            refreshIndicator = NotShowIndicator,
            analyticsDateRangeSelectorState = AnalyticsHubDateRangeSelectorViewState.EMPTY,
            cards = AnalyticsHubCardViewState.LoadingCardsConfiguration,
            showFeedBackBanner = false,
            lastUpdateTimestamp = ""
        )
    )
    val viewState: StateFlow<AnalyticsViewState> = mutableState

    val selectableRangeOptions by lazy {
        SelectionType.entries
            .map { resourceProvider.getString(it.localizedResourceId) }
            .toTypedArray()
    }

    private val currentConfiguration: MutableStateFlow<List<AnalyticCardConfiguration>?> = MutableStateFlow(null)

    private val ranges
        get() = rangeSelectionState.value

    private var lastUpdateObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var revenueObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var sessionObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var productObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var ordersObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var bundlesObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var giftCardsObservationJob: Job? = null

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    var googleAdsObservationJob: Job? = null

    init {
        waitingTimeTracker.start()
        observeConfigurationChanges()
        observeRangeSelectionChanges()
        observeLastUpdateTimestamp()
        shouldAskForFeedback()
        combineSelectionAndConfiguration()
    }

    private fun shouldAskForFeedback() {
        viewModelScope.launch {
            val feedbackStatus = feedbackRepository.getFeatureFeedbackState(
                FeatureFeedbackSettings.Feature.ANALYTICS_HUB
            )
            mutableState.update { viewState ->
                viewState.copy(showFeedBackBanner = feedbackStatus == FeatureFeedbackSettings.FeedbackState.UNANSWERED)
            }
        }
    }

    fun onNewRangeSelection(selectionType: SelectionType) {
        launch {
            rangeSelectionState.value = selectionType.generateLocalizedSelectionData()
        }
    }

    private fun observeConfigurationChanges() {
        launch {
            observeAnalyticsCardsConfiguration().collect { configuration ->
                cancelCardsObservation()
                val cardsState = configuration
                    .filter { cardConfiguration -> cardConfiguration.isVisible }
                    .map(::generateObservedLoadingState)
                mutableState.update { viewState ->
                    viewState.copy(cards = AnalyticsHubCardViewState.CardsState(cardsState))
                }

                currentConfiguration.value = configuration
            }
        }
    }

    fun onSeeReport(url: String, card: ReportCard) {
        trackSeeReportInteraction(card)
        triggerEvent(MultiLiveEvent.Event.LaunchUrlInAuthenticatedWebView(url))
    }

    private fun trackSeeReportInteraction(card: ReportCard) {
        onTrackableUIInteraction()
        val period = ranges.selectionType.identifier
        val report = card.name.lowercase()
        tracker.track(
            AnalyticsEvent.ANALYTICS_HUB_VIEW_FULL_REPORT_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_PERIOD to period,
                AnalyticsTracker.KEY_REPORT to report,
                AnalyticsTracker.KEY_COMPARE to AnalyticsTracker.VALUE_PREVIOUS_PERIOD
            )
        )
    }

    fun onCustomRangeSelected(startDate: Date, endDate: Date) {
        viewModelScope.launch {
            rangeSelectionState.value = SelectionType.CUSTOM.generateLocalizedSelectionData(
                startDate = startDate,
                endDate = endDate
            )
        }
    }

    fun onCustomDateRangeClicked() {
        triggerEvent(AnalyticsViewEvent.OpenDatePicker(ranges.currentRange.start, ranges.currentRange.end))
    }

    fun onRefreshRequested() {
        tracker.track(AnalyticsEvent.ANALYTICS_HUB_PULL_TO_REFRESH_TRIGGERED)
        val visibleCards =
            currentConfiguration.value?.filter { it.isVisible }?.map { it.card } ?: AnalyticsCards.entries
        viewModelScope.launch {
            updateStats(
                rangeSelection = ranges,
                scope = viewModelScope,
                forceUpdate = true,
                visibleCards = visibleCards
            ).collect {
                mutableState.update { viewState ->
                    viewState.copy(refreshIndicator = if (it is Finished) NotShowIndicator else ShowIndicator)
                }
            }
        }
    }

    fun onDateRangeSelectorClick() {
        onTrackableUIInteraction()
        tracker.track(AnalyticsEvent.ANALYTICS_HUB_DATE_RANGE_BUTTON_TAPPED)
        triggerEvent(AnalyticsViewEvent.OpenDateRangeSelector)
    }

    fun onTrackableUIInteraction() = usageTracksEventEmitter.interacted()

    private fun formatValue(value: String, currencyCode: String?) =
        currencyCode?.let { currencyFormatter.formatCurrency(value, it) } ?: value

    private fun observeRangeSelectionChanges() {
        rangeSelectionState.onEach {
            observeLastUpdateTimestamp()
            updateDateSelector()
            trackSelectedDateRange()
        }.launchIn(viewModelScope)
    }

    private fun combineSelectionAndConfiguration() {
        combine(currentConfiguration.filterNotNull(), rangeSelectionState) { configuration, selection ->
            updateStats(
                rangeSelection = selection,
                scope = viewModelScope,
                visibleCards = configuration.filter { it.isVisible }.map { it.card }
            )
        }.launchIn(viewModelScope)
    }

    private fun generateObservedLoadingState(config: AnalyticCardConfiguration) =
        when (config.card) {
            AnalyticsCards.Revenue -> {
                observeRevenueChanges()
                LoadingViewState(config.card)
            }

            AnalyticsCards.Orders -> {
                observeOrdersStatChanges()
                LoadingViewState(config.card)
            }

            AnalyticsCards.Products -> {
                observeProductsChanges()
                LoadingListViewState(config.card)
            }

            AnalyticsCards.Session -> {
                observeSessionChanges()
                LoadingViewState(config.card)
            }

            AnalyticsCards.Bundles -> {
                observeBundlesChanges()
                LoadingViewState(config.card)
            }

            AnalyticsCards.GiftCards -> {
                observeGiftCardsChanges()
                LoadingViewState(config.card)
            }

            AnalyticsCards.GoogleAds -> {
                observeGoogleAdsChanges()
                LoadingAdsViewState(config.card)
            }
        }

    private fun updateCardStatus(card: AnalyticsCards, newState: AnalyticsCardViewState) {
        val cardsInformation = mutableState.value.cards
        if (cardsInformation is AnalyticsHubCardViewState.CardsState) {
            val updatedCardState = cardsInformation.cardsState.toMutableList().map { state ->
                if (state.card == card) {
                    newState
                } else {
                    state
                }
            }
            val updatedInfo = cardsInformation.copy(cardsState = updatedCardState)
            mutableState.update { viewState ->
                viewState.copy(cards = updatedInfo)
            }
        }
    }

    private fun observeOrdersStatChanges() {
        ordersObservationJob = updateStats.ordersState.onEach { state ->
            when (state) {
                is OrdersState.Available -> {
                    updateCardStatus(AnalyticsCards.Orders, buildOrdersDataViewState(state.orders))
                }

                is OrdersState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_orders_no_data)
                    val title = resourceProvider.getString(AnalyticsCards.Orders.resId)
                    updateCardStatus(AnalyticsCards.Orders, NoDataState(AnalyticsCards.Orders, title, message))
                }

                is OrdersState.Loading -> {
                    updateCardStatus(AnalyticsCards.Orders, LoadingViewState(AnalyticsCards.Orders))
                }
            }
        }
            .drop(1)
            .filter { state -> state is OrdersState.Available }
            .onEach { waitingTimeTracker.onLoaded(LoadCondition.ORDERS) }
            .launchIn(viewModelScope)
    }

    private fun observeSessionChanges() {
        sessionObservationJob = updateStats.sessionState.onEach { state ->
            when (state) {
                is SessionState.Available -> {
                    updateCardStatus(AnalyticsCards.Session, buildSessionViewState(state.session))
                }

                is SessionState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_session_no_data)
                    val title = resourceProvider.getString(AnalyticsCards.Session.resId)
                    updateCardStatus(AnalyticsCards.Session, NoDataState(AnalyticsCards.Session, title, message))
                }

                is SessionState.Loading -> {
                    updateCardStatus(AnalyticsCards.Session, LoadingViewState(AnalyticsCards.Session))
                }

                is SessionState.NotSupported -> {
                    val message = resourceProvider.getString(R.string.analytics_session_no_available)
                    val description = resourceProvider.getString(R.string.analytics_session_no_available_description)
                    val title = resourceProvider.getString(AnalyticsCards.Session.resId)
                    updateCardStatus(
                        AnalyticsCards.Session, NoSupportedState(AnalyticsCards.Session, title, message, description)
                    )
                }
            }
        }
            .drop(1)
            .filter { state -> state is SessionState.Available }
            .onEach { waitingTimeTracker.onLoaded(LoadCondition.SESSION) }
            .launchIn(viewModelScope)
    }

    private fun observeProductsChanges() {
        productObservationJob = updateStats.productsState.onEach { state ->
            when (state) {
                is ProductsState.Available -> {
                    updateCardStatus(AnalyticsCards.Products, buildProductsDataState(state.products))
                }

                is ProductsState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_products_no_data)
                    updateCardStatus(AnalyticsCards.Products, ListNoDataState(AnalyticsCards.Products, message))
                }

                is ProductsState.Loading -> {
                    updateCardStatus(AnalyticsCards.Products, LoadingListViewState(AnalyticsCards.Products))
                }
            }
        }
            .drop(1)
            .filter { state -> state is ProductsState.Available }
            .onEach { waitingTimeTracker.onLoaded(LoadCondition.PRODUCTS) }
            .launchIn(viewModelScope)
    }

    private fun observeRevenueChanges() {
        revenueObservationJob = updateStats.revenueState.onEach { state ->
            when (state) {
                is RevenueState.Available -> {
                    updateCardStatus(AnalyticsCards.Revenue, buildRevenueDataViewState(state.revenue))
                }

                is RevenueState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_revenue_no_data)
                    val title = resourceProvider.getString(AnalyticsCards.Revenue.resId)
                    updateCardStatus(AnalyticsCards.Revenue, NoDataState(AnalyticsCards.Revenue, title, message))
                }

                is RevenueState.Loading -> {
                    updateCardStatus(AnalyticsCards.Revenue, LoadingViewState(AnalyticsCards.Revenue))
                }
            }
        }
            .drop(1)
            .filter { state -> state is RevenueState.Available }
            .onEach { waitingTimeTracker.onLoaded(LoadCondition.REVENUE) }
            .launchIn(viewModelScope)
    }

    private fun observeBundlesChanges() {
        bundlesObservationJob = updateStats.bundlesState.onEach { state ->
            when (state) {
                is BundlesState.Available -> {
                    updateCardStatus(AnalyticsCards.Bundles, buildBundlesDataState(state.bundles))
                }

                is BundlesState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_products_no_data)
                    updateCardStatus(AnalyticsCards.Bundles, ListNoDataState(AnalyticsCards.Bundles, message))
                }

                is BundlesState.Loading -> {
                    updateCardStatus(AnalyticsCards.Bundles, LoadingListViewState(AnalyticsCards.Bundles))
                }
            }
        }
            .launchIn(viewModelScope)
    }

    private fun observeGiftCardsChanges() {
        giftCardsObservationJob = updateStats.giftCardsState.onEach { state ->
            when (state) {
                is GiftCardsState.Available -> {
                    updateCardStatus(AnalyticsCards.GiftCards, buildGiftCardsDataViewState(state.giftCardStats))
                }

                is GiftCardsState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_gift_cards_no_data)
                    val title = resourceProvider.getString(AnalyticsCards.GiftCards.resId)
                    updateCardStatus(AnalyticsCards.GiftCards, NoDataState(AnalyticsCards.GiftCards, title, message))
                }

                is GiftCardsState.Loading -> {
                    updateCardStatus(AnalyticsCards.GiftCards, LoadingViewState(AnalyticsCards.GiftCards))
                }
            }
        }
            .launchIn(viewModelScope)
    }

    private fun observeGoogleAdsChanges() {
        googleAdsObservationJob = updateStats.googleAdsState.onEach { state ->
            when (state) {
                is GoogleAdsState.Available -> {
                    updateCardStatus(AnalyticsCards.GoogleAds, buildGoogleAdsDataViewState(state.googleAdsStat))
                }

                is GoogleAdsState.Empty -> {
                    tracker.track(
                        stat = AnalyticsEvent.GOOGLEADS_ENTRY_POINT_DISPLAYED,
                        properties = mapOf(
                            KEY_GOOGLEADS_SOURCE to VALUE_GOOGLEADS_ENTRY_POINT_TYPE_ANALYTICS_HUB
                        )
                    )
                    updateCardStatus(AnalyticsCards.GoogleAds, buildGoogleAdsCTAViewState())
                }

                is GoogleAdsState.Error -> {
                    val message = resourceProvider.getString(R.string.analytics_google_ads_no_data)
                    val title = resourceProvider.getString(AnalyticsCards.GoogleAds.resId)
                    updateCardStatus(AnalyticsCards.GoogleAds, NoDataState(AnalyticsCards.GoogleAds, title, message))
                }

                is GoogleAdsState.Loading -> {
                    updateCardStatus(AnalyticsCards.GoogleAds, LoadingAdsViewState(AnalyticsCards.GoogleAds))
                }
            }
        }.launchIn(viewModelScope)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeLastUpdateTimestamp() {
        lastUpdateObservationJob?.cancel()
        val rangeSelection: StatsTimeRangeSelection = rangeSelectionState.value
        mutableState.value = viewState.value.copy(lastUpdateTimestamp = "")
        lastUpdateObservationJob = currentConfiguration
            .filterNotNull()
            .map { configuration ->
                configuration.filter { it.isVisible }.map { it.card.toAnalyticData() }
            }.flatMapLatest { analyticData ->
                observeLastUpdate(rangeSelection, analyticData)
            }
            .filterNotNull()
            .map { dateUtils.getDateOrTimeFromMillis(it) }
            .onEach {
                mutableState.value = viewState.value.copy(lastUpdateTimestamp = it.orEmpty())
            }
            .launchIn(viewModelScope)
    }

    private fun updateDateSelector() {
        mutableState.value = viewState.value.copy(
            analyticsDateRangeSelectorState = viewState.value.analyticsDateRangeSelectorState.copy(
                previousRange = ranges.previousRangeDescription,
                currentRange = ranges.currentRangeDescription,
                selectionType = ranges.selectionType
            )
        )
    }

    private fun buildSessionViewState(
        stats: SessionStat
    ) = DataViewState(
        card = AnalyticsCards.Session,
        title = resourceProvider.getString(R.string.analytics_session_card_title),
        leftSection = AnalyticsHubInformationSectionViewState(
            resourceProvider.getString(R.string.analytics_visitors_subtitle),
            stats.visitorsCount.toString(),
            null,
            listOf()
        ),
        rightSection = AnalyticsHubInformationSectionViewState(
            resourceProvider.getString(R.string.analytics_conversion_subtitle),
            stats.conversionRate,
            null,
            listOf()
        ),
        reportUrl = null
    )

    private fun buildRevenueDataViewState(revenueStat: RevenueStat) =
        DataViewState(
            card = AnalyticsCards.Revenue,
            title = resourceProvider.getString(R.string.analytics_revenue_card_title),
            leftSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_total_sales_title),
                formatValue(revenueStat.totalValue.toString(), revenueStat.currencyCode),
                if (revenueStat.totalDelta is DeltaPercentage.Value) revenueStat.totalDelta.value else null,
                revenueStat.totalRevenueByInterval.map { it.toFloat() }
            ),
            rightSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_net_sales_title),
                formatValue(revenueStat.netValue.toString(), revenueStat.currencyCode),
                if (revenueStat.netDelta is DeltaPercentage.Value) revenueStat.netDelta.value else null,
                revenueStat.netRevenueByInterval.map { it.toFloat() }
            ),
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.Revenue
            )
        )

    private fun buildOrdersDataViewState(ordersStats: OrdersStat) =
        DataViewState(
            card = AnalyticsCards.Orders,
            title = resourceProvider.getString(R.string.analytics_orders_card_title),
            leftSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_total_orders_title),
                ordersStats.ordersCount.toString(),
                if (ordersStats.ordersCountDelta is DeltaPercentage.Value) {
                    ordersStats.ordersCountDelta.value
                } else {
                    null
                },
                ordersStats.ordersCountByInterval.map { it.toFloat() }
            ),
            rightSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_avg_orders_title),
                formatValue(ordersStats.avgOrderValue.toString(), ordersStats.currencyCode),
                if (ordersStats.avgOrderDelta is DeltaPercentage.Value) {
                    ordersStats.avgOrderDelta.value
                } else {
                    null
                },
                ordersStats.avgOrderValueByInterval.map { it.toFloat() }
            ),
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.Orders
            )
        )

    private fun buildProductsDataState(productsStat: ProductsStat): ListViewState.DataViewState {
        val itemsSold = productsStat.itemsSold
        val delta = productsStat.itemsSoldDelta
        val products = productsStat.products
        return ListViewState.DataViewState(
            card = AnalyticsCards.Products,
            title = resourceProvider.getString(R.string.analytics_products_card_title),
            subTitle = resourceProvider.getString(R.string.analytics_products_list_items_sold),
            subTitleValue = itemsSold.toString(),
            delta = if (delta is DeltaPercentage.Value) delta.value else null,
            listLeftHeader = resourceProvider.getString(R.string.analytics_products_list_header_title),
            listRightHeader = resourceProvider.getString(R.string.analytics_products_list_header_subtitle),
            items = products
                .sortedByDescending { it.quantity }
                .mapIndexed { index, product ->
                    AnalyticsHubListCardItemViewState(
                        product.image,
                        product.name,
                        product.quantity.toString(),
                        resourceProvider.getString(
                            R.string.analytics_products_list_item_description,
                            formatValue(product.netSales.toString(), product.currencyCode)
                        ),
                        index != products.size - 1
                    )
                },
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.Products
            )
        )
    }

    private fun buildBundlesDataState(bundleStat: BundleStat): ListViewState.DataViewState {
        val bundlesSold = bundleStat.bundlesSold
        val delta = bundleStat.bundlesSoldDelta
        val bundles = bundleStat.bundles
        return ListViewState.DataViewState(
            card = AnalyticsCards.Bundles,
            title = resourceProvider.getString(R.string.analytics_bundles_card_title),
            subTitle = resourceProvider.getString(R.string.analytics_bundles_list_items_sold),
            subTitleValue = bundlesSold.toString(),
            delta = if (delta is DeltaPercentage.Value) delta.value else null,
            listLeftHeader = resourceProvider.getString(R.string.analytics_bundles_list_header_title),
            listRightHeader = resourceProvider.getString(R.string.analytics_bundles_list_header_subtitle),
            items = bundles
                .sortedByDescending { it.quantity }
                .mapIndexed { index, product ->
                    AnalyticsHubListCardItemViewState(
                        product.image,
                        product.name,
                        product.quantity.toString(),
                        resourceProvider.getString(
                            R.string.analytics_products_list_item_description,
                            formatValue(product.netSales.toString(), product.currencyCode)
                        ),
                        index != bundles.size - 1
                    )
                },
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.Bundles
            )
        )
    }

    private fun buildGiftCardsDataViewState(giftCardsStat: GiftCardsStat) =
        DataViewState(
            card = AnalyticsCards.GiftCards,
            title = resourceProvider.getString(R.string.analytics_gift_cards_card_title),
            leftSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_used_title),
                giftCardsStat.usedValue.toString(),
                if (giftCardsStat.usedDelta is DeltaPercentage.Value) giftCardsStat.usedDelta.value else null,
                giftCardsStat.usedByInterval.map { it.toFloat() }
            ),
            rightSection = AnalyticsHubInformationSectionViewState(
                resourceProvider.getString(R.string.analytics_net_sales_title),
                formatValue(giftCardsStat.netValue.toString(), giftCardsStat.currencyCode),
                if (giftCardsStat.netDelta is DeltaPercentage.Value) giftCardsStat.netDelta.value else null,
                giftCardsStat.netRevenueByInterval.map { it.toFloat() }
            ),
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.GiftCard
            )
        )

    private fun buildGoogleAdsDataViewState(
        googleAdsStats: GoogleAdsStat,
        statType: StatType = StatType.TOTAL_SALES
    ): CustomListViewState {
        val statsUIData = GoogleAdsStatUIData(
            rawStats = googleAdsStats,
            selectedStatType = statType,
            currencyFormatter = currencyFormatter,
            resourceProvider = resourceProvider
        )
        return CustomListViewState(
            card = AnalyticsCards.GoogleAds,
            title = resourceProvider.getString(R.string.analytics_google_ads_card_title),
            subTitle = statsUIData.mainTotalStatTitle,
            filterTitle = resourceProvider.getString(R.string.analytics_google_ads_metric_card_title),
            listLeftHeader = resourceProvider.getString(R.string.analytics_google_ads_programs_card_title),
            listRightHeader = statsUIData.statSecondColumnTitle,
            itemTitleValue = statsUIData.mainTotalStat,
            delta = statsUIData.deltaPercentage,
            items = statsUIData.statItems.map {
                AnalyticsHubListCardItemViewState(
                    title = it.name.orEmpty(),
                    showDivider = true,
                    imageUri = null,
                    value = it.mainStat.orEmpty(),
                    description = it.secondaryStat.orEmpty(),
                    showImage = false
                )
            },
            reportUrl = getReportUrl(
                selection = ranges,
                card = ReportCard.GoogleCampaigns
            ),
            filterOptions = GoogleStatsFilterOptions
                .entries.map { resourceProvider.getString(it.resourceId) },
            onFilterSelected = { selectedFilterName ->
                onGoogleCampaignFilterSelected(googleAdsStats, selectedFilterName)
            }
        )
    }

    private fun buildGoogleAdsCTAViewState(): ShowCTAState {
        return ShowCTAState(
            card = AnalyticsCards.GoogleAds,
            title = resourceProvider.getString(R.string.analytics_google_ads_cta_title),
            description = resourceProvider.getString(R.string.analytics_google_ads_cta_description),
            callToActionText = resourceProvider.getString(R.string.analytics_google_ads_cta_action),
            isVisible = true,
            onCallToActionClickListener = { onGoogleAdsCTAClicked() }
        )
    }

    private fun onGoogleCampaignFilterSelected(
        googleAdsStats: GoogleAdsStat,
        selectedFilterName: String
    ) {
        GoogleStatsFilterOptions
            .fromTranslatedString(selectedFilterName, resourceProvider)
            ?.toStatsType()
            ?.let {
                updateCardStatus(
                    card = AnalyticsCards.GoogleAds,
                    newState = buildGoogleAdsDataViewState(googleAdsStats, it)
                )

                tracker.track(
                    AnalyticsEvent.ANALYTICS_HUB_CARD_METRIC_SELECTED,
                    mapOf(
                        AnalyticsTracker.KEY_METRIC_CARD to "googleCampaigns",
                        AnalyticsTracker.KEY_SELECTED_METRIC to it.tracksValue
                    )
                )
            }
    }

    private fun trackSelectedDateRange() {
        onTrackableUIInteraction()
        tracker.track(
            AnalyticsEvent.ANALYTICS_HUB_DATE_RANGE_SELECTED,
            mapOf(AnalyticsTracker.KEY_OPTION to ranges.selectionType.identifier)
        )
    }

    private suspend fun SelectionType.generateLocalizedSelectionData(
        startDate: Date = dateUtils.getCurrentDateInSiteTimeZone() ?: Date(),
        endDate: Date = dateUtils.getCurrentDateInSiteTimeZone() ?: Date()
    ) = generateSelectionData(
        referenceStartDate = startDate,
        referenceEndDate = endDate,
        calendar = calendarHelper.getCalendarForSelectedSite(),
        locale = localeProvider.provideLocale() ?: Locale.getDefault()
    )

    fun onSendFeedbackClicked() {
        tracker.track(
            AnalyticsEvent.FEATURE_FEEDBACK_BANNER,
            mapOf(
                AnalyticsTracker.KEY_FEEDBACK_CONTEXT to AnalyticsTracker.VALUE_ANALYTICS_HUB_FEEDBACK,
                AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_FEEDBACK_GIVEN
            )
        )
        feedbackRepository.saveFeatureFeedback(
            FeatureFeedbackSettings.Feature.ANALYTICS_HUB,
            FeatureFeedbackSettings.FeedbackState.GIVEN
        )
        triggerEvent(AnalyticsViewEvent.SendFeedback)
        shouldAskForFeedback()
    }

    fun onDismissBannerClicked() {
        tracker.track(
            AnalyticsEvent.FEATURE_FEEDBACK_BANNER,
            mapOf(
                AnalyticsTracker.KEY_FEEDBACK_CONTEXT to AnalyticsTracker.VALUE_ANALYTICS_HUB_FEEDBACK,
                AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_FEEDBACK_DISMISSED
            )
        )
        feedbackRepository.saveFeatureFeedback(
            FeatureFeedbackSettings.Feature.ANALYTICS_HUB,
            FeatureFeedbackSettings.FeedbackState.DISMISSED
        )
        shouldAskForFeedback()
    }

    private fun cancelCardsObservation() {
        revenueObservationJob?.cancel()
        ordersObservationJob?.cancel()
        productObservationJob?.cancel()
        sessionObservationJob?.cancel()
        bundlesObservationJob?.cancel()
        giftCardsObservationJob?.cancel()
    }

    private fun onGoogleAdsCTAClicked() {
        selectedSite.getOrNull()?.let {
            it.adminUrlOrDefault + GOOGLE_ADMIN_CAMPAIGN_CREATION_SUFFIX
        }?.let { url ->
            triggerEvent(
                OpenGoogleAdsCreation(
                    url = url,
                    isCreationFlow = true,
                    title = resourceProvider.getString(R.string.analytics_google_ads_cta_web_view_title)
                )
            )

            tracker.track(
                stat = AnalyticsEvent.GOOGLEADS_ENTRY_POINT_TAPPED,
                properties = mapOf(
                    KEY_GOOGLEADS_SOURCE to VALUE_GOOGLEADS_ENTRY_POINT_TYPE_ANALYTICS_HUB
                )
            )
        }
    }

    fun onOpenSettings() {
        tracker.track(AnalyticsEvent.ANALYTICS_HUB_SETTINGS_OPENED)
        triggerEvent(AnalyticsViewEvent.OpenSettings)
    }

    fun onScreenCreated() = waitingTimeTracker.start()

    fun onScreenStopped() = waitingTimeTracker.abort()

    private enum class LoadCondition {
        REVENUE,
        ORDERS,
        PRODUCTS,
        SESSION,
    }
}

enum class ReportCard { Revenue, Orders, Products, Bundles, GiftCard, GoogleCampaigns }

fun AnalyticsCards.toReportCard(): ReportCard? {
    return when (this) {
        AnalyticsCards.Revenue -> ReportCard.Revenue
        AnalyticsCards.Orders -> ReportCard.Orders
        AnalyticsCards.Products -> ReportCard.Products
        AnalyticsCards.Bundles -> ReportCard.Bundles
        AnalyticsCards.GiftCards -> ReportCard.GiftCard
        AnalyticsCards.GoogleAds -> ReportCard.GoogleCampaigns
        else -> null
    }
}
