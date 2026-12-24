package com.woocommerce.android.ui.dashboard

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.FeedbackPrefs
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.DYNAMIC_DASHBOARD_CARD_INTERACTED
import com.woocommerce.android.analytics.AnalyticsEvent.FEATURE_JETPACK_BENEFITS_BANNER
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.extensions.isSitePublic
import com.woocommerce.android.model.DashboardWidget
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.network.ConnectionChangeReceiver
import com.woocommerce.android.network.ConnectionChangeReceiver.ConnectionChangeEvent
import com.woocommerce.android.notifications.push.PushNotificationRegistrationStatus
import com.woocommerce.android.notifications.push.PushNotificationRegistrationStatus.Status
import com.woocommerce.android.notifications.push.ShouldShowEnablePushNotificationsUi
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.tools.connectionType
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.analytics.ranges.toDashBoardTrackingGranularityString
import com.woocommerce.android.ui.dashboard.DashboardViewModel.DashboardEvent.OpenEditWidgets
import com.woocommerce.android.ui.dashboard.DashboardViewModel.DashboardEvent.RefreshJitm
import com.woocommerce.android.ui.dashboard.DashboardViewModel.DashboardWidgetUiModel.NewWidgetsCard
import com.woocommerce.android.ui.dashboard.analytics.GetSelectedRangeForDashboardAnalytics
import com.woocommerce.android.ui.dashboard.data.AnalyticsScheduledImportRepository
import com.woocommerce.android.ui.dashboard.data.DashboardRepository
import com.woocommerce.android.ui.prefs.privacy.banner.domain.ShouldShowPrivacyBanner
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.PackageUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.wordpress.android.fluxc.model.SiteModel
import java.util.Calendar
import java.util.Date
import javax.inject.Inject
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val resourceProvider: ResourceProvider,
    private val selectedSite: SelectedSite,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val usageTracksEventEmitter: DashboardStatsUsageTracksEventEmitter,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    shouldShowPrivacyBanner: ShouldShowPrivacyBanner,
    private val dashboardRepository: DashboardRepository,
    private val analyticsScheduledImportRepository: AnalyticsScheduledImportRepository,
    private val pushNotificationRegistrationStatus: PushNotificationRegistrationStatus,
    private val shouldShowEnablePushNotificationsUi: ShouldShowEnablePushNotificationsUi,
    private val feedbackPrefs: FeedbackPrefs,
    featureFlagRepository: FeatureFlagRepository,
    private val getSelectedRangeForDashboardAnalytics: GetSelectedRangeForDashboardAnalytics,
) : ScopedViewModel(savedState) {
    companion object {
        private const val DAYS_TO_REDISPLAY_JP_BENEFITS_BANNER = 5
        val SUPPORTED_RANGES_ON_MY_STORE_TAB = listOf(
            SelectionType.TODAY,
            SelectionType.WEEK_TO_DATE,
            SelectionType.MONTH_TO_DATE,
            SelectionType.YEAR_TO_DATE,
            SelectionType.CUSTOM
        )

        // Cards backed by the /reports endpoints that render the delayed-stats footer.
        private val DELAYED_STATS_CARD_TYPES = setOf(
            DashboardWidget.Type.STATS,
            DashboardWidget.Type.POPULAR_PRODUCTS
        )
    }

    // Tracks whether the collapsing toolbar was fully expanded (vertical offset == 0) the last time the
    // dashboard was visible, so it can be restored to the same state when returning to the tab. See
    // DashboardFragment.shouldExpandToolbar().
    var isToolbarExpanded: Boolean = true
        private set

    fun onToolbarOffsetChanged(verticalOffset: Int) {
        isToolbarExpanded = verticalOffset == 0
    }

    val isAnalyticsCardsRedesignEnabled: Boolean =
        featureFlagRepository.isEnabled(FeatureFlag.ANALYTICS_CARDS_REDESIGN)

    private var _appbarState = MutableLiveData<AppbarState>()
    val appbarState: LiveData<AppbarState> = _appbarState

    private val _refreshTrigger = MutableSharedFlow<RefreshEvent>(extraBufferCapacity = 1)
    val refreshTrigger: Flow<RefreshEvent> = _refreshTrigger.asSharedFlow()

    val storeName = selectedSite.observe().map { site ->
        if (!site?.displayName.isNullOrBlank()) {
            site.displayName
        } else {
            site?.name
        } ?: resourceProvider.getString(R.string.store_name_default)
    }.asLiveData()

    val jetpackBenefitsBannerState = selectedSite.observe()
        .filterNotNull()
        .flatMapLatest { site ->
            jetpackBenefitsBannerState(site.connectionType)
        }.asLiveData()

    private val dashboardWidgets = selectedSite.observe().flatMapLatest { site ->
        if (site == null) {
            emptyFlow()
        } else {
            combine(
                dashboardRepository.widgets,
                dashboardRepository.hasNewWidgets,
                feedbackPrefs.userFeedbackIsDueObservable
            ) { configurableWidgets, hasNewWidgets, userFeedbackIsDue ->
                mapWidgetsToUiModels(site, configurableWidgets, hasNewWidgets, userFeedbackIsDue)
            }
        }
    }

    val hasNewWidgets = dashboardRepository.hasNewWidgets.asLiveData()

    private val _isScheduledImportEnabled = MutableStateFlow(false)
    val isScheduledImportEnabled: LiveData<Boolean> = _isScheduledImportEnabled.asLiveData()

    private val refreshingOnBackground = MutableStateFlow(-1)

    fun displayRefreshingIndicator() {
        refreshingOnBackground.value += 1
    }

    fun hideRefreshingIndicator() {
        val value = (refreshingOnBackground.value - 1).coerceAtLeast(-1)
        refreshingOnBackground.value = value
    }

    val dashboardCardsState = combine(
        dashboardWidgets,
        refreshingOnBackground.map { it > -1 }
    ) { widgets, isRefreshing ->
        DashboardCardsState(
            widgets = widgets,
            isRefreshing = isRefreshing
        )
    }.asLiveData()

    init {
        ConnectionChangeReceiver.getEventBus().register(this)

        launch {
            shouldShowPrivacyBanner().let {
                if (it && !PackageUtils.isTesting()) {
                    triggerEvent(DashboardEvent.ShowPrivacyBanner)
                }
            }
        }

        updateAppbarState()
        insertAIAssistantWidgetByDefault()
        observeScheduledImportState()
    }

    private fun observeScheduledImportState() {
        launch {
            analyticsScheduledImportRepository.observeIsEnabled().collect { enabled ->
                _isScheduledImportEnabled.value = enabled
            }
        }
        launch {
            analyticsScheduledImportRepository.refresh()
        }
    }

    fun onDelayedStatsInfoClicked() {
        appPrefsWrapper.hasSeenAnalyticsScheduledImportInfo = true
        triggerEvent(DashboardEvent.OpenScheduledImportInfo(isEnabled = _isScheduledImportEnabled.value))
    }

    private fun insertAIAssistantWidgetByDefault() {
        launch {
            dashboardRepository.insertAIAssistantWidgetAtTopIfMissing()
        }
    }

    private fun updateAppbarState() {
        _appbarState.value = if (isAnalyticsCardsRedesignEnabled) {
            AppbarState(showShareStoreButton = false, showAnalyticsHubButton = true)
        } else {
            AppbarState(
                showShareStoreButton = selectedSite.get().let {
                    it.isSitePublic && it.url != null
                }
            )
        }
    }

    override fun onCleared() {
        ConnectionChangeReceiver.getEventBus().unregister(this)
        super.onCleared()
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onEventMainThread(event: ConnectionChangeEvent) {
        if (event.isConnected) {
            _refreshTrigger.tryEmit(RefreshEvent())
        }
    }

    fun onPullToRefresh() {
        usageTracksEventEmitter.interacted()
        analyticsTrackerWrapper.track(AnalyticsEvent.DASHBOARD_PULLED_TO_REFRESH)
        _refreshTrigger.tryEmit(RefreshEvent(isForced = true))
        triggerEvent(RefreshJitm)
        maybeShowScheduledImportNotice()
    }

    fun onDashboardInteracted() {
        usageTracksEventEmitter.interacted()
    }

    private fun maybeShowScheduledImportNotice() {
        val shouldShow = _isScheduledImportEnabled.value &&
            hasVisibleDelayedStatsCard() &&
            !appPrefsWrapper.hasSeenAnalyticsScheduledImportInfo
        if (shouldShow) {
            triggerEvent(DashboardEvent.ShowScheduledImportNotice)
        }
    }

    private fun hasVisibleDelayedStatsCard(): Boolean =
        dashboardCardsState.value?.widgets
            ?.filterIsInstance<DashboardWidgetUiModel.ConfigurableWidget>()
            ?.any { it.widget.type in DELAYED_STATS_CARD_TYPES && it.isVisible } == true

    fun onResume() {
        _refreshTrigger.tryEmit(RefreshEvent())
    }

    fun onShareStoreClicked() {
        AnalyticsTracker.track(AnalyticsEvent.DASHBOARD_SHARE_YOUR_STORE_BUTTON_TAPPED)
        triggerEvent(
            DashboardEvent.ShareStore(storeUrl = selectedSite.get().url)
        )
    }

    fun onAnalyticsHubClicked() {
        launch {
            val range = getSelectedRangeForDashboardAnalytics().first()
            val properties = if (range.selectionType in SUPPORTED_RANGES_ON_MY_STORE_TAB) {
                mapOf(AnalyticsTracker.KEY_RANGE to range.selectionType.toDashBoardTrackingGranularityString())
            } else {
                emptyMap()
            }
            analyticsTrackerWrapper.track(AnalyticsEvent.DASHBOARD_ANALYTICS_HUB_BUTTON_TAPPED, properties)
            triggerEvent(DashboardEvent.OpenAnalyticsHub(range))
        }
    }

    fun onEditWidgetsClicked() {
        analyticsTrackerWrapper.track(
            AnalyticsEvent.DYNAMIC_DASHBOARD_EDIT_LAYOUT_BUTTON_TAPPED,
            mapOf(AnalyticsTracker.KEY_NEW_CARD_AVAILABLE to hasNewWidgets.value.toString())
        )
        triggerEvent(OpenEditWidgets)
    }

    fun onDashboardWidgetEvent(event: DashboardEvent) {
        triggerEvent(event)
    }

    fun onHideWidgetClicked(type: DashboardWidget.Type) {
        analyticsTrackerWrapper.track(
            AnalyticsEvent.DYNAMIC_DASHBOARD_HIDE_CARD_TAPPED,
            mapOf(AnalyticsTracker.KEY_TYPE to type.trackingIdentifier)
        )
        triggerEvent(OpenEditWidgets)
    }

    fun onContactSupportClicked() {
        triggerEvent(DashboardEvent.ContactSupport)
    }

    fun onShowSnackbar(@StringRes message: Int) {
        triggerEvent(Event.ShowSnackbar(message))
    }

    fun onLaunchUrlInAuthenticatedWebView(event: Event.LaunchUrlInAuthenticatedWebView) {
        triggerEvent(event)
    }

    fun trackCardInteracted(type: String) {
        analyticsTrackerWrapper.track(
            DYNAMIC_DASHBOARD_CARD_INTERACTED,
            mapOf(AnalyticsTracker.KEY_TYPE to type)
        )
    }

    fun trackPushNotificationsCardView() {
        analyticsTrackerWrapper.track(AnalyticsEvent.PUSH_NOTIFICATIONS_CARD_VIEW)
    }

    private fun mapWidgetsToUiModels(
        site: SiteModel,
        widgets: List<DashboardWidget>,
        hasNewWidgets: Boolean,
        userFeedbackIsDue: Boolean
    ): List<DashboardWidgetUiModel> = buildList {
        addAll(
            widgets.map { DashboardWidgetUiModel.ConfigurableWidget(it) }
        )

        // We add the other cards even if they should not be visible, so that the addition/deletion
        // of the cards is animated properly

        val shouldShowShareCard = !widgets.first { it.type == DashboardWidget.Type.STATS }.isAvailable &&
            site.isSitePublic &&
            site.url != null
        add(DashboardWidgetUiModel.ShareStoreWidget(shouldShowShareCard, ::onShareStoreClicked))

        add(
            // Show at the second row
            (indexOfFirst { it.isVisible } + 1).coerceIn(0..<size),
            DashboardWidgetUiModel.FeedbackWidget(
                isVisible = userFeedbackIsDue,
                onShown = {
                    analyticsTrackerWrapper.track(
                        AnalyticsEvent.APP_FEEDBACK_PROMPT,
                        mapOf(AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_FEEDBACK_SHOWN)
                    )
                },
                onPositiveClick = {
                    analyticsTrackerWrapper.track(
                        AnalyticsEvent.APP_FEEDBACK_PROMPT,
                        mapOf(AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_FEEDBACK_LIKED)
                    )
                    feedbackPrefs.lastFeedbackDate = Calendar.getInstance().time
                    triggerEvent(DashboardEvent.FeedbackPositiveAction)
                },
                onNegativeClick = {
                    analyticsTrackerWrapper.track(
                        AnalyticsEvent.APP_FEEDBACK_PROMPT,
                        mapOf(AnalyticsTracker.KEY_FEEDBACK_ACTION to AnalyticsTracker.VALUE_FEEDBACK_NOT_LIKED)
                    )
                    feedbackPrefs.lastFeedbackDate = Calendar.getInstance().time
                    triggerEvent(DashboardEvent.FeedbackNegativeAction)
                }
            )
        )

        add(
            NewWidgetsCard(
                isVisible = hasNewWidgets && !shouldShowShareCard,
                onShowCardsClick = {
                    analyticsTrackerWrapper.track(AnalyticsEvent.DYNAMIC_DASHBOARD_ADD_NEW_SECTIONS_TAPPED)
                    triggerEvent(OpenEditWidgets)
                }
            )
        )
    }

    fun onAiAssistantCardClicked() {
        trackCardInteracted(DashboardWidget.Type.AI_ASSISTANT.trackingIdentifier)
        triggerEvent(DashboardEvent.OpenAiAssistant)
    }

    private fun jetpackBenefitsBannerState(
        connectionType: SiteConnectionType
    ): Flow<JetpackBenefitsBannerUiModel?> {
        if (connectionType == SiteConnectionType.Jetpack || appPrefsWrapper.isSiteWPComSuspended) {
            return flowOf(null)
        }

        val dismissTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        return combine(
            dismissTrigger.onStart { emit(Unit) },
            pushNotificationRegistrationStatus.observe(selectedSite.getIfExists()),
            shouldShowEnablePushNotificationsUi()
        ) { _, registrationStatus, enablePnUiAvailable ->
            val durationSinceDismissal =
                (System.currentTimeMillis() - appPrefsWrapper.getJetpackBenefitsDismissalDate()).milliseconds
            val showBanner = !enablePnUiAvailable &&
                registrationStatus == Status.UNREGISTERED &&
                durationSinceDismissal >= DAYS_TO_REDISPLAY_JP_BENEFITS_BANNER.days
            JetpackBenefitsBannerUiModel(
                show = showBanner,
                onDismiss = {
                    appPrefsWrapper.recordJetpackBenefitsDismissal()
                    analyticsTrackerWrapper.track(
                        stat = FEATURE_JETPACK_BENEFITS_BANNER,
                        properties = mapOf(AnalyticsTracker.KEY_JETPACK_BENEFITS_BANNER_ACTION to "dismissed")
                    )
                    dismissTrigger.tryEmit(Unit)
                }
            )
        }
    }

    sealed interface DashboardWidgetUiModel {
        val isVisible: Boolean

        data class ConfigurableWidget(
            val widget: DashboardWidget,
        ) : DashboardWidgetUiModel {
            override val isVisible: Boolean
                get() = widget.isVisible
        }

        data class ShareStoreWidget(
            override val isVisible: Boolean,
            val onShareClicked: () -> Unit
        ) : DashboardWidgetUiModel

        data class FeedbackWidget(
            override val isVisible: Boolean,
            val onShown: () -> Unit,
            val onPositiveClick: () -> Unit,
            val onNegativeClick: () -> Unit
        ) : DashboardWidgetUiModel

        data class NewWidgetsCard(
            override val isVisible: Boolean,
            val onShowCardsClick: () -> Unit
        ) : DashboardWidgetUiModel
    }

    data class AppbarState(
        val showShareStoreButton: Boolean = false,
        val showAnalyticsHubButton: Boolean = false,
    )

    sealed class DashboardEvent : Event() {

        data object ShowPrivacyBanner : DashboardEvent()

        data class ShareStore(val storeUrl: String) : DashboardEvent()

        data object OpenEditWidgets : DashboardEvent()

        data class OpenAnalyticsHub(val rangeSelection: StatsTimeRangeSelection) : DashboardEvent()

        data object OpenAiAssistant : DashboardEvent()

        data class OpenRangePicker(
            val startDate: Date,
            val endDate: Date,
            val callback: (Date, Date) -> Unit
        ) : DashboardEvent()

        data object ContactSupport : DashboardEvent()

        data object FeedbackPositiveAction : DashboardEvent()

        data object FeedbackNegativeAction : DashboardEvent()

        data object RefreshJitm : DashboardEvent()

        data object OpenWooPushNotificationsIntroduction : DashboardEvent()

        data class OpenScheduledImportInfo(val isEnabled: Boolean) : DashboardEvent()

        data object ShowScheduledImportNotice : DashboardEvent()
    }

    data class RefreshEvent(val isForced: Boolean = false)

    data class JetpackBenefitsBannerUiModel(
        val show: Boolean = false,
        val onDismiss: () -> Unit = {}
    )

    data class DashboardWidgetMenu(
        val items: List<DashboardWidgetAction>
    )

    data class DashboardWidgetAction(
        val title: UiString,
        val action: () -> Unit
    ) {
        constructor(@StringRes titleResource: Int, action: () -> Unit) : this(
            title = UiStringRes(titleResource),
            action = action
        )
    }

    data class DashboardCardsState(
        val widgets: List<DashboardWidgetUiModel>,
        val isRefreshing: Boolean
    )
}
