package com.woocommerce.android

import android.app.Application
import android.appwidget.AppWidgetManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle.State.CREATED
import androidx.lifecycle.Lifecycle.State.DESTROYED
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.impl.WorkManagerImpl
import com.android.volley.NetworkResponse
import com.android.volley.VolleyError
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.applicationpasswords.ApplicationPasswordsNotifier
import com.woocommerce.android.background.BackgroundUpdatesDisabled
import com.woocommerce.android.config.WPComRemoteConfigRepository
import com.woocommerce.android.network.ConnectionChangeReceiver
import com.woocommerce.android.network.WPComSiteInvalidationNotifier
import com.woocommerce.android.notifications.push.RegisterDevice
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.ageeligibility.AgeEligibilityChecker
import com.woocommerce.android.ui.common.RefreshWPSettings
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.InvoluntaryLogoutReason
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.localcatalog.WooPosLocalCatalogSyncScheduler
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.viewmodel.BaseUnitTest
import dagger.Lazy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.action.AccountAction
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticator
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordGenerationScenario
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WPComSiteInvalidationEvent
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WPComSiteInvalidationReason
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.WooCommerceStore

@OptIn(ExperimentalCoroutinesApi::class)
class AppInitializerTest : BaseUnitTest() {

    private val accountStoreMock: AccountStore = mock()
    private val analyticsTrackerMock: AnalyticsTrackerWrapper = mock()
    private val applicationPasswordsNotifier = ApplicationPasswordsNotifier(analyticsTrackerMock)
    private val application: Application = mock()
    private val networkStatusMock: NetworkStatus = mock()
    private val registerDeviceMock: RegisterDevice = mock()
    private val remoteConfigRepositoryMock: WPComRemoteConfigRepository = mock()
    private val backgroundUpdatesDisabledMock: BackgroundUpdatesDisabled = mock()
    private val connectionReceiverMock: ConnectionChangeReceiver = mock()
    private val appWidgetManagerMock: AppWidgetManager = mock()
    private val workManagerMock: WorkManagerImpl = mock()
    private val selectedSiteMock: SelectedSite = mock()
    private val wooCommerceStoreMock: WooCommerceStore = mock()
    private val refreshWPSettingsMock: RefreshWPSettings = mock()
    private val prefsMock: AppPrefs = mock()
    private val accountRepositoryMock: AccountRepository = mock()
    private val posLocalCatalogSchedulerMock: WooPosLocalCatalogSyncScheduler = mock()
    private val wpComSiteInvalidationNotifier = WPComSiteInvalidationNotifier()
    private val processLifecycle = ProcessLifecycleOwner.get().lifecycle as LifecycleRegistry

    private lateinit var analyticsTrackerStaticMock: MockedStatic<AnalyticsTracker>

    private lateinit var sut: AppInitializer

    @Before
    fun setup() {
        analyticsTrackerStaticMock = mockStatic(AnalyticsTracker::class.java)
        processLifecycle.currentState = STARTED

        sut = AppInitializer().apply {
            this.accountStore = accountStoreMock
            this.analyticsTracker = analyticsTrackerMock
            this.applicationPasswordsNotifier = this@AppInitializerTest.applicationPasswordsNotifier
            this.networkStatus = networkStatusMock
            this.registerDevice = Lazy { registerDeviceMock }
            this.backgroundUpdatesDisabled = Lazy { backgroundUpdatesDisabledMock }
            this.connectionReceiver = Lazy { connectionReceiverMock }
            this.selectedSite = selectedSiteMock
            this.wooCommerceStore = wooCommerceStoreMock
            this.refreshWPSettings = Lazy { refreshWPSettingsMock }
            this.prefs = prefsMock
            this.accountRepository = Lazy { accountRepositoryMock }
            this.crashReportingSettingSync = Lazy { mock() }
            this.posLocalCatalogScheduler = posLocalCatalogSchedulerMock
            this.wpComSiteInvalidationNotifier = this@AppInitializerTest.wpComSiteInvalidationNotifier
            this.remoteConfigRepository = Lazy { remoteConfigRepositoryMock }
            this.appCoroutineScope = TestScope(coroutinesTestRule.testDispatcher)
            setPrivateApplication(application)
            setConnectionReceiverRegistered()
        }

        whenever(selectedSiteMock.getIfExists()).thenReturn(null)
    }

    @After
    fun tearDown() {
        processLifecycle.currentState = CREATED
        analyticsTrackerStaticMock.close()
    }

    @Test
    fun `given no protected POS can reopen, when an Activity resumes, then run the ordinary startup age checks`() {
        // GIVEN
        val activity = mock<ComponentActivity>()
        val lifecycle = LifecycleRegistry(activity)
        whenever(activity.lifecycle).thenReturn(lifecycle)
        lifecycle.currentState = STARTED
        val restore = mock<WooPosShouldReopenPOS>()
        val ageChecker = mock<AgeEligibilityChecker>()
        sut.shouldReopenPOS = restore
        sut.ageEligibilityChecker = Lazy { ageChecker }

        // WHEN
        sut.onActivityResumed(activity)

        // THEN
        verifyBlocking(ageChecker) { checkAgeOnStartup(activity) }
        verifyBlocking(ageChecker) { retryAfterReturningFromPlayStore(activity) }
        verifyBlocking(restore, never()) { invoke() }
        lifecycle.currentState = DESTROYED
    }

    @Test
    fun `given POS becomes protected after Main admission, when Main resumes, then age checks wait for exit`() {
        // GIVEN
        val activity = mock<MainActivity> {
            on { resolvingPOSLaunch } doReturn MutableStateFlow(false)
        }
        val lifecycle = LifecycleRegistry(activity)
        whenever(activity.lifecycle).thenReturn(lifecycle)
        lifecycle.currentState = RESUMED
        var shouldRestore = true
        val restore = mock<WooPosShouldReopenPOS> {
            on { mayReopen() } doReturn true
            on { invoke() }.doSuspendableAnswer { shouldRestore }
        }
        val ageChecker = mock<AgeEligibilityChecker>()
        sut.shouldReopenPOS = restore
        sut.ageEligibilityChecker = Lazy { ageChecker }

        // WHEN
        sut.onActivityResumed(activity)

        // THEN
        verifyBlocking(restore) { invoke() }
        verifyNoInteractions(ageChecker)

        shouldRestore = false
        sut.onActivityResumed(activity)

        verifyBlocking(ageChecker) { checkAgeOnStartup(activity) }
        verifyBlocking(ageChecker) { retryAfterReturningFromPlayStore(activity) }
        lifecycle.currentState = DESTROYED
    }

    @Test
    fun `given admission is pending, when the Activity stops before admission finishes, then skip the age checks`() {
        // GIVEN
        val activity = mock<ComponentActivity>()
        val lifecycle = LifecycleRegistry(activity)
        whenever(activity.lifecycle).thenReturn(lifecycle)
        lifecycle.currentState = RESUMED
        val read = CompletableDeferred<Boolean>()
        val restore = mock<WooPosShouldReopenPOS> {
            on { mayReopen() } doReturn true
            on { invoke() }.doSuspendableAnswer { read.await() }
        }
        val ageChecker = mock<AgeEligibilityChecker>()
        sut.shouldReopenPOS = restore
        sut.ageEligibilityChecker = Lazy { ageChecker }

        // WHEN
        sut.onActivityResumed(activity)
        lifecycle.currentState = CREATED
        read.complete(false)

        // THEN
        verifyBlocking(restore) { invoke() }
        verifyNoInteractions(ageChecker)
        lifecycle.currentState = DESTROYED
    }

    @Test
    fun `given user enabled tracking in API, when account settings fetched, then enable tracking`() {
        // given
        accountStoreMock.stub {
            on { account } doReturn AccountModel().apply {
                tracksOptOut = false
            }
        }

        // when
        sut.onAccountChanged(
            AccountStore.OnAccountChanged().apply { causeOfChange = AccountAction.FETCH_SETTINGS }
        )

        // then
        verify(analyticsTrackerMock).sendUsageStats = true
    }

    @Test
    fun `given user disabled tracking in API, when account settings fetched, then disable tracking`() {
        // given
        accountStoreMock.stub {
            on { account } doReturn AccountModel().apply {
                tracksOptOut = true
            }
        }

        // when
        sut.onAccountChanged(
            AccountStore.OnAccountChanged().apply { causeOfChange = AccountAction.FETCH_SETTINGS }
        )

        // then
        verify(analyticsTrackerMock).sendUsageStats = false
    }

    @Test
    fun `when app comes from background and network is connected, then app foreground trigger registers device`() = testBlocking {
        // GIVEN
        networkStatusMock.stub {
            on { isConnected() } doReturn true
        }
        appWidgetManagerMock.stub {
            on { installedProviders } doReturn emptyList()
        }

        // WHEN
        mockStatic(WorkManagerImpl::class.java).use {
            whenever(WorkManagerImpl.getInstance(application)).thenReturn(workManagerMock)

            mockStatic(AppWidgetManager::class.java).use {
                whenever(AppWidgetManager.getInstance(application)).thenReturn(appWidgetManagerMock)

                sut.onAppComesFromBackground()
                coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()
            }
        }

        // THEN
        verify(registerDeviceMock).kickoff(RegisterDevice.Trigger.APP_FOREGROUND)
    }

    @Test
    fun `when app comes from background, then remote config is refreshed so it runs on launch and every foreground`() =
        testBlocking {
            appWidgetManagerMock.stub {
                on { installedProviders } doReturn emptyList()
            }

            mockStatic(WorkManagerImpl::class.java).use {
                whenever(WorkManagerImpl.getInstance(application)).thenReturn(workManagerMock)

                mockStatic(AppWidgetManager::class.java).use {
                    whenever(AppWidgetManager.getInstance(application)).thenReturn(appWidgetManagerMock)

                    sut.onAppComesFromBackground()
                    coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()
                }
            }

            verify(remoteConfigRepositoryMock).refresh()
        }

    @Test
    fun `when account fetch completes, then push registration is not triggered directly`() = testBlocking {
        // WHEN
        sut.onAccountChanged(
            AccountStore.OnAccountChanged().apply { causeOfChange = AccountAction.FETCH_ACCOUNT }
        )

        // THEN
        verifyBlocking(registerDeviceMock, never()) {
            invoke(any())
        }
    }

    @Test
    fun `given unknown blog invalidation, when selected site is foregrounded, then track existing recovery`() =
        testBlocking {
            givenSelectedSite()
            sut.startWPComSiteInvalidationMonitor()

            wpComSiteInvalidationNotifier.onSiteInvalidated(
                WPComSiteInvalidationEvent(SITE_ID, WPComSiteInvalidationReason.UNKNOWN_BLOG)
            )
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            verify(analyticsTrackerMock).track(AnalyticsEvent.SELECTED_SITE_RESET_DUE_TO_UNKNOWN_BLOG)
            verifySiteRecovery()
        }

    @Test
    fun `given missing Jetpack invalidation, when selected site is foregrounded, then track new recovery`() =
        testBlocking {
            givenSelectedSite()
            sut.startWPComSiteInvalidationMonitor()

            wpComSiteInvalidationNotifier.onSiteInvalidated(
                WPComSiteInvalidationEvent(
                    SITE_ID,
                    WPComSiteInvalidationReason.JETPACK_CONNECTION_MISSING
                )
            )
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            verify(analyticsTrackerMock).track(
                AnalyticsEvent.SELECTED_SITE_RESET_DUE_TO_MISSING_JETPACK_CONNECTION
            )
            verify(analyticsTrackerMock, never()).track(AnalyticsEvent.SELECTED_SITE_RESET_DUE_TO_UNKNOWN_BLOG)
            verifySiteRecovery()
        }

    @Test
    fun `given invalidation for another site, when event is received, then do not recover`() = testBlocking {
        givenSelectedSite()
        sut.startWPComSiteInvalidationMonitor()

        wpComSiteInvalidationNotifier.onSiteInvalidated(
            WPComSiteInvalidationEvent(OTHER_SITE_ID, WPComSiteInvalidationReason.JETPACK_CONNECTION_MISSING)
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(selectedSiteMock, never()).reset(persistSynchronously = true)
    }

    @Test
    fun `given app is backgrounded, when invalidation is received, then do not recover`() = testBlocking {
        givenSelectedSite()
        processLifecycle.currentState = CREATED
        sut.startWPComSiteInvalidationMonitor()

        wpComSiteInvalidationNotifier.onSiteInvalidated(
            WPComSiteInvalidationEvent(SITE_ID, WPComSiteInvalidationReason.JETPACK_CONNECTION_MISSING)
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(selectedSiteMock, never()).reset(persistSynchronously = true)
    }

    @Test
    fun `given selected site lost WooCommerce, when site is updated, then log user out involuntarily`() = testBlocking {
        // GIVEN
        val site = SiteModel().apply {
            siteId = SITE_ID
            origin = SiteModel.ORIGIN_WPAPI
            hasWooCommerce = false
        }
        whenever(selectedSiteMock.getIfExists()).thenReturn(site)
        whenever(wooCommerceStoreMock.fetchWooCommerceSite(site)).thenReturn(WooResult(site))

        // WHEN
        triggerUpdateSelectedSite()
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        // THEN
        verify(accountRepositoryMock).logoutInvoluntarily(InvoluntaryLogoutReason.WOOCOMMERCE_NOT_AVAILABLE)
    }

    @Test
    fun `given selected site lost WooCommerce, when user is logged out, then site settings are not fetched`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                siteId = SITE_ID
                origin = SiteModel.ORIGIN_WPAPI
                hasWooCommerce = false
            }
            whenever(selectedSiteMock.getIfExists()).thenReturn(site)
            whenever(wooCommerceStoreMock.fetchWooCommerceSite(site)).thenReturn(WooResult(site))

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(wooCommerceStoreMock, never()).fetchSiteGeneralSettings(any())
            verify(wooCommerceStoreMock, never()).fetchSiteProductSettings(any())
        }

    @Test
    fun `given selected site still has WooCommerce, when site is updated, then do not log user out`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                siteId = SITE_ID
                origin = SiteModel.ORIGIN_WPAPI
                hasWooCommerce = true
            }
            whenever(selectedSiteMock.getIfExists()).thenReturn(site)
            whenever(wooCommerceStoreMock.fetchWooCommerceSite(site)).thenReturn(WooResult(site))

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(accountRepositoryMock, never()).logoutInvoluntarily(any())
        }

    @Test
    fun `given rejected site credentials, when password generation fails, then log out with site reason`() = testBlocking {
        givenSiteCredentialsStore()
        sut.startApplicationPasswordsStatusMonitor()

        applicationPasswordsNotifier.onPasswordGenerationFailed(
            WPAPINetworkError(
                BaseNetworkError(GenericErrorType.NOT_AUTHENTICATED, "Site credentials rejected"),
                CookieNonceAuthenticator.INVALID_CREDENTIALS_ERROR_CODE
            ),
            path = "wp-json/wc/v3/products",
            scenario = ApplicationPasswordGenerationScenario.GENERATION
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(accountRepositoryMock).logoutInvoluntarily(InvoluntaryLogoutReason.SITE_CREDENTIALS_REJECTED)
    }

    @Test
    fun `given HTTP 401, when password generation fails, then log out with app password reason`() = testBlocking {
        givenSiteCredentialsStore()
        sut.startApplicationPasswordsStatusMonitor()

        applicationPasswordsNotifier.onPasswordGenerationFailed(
            WPAPINetworkError(
                BaseNetworkError(
                    GenericErrorType.NOT_AUTHENTICATED,
                    "Unauthorized",
                    VolleyError(NetworkResponse(401, null, true, 0, emptyList()))
                )
            ),
            path = "wp-json/wc/v3/products",
            scenario = ApplicationPasswordGenerationScenario.REGENERATION
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(accountRepositoryMock).logoutInvoluntarily(InvoluntaryLogoutReason.APPLICATION_PASSWORD_UNAUTHORIZED)
    }

    @Test
    fun `given another generation error, when received, then do not log out`() = testBlocking {
        givenSiteCredentialsStore()
        sut.startApplicationPasswordsStatusMonitor()

        applicationPasswordsNotifier.onPasswordGenerationFailed(
            WPAPINetworkError(BaseNetworkError(GenericErrorType.SERVER_ERROR, "Server error")),
            path = "wp-json/wc/v3/products",
            scenario = ApplicationPasswordGenerationScenario.GENERATION
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(accountRepositoryMock, never()).logoutInvoluntarily(any())
    }

    @Test
    fun `given a jetpack store, when site credentials are rejected, then do not log out`() = testBlocking {
        whenever(selectedSiteMock.connectionType).thenReturn(SiteConnectionType.Jetpack)
        sut.startApplicationPasswordsStatusMonitor()

        applicationPasswordsNotifier.onPasswordGenerationFailed(
            WPAPINetworkError(
                BaseNetworkError(GenericErrorType.NOT_AUTHENTICATED, "Site credentials rejected"),
                CookieNonceAuthenticator.INVALID_CREDENTIALS_ERROR_CODE
            ),
            path = "wp-json/wc/v3/products",
            scenario = ApplicationPasswordGenerationScenario.GENERATION
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(accountRepositoryMock, never()).logoutInvoluntarily(any())
    }

    @Test
    fun `given no selected site, when site credentials are rejected, then do not log out`() = testBlocking {
        sut.startApplicationPasswordsStatusMonitor()

        applicationPasswordsNotifier.onPasswordGenerationFailed(
            WPAPINetworkError(
                BaseNetworkError(GenericErrorType.NOT_AUTHENTICATED, "Site credentials rejected"),
                CookieNonceAuthenticator.INVALID_CREDENTIALS_ERROR_CODE
            ),
            path = "wp-json/wc/v3/products",
            scenario = ApplicationPasswordGenerationScenario.GENERATION
        )
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        verify(accountRepositoryMock, never()).logoutInvoluntarily(any())
    }

    @Test
    fun `given the same store is still selected, when the fetched site changed, then the selected site is updated`() =
        testBlocking {
            // GIVEN
            val fetched = site(id = 1, name = "New name")
            givenSiteFetch(selected = site(id = 1, name = "Old name"), fetched = fetched)

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(selectedSiteMock).set(fetched)
        }

    @Test
    fun `given another store is selected during the fetch, when the fetched site changed, then it is not selected`() =
        testBlocking {
            // GIVEN
            givenSiteFetch(
                selected = site(id = 1, name = "Old name"),
                fetched = site(id = 1, name = "New name"),
                selectedAfterFetch = site(id = 2, name = "Other store")
            )

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(selectedSiteMock, never()).set(any())
        }

    @Test
    fun `given the user logs out during the fetch, when the fetched site changed, then it is not selected`() =
        testBlocking {
            // GIVEN
            givenSiteFetch(
                selected = site(id = 1, name = "Old name"),
                fetched = site(id = 1, name = "New name"),
                selectedAfterFetch = null
            )

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(selectedSiteMock, never()).set(any())
        }

    @Test
    fun `given the fetched site equals the selected one, when the site is updated, then the selected site is kept`() =
        testBlocking {
            // GIVEN
            givenSiteFetch(selected = site(id = 1, name = "Store"), fetched = site(id = 1, name = "Store"))

            // WHEN
            triggerUpdateSelectedSite()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(selectedSiteMock, never()).set(any())
        }

    @Test
    fun `given the selected site is refreshed with new data, when observing site changes, then no catalog sync starts`() =
        testBlocking {
            // GIVEN
            val siteFlow = MutableStateFlow<SiteModel?>(site(id = 1, name = "Old name"))
            whenever(selectedSiteMock.observe()).thenReturn(siteFlow)
            sut.observeSiteChangesForCatalogSync()
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // WHEN
            siteFlow.value = site(id = 1, name = "New name")
            coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

            // THEN
            verify(posLocalCatalogSchedulerMock, never()).triggerManualFullCatalogSync()
        }

    @Test
    fun `given a store is selected, when a different store is selected, then a catalog sync starts`() = testBlocking {
        // GIVEN
        val siteFlow = MutableStateFlow<SiteModel?>(site(id = 1, name = "Store"))
        whenever(selectedSiteMock.observe()).thenReturn(siteFlow)
        sut.observeSiteChangesForCatalogSync()
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        // WHEN
        siteFlow.value = site(id = 2, name = "Other store")
        coroutinesTestRule.testDispatcher.scheduler.advanceUntilIdle()

        // THEN
        verify(posLocalCatalogSchedulerMock, times(1)).triggerManualFullCatalogSync()
    }

    private fun givenSelectedSite() {
        whenever(selectedSiteMock.getOrNull()).thenReturn(
            SiteModel().apply { siteId = SITE_ID }
        )
    }

    private suspend fun givenSiteFetch(
        selected: SiteModel,
        fetched: SiteModel,
        selectedAfterFetch: SiteModel? = selected
    ) {
        whenever(selectedSiteMock.getIfExists()).thenReturn(selected)
        whenever(selectedSiteMock.getOrNull()).thenReturn(selectedAfterFetch)
        whenever(wooCommerceStoreMock.fetchWooCommerceSite(selected)).thenReturn(WooResult(fetched))
    }

    private fun site(id: Int, name: String) = SiteModel().apply {
        this.id = id
        this.name = name
        setHasWooCommerce(true)
    }

    private fun verifySiteRecovery() {
        verify(prefsMock).sitePickerErrorMessage = R.string.site_picker_unknown_blog_error
        verify(selectedSiteMock).reset(persistSynchronously = true)
    }

    private fun AppInitializer.setPrivateApplication(application: Application) {
        AppInitializer::class.java.getDeclaredField("application").apply {
            isAccessible = true
            set(this@setPrivateApplication, application)
        }
    }

    private fun AppInitializer.setConnectionReceiverRegistered() {
        AppInitializer::class.java.getDeclaredField("connectionReceiverRegistered").apply {
            isAccessible = true
            setBoolean(this@setConnectionReceiverRegistered, true)
        }
    }

    private fun triggerUpdateSelectedSite() {
        val task = AppInitializer::class.java.getDeclaredField("updateSelectedSite").apply {
            isAccessible = true
        }.get(sut)
        task.javaClass.getDeclaredMethod("run").apply { isAccessible = true }.invoke(task)
    }

    private fun AppInitializer.startWPComSiteInvalidationMonitor() {
        AppInitializer::class.java.getDeclaredMethod("monitorWPComSiteInvalidations").apply {
            isAccessible = true
            invoke(this@startWPComSiteInvalidationMonitor)
        }
    }

    private fun AppInitializer.startApplicationPasswordsStatusMonitor() {
        AppInitializer::class.java.getDeclaredMethod("monitorApplicationPasswordsStatus").apply {
            isAccessible = true
            invoke(this@startApplicationPasswordsStatusMonitor)
        }
        coroutinesTestRule.testDispatcher.scheduler.runCurrent()
    }

    private fun givenSiteCredentialsStore() {
        whenever(selectedSiteMock.connectionType).thenReturn(SiteConnectionType.ApplicationPasswords)
    }

    private companion object {
        const val SITE_ID = 123L
        const val OTHER_SITE_ID = 456L
    }
}
