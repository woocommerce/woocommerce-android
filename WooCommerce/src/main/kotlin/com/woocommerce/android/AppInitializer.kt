package com.woocommerce.android

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.automattic.android.tracks.crashlogging.CrashLogging
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.applicationpasswords.ApplicationPasswordsNotifier
import com.woocommerce.android.background.BackgroundUpdatesDisabled
import com.woocommerce.android.background.UpdateDataOnBackgroundWorker
import com.woocommerce.android.config.LoggedOutFeatureFlagsFetcher
import com.woocommerce.android.config.WPComRemoteConfigRepository
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.extensions.lesserThan
import com.woocommerce.android.extensions.pastTimeDeltaFromNowInDays
import com.woocommerce.android.network.ConnectionChangeReceiver
import com.woocommerce.android.network.WPComSiteInvalidationNotifier
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.push.FCMRefreshWorker
import com.woocommerce.android.notifications.push.RegisterDevice
import com.woocommerce.android.notifications.push.RegisterDevice.Trigger.APP_FOREGROUND
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.RateLimitedTask
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.tools.SiteConnectionType.ApplicationPasswords
import com.woocommerce.android.tools.connectionType
import com.woocommerce.android.tracker.SendTelemetry
import com.woocommerce.android.tracker.TrackStoreSnapshot
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityChecker
import com.woocommerce.android.ui.appwidgets.getWidgetName
import com.woocommerce.android.ui.blaze.notification.BlazeCampaignsObserver
import com.woocommerce.android.ui.common.RefreshWPSettings
import com.woocommerce.android.ui.common.UserEligibilityFetcher
import com.woocommerce.android.ui.jitm.JitmStoreInMemoryCache
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.InvoluntaryLogoutReason
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.prefs.CrashReportingSettingSync
import com.woocommerce.android.ui.shortcuts.AppShortcutsHandler
import com.woocommerce.android.ui.woopos.common.util.WooPosSurveysNotificationScheduler
import com.woocommerce.android.ui.woopos.localcatalog.WooPosLocalCatalogSyncScheduler
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.roles.pin.WooPosClearLocalPINData
import com.woocommerce.android.ui.woopos.roles.pin.clearOnStartup
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import com.woocommerce.android.ui.woopos.root.WooPosEntryActivity
import com.woocommerce.android.util.AppThemeUtils
import com.woocommerce.android.util.ApplicationEdgeToEdgeEnabler
import com.woocommerce.android.util.ApplicationLifecycleMonitor
import com.woocommerce.android.util.ApplicationLifecycleMonitor.ApplicationLifecycleListener
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import com.woocommerce.android.util.PackageUtils
import com.woocommerce.android.util.REGEX_API_JETPACK_TUNNEL_METHOD
import com.woocommerce.android.util.REGEX_API_NUMERIC_PARAM
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import com.woocommerce.android.util.WooLog.T.DASHBOARD
import com.woocommerce.android.util.WooLog.T.UTILS
import com.woocommerce.android.util.crashlogging.UploadEncryptedLogs
import com.woocommerce.android.widgets.AppRatingDialog
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.action.AccountAction
import org.wordpress.android.fluxc.generated.AccountActionBuilder
import org.wordpress.android.fluxc.logging.FluxCCrashLogger
import org.wordpress.android.fluxc.logging.FluxCCrashLoggerProvider
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticator
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.OnJetpackTimeoutError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WPComSiteInvalidationReason
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.AccountStore.OnAccountChanged
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.fluxc.utils.ErrorUtils.OnUnexpectedError
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("TooManyFunctions")
class AppInitializer @Inject constructor() : ApplicationLifecycleListener {
    companion object {
        private const val SECONDS_BETWEEN_SITE_UPDATE = 60 * 60 // 1 hour
        private const val UNAUTHORIZED_STATUS_CODE = 401
        private const val CARD_READER_USAGE_THIRTY_DAYS = 30
        private const val POS_LOCAL_CATALOG_SYNC_INITIAL_DELAY_MILLISECONDS = 2000L
    }

    @Inject lateinit var crashLogging: CrashLogging

    @Inject lateinit var fluxCCrashLogger: FluxCCrashLogger

    @Inject lateinit var dispatcher: Dispatcher

    @Inject lateinit var clearLocalPINData: WooPosClearLocalPINData

    @Inject lateinit var accountStore: AccountStore

    @Inject lateinit var accountRepository: Lazy<AccountRepository>

    @Inject lateinit var siteStore: SiteStore // Required to ensure the SiteStore is initialized

    @Inject lateinit var wooCommerceStore: WooCommerceStore // Required to ensure the WooCommerceStore is initialized

    @Inject lateinit var selectedSite: SelectedSite

    @Inject lateinit var currencyFormatter: CurrencyFormatter

    @Inject lateinit var networkStatus: NetworkStatus

    @Inject lateinit var userEligibilityFetcher: Lazy<UserEligibilityFetcher>

    @Inject lateinit var refreshWPSettings: Lazy<RefreshWPSettings>

    @Inject lateinit var uploadEncryptedLogs: UploadEncryptedLogs

    @Inject lateinit var sendTelemetry: SendTelemetry

    // Required to ensure feature flags are initialized
    @Inject lateinit var featureFlagRepository: FeatureFlagRepository

    @Inject lateinit var shouldReopenPOS: WooPosShouldReopenPOS

    @Inject lateinit var remoteConfigRepository: Lazy<WPComRemoteConfigRepository>

    @Inject lateinit var siteObserver: Lazy<SiteObserver>

    @Inject lateinit var loggedOutFeatureFlagsFetcher: Lazy<LoggedOutFeatureFlagsFetcher>

    @Inject lateinit var blazeCampaignsObserver: BlazeCampaignsObserver

    @Inject lateinit var wooLog: WooLog

    @Inject lateinit var registerDevice: Lazy<RegisterDevice>

    @Inject lateinit var applicationPasswordsNotifier: ApplicationPasswordsNotifier

    @Inject lateinit var wpComSiteInvalidationNotifier: WPComSiteInvalidationNotifier

    @Inject lateinit var analyticsTracker: AnalyticsTrackerWrapper

    // Listens for changes in device connectivity
    @Inject lateinit var connectionReceiver: Lazy<ConnectionChangeReceiver>

    @Inject lateinit var prefs: AppPrefs

    @Inject lateinit var getWooVersion: GetWooCorePluginCachedVersion

    @Inject lateinit var ageEligibilityChecker: Lazy<AgeEligibilityChecker>

    @Inject
    @AppCoroutineScope
    lateinit var appCoroutineScope: CoroutineScope

    @Inject lateinit var cardReaderOnboardingChecker: Lazy<CardReaderOnboardingChecker>

    @Inject lateinit var jitmStoreInMemoryCache: Lazy<JitmStoreInMemoryCache>

    @Inject lateinit var trackStoreSnapshot: Lazy<TrackStoreSnapshot>

    @Inject lateinit var notificationChannelsHandler: NotificationChannelsHandler

    @Inject lateinit var backgroundUpdatesDisabled: Lazy<BackgroundUpdatesDisabled>

    @Inject lateinit var edgeToEdgeEnabler: ApplicationEdgeToEdgeEnabler

    @Inject lateinit var posLocalCatalogScheduler: WooPosLocalCatalogSyncScheduler

    @Inject lateinit var wooPosSurveysNotificationScheduler: Lazy<WooPosSurveysNotificationScheduler>

    @Inject lateinit var appShortcutsHandler: AppShortcutsHandler

    @Inject lateinit var crashReportingSettingSync: Lazy<CrashReportingSettingSync>

    private var connectionReceiverRegistered = false

    private lateinit var application: Application

    /**
     * Update WP.com and WooCommerce settings in a background task.
     */
    private val updateSelectedSite: RateLimitedTask = object : RateLimitedTask(SECONDS_BETWEEN_SITE_UPDATE) {
        override fun run(): Boolean {
            selectedSite.getIfExists()?.let { site ->
                val refreshWPSettings = refreshWPSettings.get()
                appCoroutineScope.launch {
                    wooCommerceStore.fetchWooCommerceSite(site).model?.let {
                        val current = selectedSite.getOrNull()
                        if (!it.hasWooCommerce && it.connectionType == ApplicationPasswords) {
                            // The previously selected site doesn't have Woo anymore, take the user to the login screen
                            WooLog.w(T.LOGIN, "Selected site no longer has WooCommerce")
                            accountRepository.get()
                                .logoutInvoluntarily(InvoluntaryLogoutReason.WOOCOMMERCE_NOT_AVAILABLE)
                            restartMainActivity()
                            return@launch
                        } else if (current?.id == it.id && current != it) {
                            selectedSite.set(it)
                        }
                        if (it.connectionType != ApplicationPasswords && it.isApplicationPasswordsSupported) {
                            analyticsTracker.track(AnalyticsEvent.JETPACK_SITE_ELIGIBLE_FOR_APP_PASSWORD_SUPPORT)
                        }
                    }
                    wooCommerceStore.fetchSiteGeneralSettings(site)
                    wooCommerceStore.fetchSiteProductSettings(site)
                    refreshWPSettings(site)
                }
            }
            return true
        }
    }

    fun init(application: Application) {
        this.application = application

        crashLogging.initialize()
        Thread.setDefaultUncaughtExceptionHandler(
            UncaughtErrorsHandler(
                context = application,
                baseHandler = Thread.getDefaultUncaughtExceptionHandler(),
                crashLogger = crashLogging
            )
        )

        // Apply Theme
        AppThemeUtils.setAppTheme()

        dispatcher.register(this)

        FluxCCrashLoggerProvider.initLogger(fluxCCrashLogger)

        AppRatingDialog.init(application)

        clearLocalPINData.clearOnStartup(appCoroutineScope, accountRepository)

        initAnalytics()

        notificationChannelsHandler.init()

        // Developers can uncomment the line below to clear the db tables at startup
        // wellSqlConfig.resetDatabase()

        val lifecycleMonitor = ApplicationLifecycleMonitor(this)
        application.registerActivityLifecycleCallbacks(lifecycleMonitor)
        application.registerComponentCallbacks(lifecycleMonitor)
        application.registerActivityLifecycleCallbacks(edgeToEdgeEnabler)

        trackStartupAnalytics()

        uploadEncryptedLogs()

        appCoroutineScope.launch {
            sendTelemetry(BuildConfig.VERSION_NAME).collect { result ->
                wooLog.i(UTILS, "WCTracker telemetry result: $result")
            }
        }
        appCoroutineScope.launch {
            siteObserver.get().observeAndUpdateSelectedSiteData()
        }
        appCoroutineScope.launch { loggedOutFeatureFlagsFetcher.get().fetchInBackground() }
        appCoroutineScope.launch { currencyFormatter.observeSiteSettings() }
        appCoroutineScope.launch { blazeCampaignsObserver.observeAndScheduleNotifications() }

        monitorApplicationPasswordsStatus()

        monitorWPComSiteInvalidations()

        // Schedule worker to refresh FCM token periodically
        FCMRefreshWorker.schedule(application)
        if (prefs.getFCMToken().isEmpty()) {
            FCMRefreshWorker.run(application)
        }

        posLocalCatalogScheduler.schedulePeriodicFullCatalogSync()
        observeSiteChangesForCatalogSync()

        appShortcutsHandler.init()
    }

    @Suppress("DEPRECATION")
    override fun onAppComesFromBackground() {
        trackApplicationOpened()

        // Also runs on cold start, so this is the launch fetch too.
        appCoroutineScope.launch { remoteConfigRepository.get().refresh() }

        clearRefreshDataPeriodically()
        backgroundUpdatesDisabled.get()()

        if (!connectionReceiverRegistered) {
            connectionReceiverRegistered = true
            application.registerReceiver(
                connectionReceiver.get(),
                IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
            )
        }

        if (networkStatus.isConnected()) {
            updateSelectedSite.runIfNotLimited()

            registerDevice.get().kickoff(APP_FOREGROUND)
        }
    }

    override fun onFirstActivityResumed(activity: Activity) {
        // App is completely restarted
        if (networkStatus.isConnected()) {
            if (accountStore.hasAccessToken()) {
                // Update the WPCom account if the user is signed in using a WPCom account
                dispatcher.dispatch(AccountActionBuilder.newFetchAccountAction())
                dispatcher.dispatch(AccountActionBuilder.newFetchSettingsAction())
            }

            // Update the list of sites
            appCoroutineScope.launch {
                wooCommerceStore.fetchWooCommerceSites()

                // Added to fix this crash
                // https://github.com/woocommerce/woocommerce-android/issues/4842
                if (selectedSite.getSelectedSiteId() != -1 &&
                    !selectedSite.exists()
                ) {
                    // The previously selected site is not connected anymore, take the user to the site picker
                    WooLog.i(DASHBOARD, "Selected site no longer exists, showing site picker")
                    restartMainActivity()
                }
            }

            if (selectedSite.exists()) {
                val userEligibilityFetcher = userEligibilityFetcher.get()
                val cardReaderOnboardingChecker = cardReaderOnboardingChecker.get()
                val jitmStoreInMemoryCache = jitmStoreInMemoryCache.get()
                val trackStoreSnapshot = trackStoreSnapshot.get()
                appCoroutineScope.launch {
                    userEligibilityFetcher.fetchUserInfo().onSuccess {
                        if (!it.isEligible) {
                            WooLog.w(T.LOGIN, "Current user is not eligible to access the current site")
                            restartMainActivity()
                        }
                    }

                    buildList {
                        val isIPPUser = Date(
                            prefs.getCardReaderLastSuccessfulPaymentTime()
                        ).pastTimeDeltaFromNowInDays lesserThan CARD_READER_USAGE_THIRTY_DAYS

                        if (isIPPUser) {
                            add(
                                async {
                                    cardReaderOnboardingChecker.invalidateCache()
                                    cardReaderOnboardingChecker.getOnboardingState()
                                }
                            )
                        }

                        add(async { jitmStoreInMemoryCache.init() })
                        add(async { trackStoreSnapshot() })
                        add(async { wooPosSurveysNotificationScheduler.get().scheduleCurrentUserSurveyNotification() })
                    }.awaitAll()
                }
            }
        }
    }

    override fun onActivityResumed(activity: Activity) {
        val owner = activity as? LifecycleOwner ?: return
        if (activity is WooPosEntryActivity) return
        WooPosActivity.onTaskActivityResumed(activity)
        owner.lifecycleScope.launch {
            if (WooPosActivity.requiresStartupAdmission(shouldReopenPOS)) {
                owner.lifecycle.currentStateFlow.first { it.isAtLeast(RESUMED) }
                if (!WooPosActivity.awaitStartupAdmission(activity, shouldReopenPOS)) return@launch
                if (owner.lifecycle.currentState != RESUMED) return@launch
            }
            ageEligibilityChecker.get().checkAgeOnStartup(activity)
            ageEligibilityChecker.get().retryAfterReturningFromPlayStore(activity)
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (WooPosActivity.requiresStartupAdmission(shouldReopenPOS)) {
            WooPosActivity.containMainTask(activity, shouldReopenPOS)
        }
    }

    override fun onAppGoesToBackground() {
        AnalyticsTracker.track(AnalyticsEvent.APPLICATION_CLOSED)
        refreshDataPeriodically()

        if (connectionReceiverRegistered) {
            connectionReceiverRegistered = false
            application.unregisterReceiver(connectionReceiver.get())
        }
    }

    private val isAppInForeground: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(STARTED)

    private fun restartMainActivity() {
        if (isAppInForeground) {
            val intent = Intent(application, MainActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            application.startActivity(intent)
        }
    }

    private fun monitorApplicationPasswordsStatus() {
        suspend fun logUserOut(reason: InvoluntaryLogoutReason) {
            accountRepository.get().logoutInvoluntarily(reason)
            restartMainActivity()
        }

        appCoroutineScope.launch {
            // Log user out if the Application Passwords feature gets disabled
            applicationPasswordsNotifier.featureUnavailableEvents
                .onEach {
                    if (selectedSite.connectionType == SiteConnectionType.ApplicationPasswords) {
                        WooLog.w(T.LOGIN, "Application Passwords support has been disabled in the current site")
                        logUserOut(InvoluntaryLogoutReason.APPLICATION_PASSWORDS_DISABLED)
                    }
                }.launchIn(this)

            // Log user out if the saved site credentials or application password are rejected
            applicationPasswordsNotifier.passwordGenerationFailures
                .onEach { failure ->
                    val reason = when {
                        failure.networkError.errorCode ==
                            CookieNonceAuthenticator.INVALID_CREDENTIALS_ERROR_CODE ->
                            InvoluntaryLogoutReason.SITE_CREDENTIALS_REJECTED

                        failure.networkError.volleyError?.networkResponse?.statusCode == UNAUTHORIZED_STATUS_CODE ->
                            InvoluntaryLogoutReason.APPLICATION_PASSWORD_UNAUTHORIZED

                        else -> null
                    }
                    if (reason != null && selectedSite.connectionType == SiteConnectionType.ApplicationPasswords) {
                        WooLog.w(
                            T.LOGIN,
                            "Logging out because application password generation failed: ${reason.trackingValue}"
                        )
                        logUserOut(reason)
                    }
                }.launchIn(this)
        }
    }

    private fun monitorWPComSiteInvalidations() {
        appCoroutineScope.launch {
            // Reset the selected site and route the user to the site picker when WPCom invalidates it.
            wpComSiteInvalidationNotifier.siteInvalidationEvents
                .onEach { event ->
                    val selected = selectedSite.getOrNull() ?: return@onEach
                    // siteId is the WPCom blog id; ignore non-WPCom (0) and other sites
                    if (event.siteId == 0L || event.siteId != selected.siteId) return@onEach
                    // Only recover while in the foreground; resetting in the background would strip the
                    // selected site without being able to route to the picker. A foreground request will
                    // fail again and trigger recovery then.
                    if (!isAppInForeground) return@onEach
                    when (event.reason) {
                        WPComSiteInvalidationReason.UNKNOWN_BLOG -> {
                            WooLog.w(
                                T.LOGIN,
                                "Received unknown_blog for the selected site, resetting selected site"
                            )
                            analyticsTracker.track(AnalyticsEvent.SELECTED_SITE_RESET_DUE_TO_UNKNOWN_BLOG)
                        }

                        WPComSiteInvalidationReason.JETPACK_CONNECTION_MISSING -> {
                            WooLog.w(
                                T.LOGIN,
                                "Received missing Jetpack connection for the selected site, resetting selected site"
                            )
                            analyticsTracker.track(
                                AnalyticsEvent.SELECTED_SITE_RESET_DUE_TO_MISSING_JETPACK_CONNECTION
                            )
                        }
                    }
                    prefs.sitePickerErrorMessage = R.string.site_picker_unknown_blog_error
                    selectedSite.reset(persistSynchronously = true)
                    restartMainActivity()
                }.launchIn(this)
        }
    }

    private fun initAnalytics() {
        AnalyticsTracker.init(
            application,
            selectedSite,
            prefs,
            getWooVersion,
            appCoroutineScope,
        )

        AnalyticsTracker.refreshMetadata(accountStore.account?.userName)
    }

    private fun trackStartupAnalytics() {
        // Track app upgrade and install
        val versionCode = PackageUtils.getVersionCode(application)
        val oldVersionCode = prefs.getLastAppVersionCode()

        when {
            oldVersionCode == 0 -> {
                AnalyticsTracker.track(AnalyticsEvent.APPLICATION_INSTALLED)
                // Store the current app version code to SharedPrefs, even if the value is -1
                // to prevent duplicate install events being called
                prefs.setLastAppVersionCode(versionCode)
            }

            oldVersionCode < versionCode -> {
                // Track upgrade event only if oldVersionCode is not -1, to prevent
                // duplicate upgrade events being called
                if (oldVersionCode > PackageUtils.PACKAGE_VERSION_CODE_DEFAULT) {
                    AnalyticsTracker.track(AnalyticsEvent.APPLICATION_UPGRADED)
                }

                // store the latest version code to SharedPrefs, only if the value
                // is greater than the stored version code
                prefs.setLastAppVersionCode(versionCode)
            }

            versionCode == PackageUtils.PACKAGE_VERSION_CODE_DEFAULT -> {
                // we are not able to read the current app version code
                // track this event along with the last stored version code
                AnalyticsTracker.track(
                    AnalyticsEvent.APPLICATION_VERSION_CHECK_FAILED,
                    mapOf(AnalyticsTracker.KEY_LAST_KNOWN_VERSION_CODE to oldVersionCode)
                )
            }
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onAccountChanged(event: OnAccountChanged) {
        if (event.causeOfChange == AccountAction.FETCH_SETTINGS) {
            analyticsTracker.sendUsageStats = !accountStore.account.tracksOptOut
            val crashReportingSettingSync = crashReportingSettingSync.get()
            appCoroutineScope.launch { crashReportingSettingSync() }
        }
    }

    fun observeSiteChangesForCatalogSync() {
        appCoroutineScope.launch {
            selectedSite.observe()
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .drop(1) // invoke only on site change not on app initialization
                .collect { selectedSite ->
                    if (selectedSite != null) {
                        delay(POS_LOCAL_CATALOG_SYNC_INITIAL_DELAY_MILLISECONDS)
                        posLocalCatalogScheduler.triggerManualFullCatalogSync()
                    }
                }
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onUnexpectedError(event: OnUnexpectedError) {
        with(event) {
            crashLogging.sendReport(exception = exception, message = "FluxC: ${exception.message}: $description")
        }
    }

    @Suppress("unused")
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onJetpackTimeoutError(event: OnJetpackTimeoutError) {
        with(event) {
            // Replace numeric IDs with a placeholder so events can be aggregated
            val genericPath = apiPath?.replace(REGEX_API_NUMERIC_PARAM, "/ID/")
            val protocol = REGEX_API_JETPACK_TUNNEL_METHOD.find(apiPath ?: "")?.groups?.get(1)?.value ?: ""

            val properties = mapOf(
                "path" to genericPath,
                "protocol" to protocol,
                "times_retried" to timesRetried.toString()
            )
            AnalyticsTracker.track(AnalyticsEvent.JETPACK_TUNNEL_TIMEOUT, properties)
        }
    }

    private fun trackApplicationOpened() {
        val widgetManager = AppWidgetManager.getInstance(application)

        val widgets = widgetManager.installedProviders.filter { providerInfo ->
            // We only care about WooCommerce widgets so we filter providerInfo by packageName
            // and we also check that it has at least one widget id (at least one widget installed)
            providerInfo.provider.packageName == application.packageName &&
                widgetManager.getAppWidgetIds(providerInfo.provider).isNotEmpty()
        }.map { providerInfo -> providerInfo.getWidgetName() }

        AnalyticsTracker.track(
            stat = AnalyticsEvent.APPLICATION_OPENED,
            properties = mapOf(AnalyticsTracker.KEY_WIDGETS to widgets)
        )
    }

    private fun refreshDataPeriodically() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val dataSyncWorkRequest = PeriodicWorkRequestBuilder<UpdateDataOnBackgroundWorker>(
            UpdateDataOnBackgroundWorker.REFRESH_TIME,
            TimeUnit.HOURS
        )
            .setInitialDelay(
                UpdateDataOnBackgroundWorker.REFRESH_TIME,
                TimeUnit.HOURS
            )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(application).enqueueUniquePeriodicWork(
            UpdateDataOnBackgroundWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            dataSyncWorkRequest
        )
    }

    private fun clearRefreshDataPeriodically() {
        WorkManager.getInstance(application).cancelUniqueWork(UpdateDataOnBackgroundWorker.WORK_NAME)
    }
}
