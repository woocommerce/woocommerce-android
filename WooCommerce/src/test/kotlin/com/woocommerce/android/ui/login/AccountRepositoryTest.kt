package com.woocommerce.android.ui.login

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.FakeDispatcher
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.config.LoggedOutFeatureFlagsFetcher
import com.woocommerce.android.config.WPComRemoteFeatureFlagRepository
import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.notifications.push.PushNotificationRepository
import com.woocommerce.android.notifications.push.RegisterDevice
import com.woocommerce.android.support.zendesk.ZendeskSettings
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.common.webview.ClearWebViewData
import com.woocommerce.android.ui.sitepicker.sitevisibility.VisibleWooSitesDataStore
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.pin.WooPosClearLocalPINData
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINError
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.yield
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.given
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.action.AccountAction
import org.wordpress.android.fluxc.action.SiteAction
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.SiteCookieJar
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsStore
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.AccountStore.AccountError
import org.wordpress.android.fluxc.store.AccountStore.AccountErrorType
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.SiteStore.OnApplicationPasswordDeleted
import org.wordpress.android.fluxc.store.account.CloseAccountStore
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountRepositoryTest : BaseUnitTest() {
    @Rule
    @JvmField
    val temporaryFolder = TemporaryFolder()

    private val accountStore: AccountStore = mock()
    private val siteStore: SiteStore = mock()
    private val closeAccountStore: CloseAccountStore = mock()
    private val selectedSite: SelectedSite = mock()
    private val zendeskSettings: ZendeskSettings = mock()
    private val appPrefs: AppPrefs = mock()
    private val visibleWooSitesDataStore: VisibleWooSitesDataStore = mock()
    private val pushNotificationRepository: PushNotificationRepository = mock()
    private val registerDevice: RegisterDevice = mock()
    private val posDataStore: DataStore<Preferences> = mock()
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private val remoteFeatureFlagRepository: WPComRemoteFeatureFlagRepository = mock()
    private val loggedOutFeatureFlagsFetcher: LoggedOutFeatureFlagsFetcher = mock()
    private val notificationMessageHandler: NotificationMessageHandler = mock()
    private val localPINStore: WooPosLocalPINStore = mock {
        on { clearAll(any()) } doReturn Result.success(Unit)
    }
    private val applicationPasswordsStore: ApplicationPasswordsStore = mock()
    private val clearWebViewData: ClearWebViewData = mock()
    private val siteCookieJar: SiteCookieJar = mock()
    private val rateLimiter: WooPosLocalRateLimiter = mock {
        on { clearAllAttempts(any()) } doReturn Result.success(Unit)
    }
    private val appCoroutineScope = CoroutineScope(coroutinesTestRule.testDispatcher)
    private val dispatcher = FakeDispatcher().apply {
        registerActionHandler(AccountAction.SIGN_OUT) {
            appCoroutineScope.launch {
                yield()
                emitChange(AccountStore.OnAccountChanged())
            }
        }
    }

    private val repository = createRepository(posDataStore)

    private fun createRepository(posDataStore: DataStore<Preferences>) = AccountRepository(
        accountStore = accountStore,
        siteStore = siteStore,
        closeAccountStore = closeAccountStore,
        selectedSite = selectedSite,
        dispatcher = dispatcher,
        zendeskSettings = zendeskSettings,
        prefs = appPrefs,
        appCoroutineScope = appCoroutineScope,
        siteVisibilityDataStore = visibleWooSitesDataStore,
        dispatchers = coroutinesTestRule.testDispatchers,
        pushNotificationRepository = pushNotificationRepository,
        registerDevice = registerDevice,
        posDataStore = posDataStore,
        analyticsTracker = analyticsTracker,
        clearLocalPINData = WooPosClearLocalPINData(localPINStore, rateLimiter, mock()),
        remoteFeatureFlagRepository = remoteFeatureFlagRepository,
        loggedOutFeatureFlagsFetcher = loggedOutFeatureFlagsFetcher,
        notificationMessageHandler = notificationMessageHandler,
        applicationPasswordsStore = applicationPasswordsStore,
        clearWebViewData = clearWebViewData,
        siteCookieJar = siteCookieJar,
    )

    @Test
    fun `given wp-com session with an email, when session label is read, then email is returned`() {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.account).willReturn(AccountModel().apply { userId = 1L; email = "me@example.com" })

        // WHEN
        val label = repository.getCurrentSessionLabel()

        // THEN
        assertThat(label).isEqualTo("me@example.com")
    }

    @Test
    fun `given wp-com session with a blank email, when session label is read, then username is returned`() {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.account).willReturn(
            AccountModel().apply { userId = 1L; email = ""; userName = "shop-manager" }
        )

        // WHEN
        val label = repository.getCurrentSessionLabel()

        // THEN
        assertThat(label).isEqualTo("@shop-manager")
    }

    @Test
    fun `given application passwords session, when session label is read, then site host is returned`() {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(false)
        lenient().doReturn(AccountModel().apply { userId = 1L; email = "stale@example.com" })
            .whenever(accountStore).getAccount()
        given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
        given(selectedSite.getOrNull()).willReturn(SiteModel().apply { url = "https://store.example.com/shop" })

        // WHEN
        val label = repository.getCurrentSessionLabel()

        // THEN
        assertThat(label).isEqualTo("store.example.com")
    }

    @Test
    fun `given logged out, when session label is read, then null is returned`() {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(false)
        given(selectedSite.connectionType).willReturn(null)

        // WHEN
        val label = repository.getCurrentSessionLabel()

        // THEN
        assertThat(label).isNull()
    }

    @Test
    fun `given wp-com session with null email and username, when session label is read, then site fallback is used`() {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.account).willReturn(AccountModel().apply { userId = 1L; email = null; userName = null })
        given(selectedSite.getOrNull()).willReturn(SiteModel().apply { name = "My Store" })

        // WHEN
        val label = repository.getCurrentSessionLabel()

        // THEN
        assertThat(label).isEqualTo("My Store")
    }

    @Test
    fun `when logging out without a session, then stale local PINs are cleared`() = testBlocking {
        // WHEN
        assertThat(repository.logout()).isTrue()

        // THEN
        verify(localPINStore).clearAll(any())
    }

    @Test
    fun `when logging out without a session, then web view data and site cookies are cleared`() = testBlocking {
        // WHEN
        assertThat(repository.logout()).isTrue()

        // THEN
        verify(clearWebViewData).invoke()
        verify(siteCookieJar).clear()
    }

    @Test
    fun `given wp-com session, when logging out, then logout waits for web view data to be cleared`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        val gate = CompletableDeferred<Unit>()
        whenever(clearWebViewData.invoke()).doSuspendableAnswer { gate.await() }

        // WHEN
        val result = async { repository.logout() }
        advanceUntilIdle()

        // THEN
        assertThat(result.isCompleted).isFalse()
        verify(selectedSite, never()).reset()
        gate.complete(Unit)
        assertThat(result.await()).isTrue()
        verify(selectedSite).reset()
    }

    @Test
    fun `given application passwords session, when logging out, then web view data and site cookies are cleared`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)

            // WHEN
            assertThat(repository.logout()).isTrue()

            // THEN
            verify(clearWebViewData).invoke()
            verify(siteCookieJar).clear()
        }

    @Test
    fun `when account is closed, then web view data is cleared`() = testBlocking {
        // GIVEN
        whenever(closeAccountStore.closeAccount()).thenReturn(CloseAccountStore.CloseAccountResult())

        // WHEN
        assertThat(repository.closeAccount()).isEqualTo(AccountRepository.CloseAccountResult.Success)

        // THEN
        verify(clearWebViewData).invoke()
    }

    @Test
    fun `given no session, when caller is cancelled during PIN erasure, then erasure completes`() = testBlocking {
        // GIVEN
        val gate = CompletableDeferred<Unit>()
        var erased = false
        whenever(localPINStore.clearAll(any())).doSuspendableAnswer {
            gate.await()
            erased = true
            Result.success(Unit)
        }

        // WHEN
        val logout = launch { repository.logout() }
        runCurrent()
        logout.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(erased).isTrue()
    }

    @Test
    fun `given no session, when caller is cancelled while web view data is cleared, then clearing completes`() = testBlocking {
        // GIVEN
        val gate = CompletableDeferred<Unit>()
        var cleared = false
        whenever(clearWebViewData.invoke()).doSuspendableAnswer {
            gate.await()
            cleared = true
        }

        // WHEN
        val logout = launch { repository.logout() }
        runCurrent()
        logout.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(cleared).isTrue()
    }

    @Test
    fun `given PIN erasure fails after sign out, when logging out, then containment is preserved`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 1 })
        whenever(localPINStore.clearAll(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))
        val dataStore = PreferenceDataStoreFactory.create(scope = appCoroutineScope) {
            temporaryFolder.newFolder().resolve("pos.preferences_pb")
        }
        val settings = WooPosLockSettings(dataStore, appCoroutineScope)
        settings.setPOSActive(1, true) { true }
        val posPreferences = WooPosPreferencesRepository(selectedSite, dataStore)
        posPreferences.markOnboardingGuideCompleted()

        // WHEN
        assertThat(createRepository(dataStore).logout()).isTrue()
        advanceUntilIdle()

        // THEN
        verify(localPINStore).clearAll(any())
        verify(selectedSite).reset()
        assertThat(settings.shouldReopenPOS(1)).isTrue()
        assertThat(posPreferences.hasCompletedOnboardingGuide()).isFalse()
    }

    @Test
    fun `given sign out fails, when logging out, then local PIN protection is preserved`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        dispatcher.registerActionHandler(AccountAction.SIGN_OUT) {
            appCoroutineScope.launch {
                yield()
                emitChange(AccountStore.OnAccountChanged().apply {
                    error = AccountError(AccountErrorType.GENERIC_ERROR, "Sign out failed")
                    causeOfChange = AccountAction.SIGN_OUT
                })
            }
        }

        // WHEN
        assertThat(repository.logout()).isFalse()

        // THEN
        verify(localPINStore, never()).clearAll(any())
        verify(clearWebViewData, never()).invoke()
        verify(selectedSite, never()).reset()
    }

    @Test
    fun `given account closes but PIN erasure fails, when closing account, then closure remains successful`() = testBlocking {
        // GIVEN
        whenever(closeAccountStore.closeAccount()).thenReturn(CloseAccountStore.CloseAccountResult())
        whenever(localPINStore.clearAll(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))

        // WHEN
        assertThat(repository.closeAccount()).isEqualTo(AccountRepository.CloseAccountResult.Success)

        // THEN
        verify(localPINStore).clearAll(any())
        verify(selectedSite).reset()
    }

    @Test
    fun `given successful sign out, when caller is cancelled during password cleanup, then PINs are still cleared`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        lateinit var logout: Job
        given(siteStore.sitesAccessedViaWPComRest).willAnswer {
            logout.cancel()
            emptyList<SiteModel>()
        }

        // WHEN
        logout = launch(start = CoroutineStart.LAZY) { repository.logout() }
        logout.start()
        advanceUntilIdle()

        // THEN
        assertThat(logout.isCancelled).isTrue()
        verify(localPINStore).clearAll(any())
        verify(selectedSite).reset()
    }

    @Test
    fun `given sign out was dispatched, when caller is cancelled before its result, then PIN cleanup completes`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        val signOutGate = CompletableDeferred<Unit>()
        dispatcher.registerActionHandler(AccountAction.SIGN_OUT) {
            appCoroutineScope.launch {
                signOutGate.await()
                emitChange(AccountStore.OnAccountChanged())
            }
        }

        // WHEN
        val logout = launch { repository.logout() }
        runCurrent()
        logout.cancel()
        signOutGate.complete(Unit)
        advanceUntilIdle()

        // THEN
        verify(localPINStore).clearAll(any())
        verify(selectedSite).reset()
    }

    @Test
    fun `given PIN erasure is suspended, when logging out, then site removal waits for erasure`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        val gate = CompletableDeferred<Unit>()
        whenever(localPINStore.clearAll(any())).doSuspendableAnswer {
            gate.await()
            Result.success(Unit)
        }

        // WHEN
        val result = async { repository.logout() }
        runCurrent()

        // THEN
        assertThat(result.isCompleted).isFalse()
        verify(selectedSite, never()).reset()
        gate.complete(Unit)
        assertThat(result.await()).isTrue()
        inOrder(localPINStore, rateLimiter, selectedSite) {
            verify(localPINStore).clearAll(any())
            verify(rateLimiter).clearAllAttempts(any())
            verify(selectedSite).reset()
        }
    }

    @Test
    fun `given user is logged in, when logged out involuntarily, then track the event with the reason`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(true)

            // WHEN
            repository.logoutInvoluntarily(InvoluntaryLogoutReason.INVALID_TOKEN)

            // THEN
            verify(analyticsTracker).track(
                AnalyticsEvent.ACCOUNT_INVOLUNTARY_LOGOUT,
                mapOf(AnalyticsTracker.KEY_REASON to "invalid_token")
            )
            verify(pushNotificationRepository).unregisterDeviceFromPushNotifications()
        }

    @Test
    fun `given user is not logged in, when logged out involuntarily, then don't track the event`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(null)

            // WHEN
            repository.logoutInvoluntarily(InvoluntaryLogoutReason.INVALID_TOKEN)

            // THEN
            verify(analyticsTracker, never()).track(any(), any<Map<String, *>>())
        }

    @Test
    fun `given signed in using wordpress_com, when logout is called, then cancel in-progress push registration before unregistering the device`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(true)

            // WHEN
            repository.logout()

            // THEN
            inOrder(registerDevice, pushNotificationRepository) {
                verify(registerDevice).cancelInProgressRegistration()
                verify(pushNotificationRepository).unregisterDeviceFromPushNotifications()
            }
        }

    @Test
    fun `given signed in using wordpress_com, when logout is called, then remove app passwords of user sites`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(true)
            val sites = List(3) { SiteModel().apply { siteId = it.toLong() } }
            given(siteStore.sitesAccessedViaWPComRest).willReturn(sites)
            val sitesDeleted = mutableListOf<SiteModel>()
            given(siteStore.deleteApplicationPassword(any())).willAnswer {
                val site = it.getArgument(0) as SiteModel
                sitesDeleted.add(site)
                OnApplicationPasswordDeleted(site)
            }

            // WHEN
            repository.logout()
            advanceUntilIdle()

            // THEN
            assertThat(sitesDeleted).containsExactlyElementsOf(sites)
        }

    @Test
    fun `given signed in using app password, when logout is called, then unregister push notifications and delete selected site password`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            given(siteStore.deleteApplicationPassword(selectedSiteModel))
                .willReturn(OnApplicationPasswordDeleted(selectedSiteModel))

            // WHEN
            repository.logout()

            // THEN
            verify(pushNotificationRepository).unregisterDeviceFromPushNotifications()
            verify(siteStore).deleteApplicationPassword(selectedSiteModel)
        }

    @Test
    fun `given signed in using app password, when push cleanup is suspended, then logout waits for it before succeeding`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            given(siteStore.deleteApplicationPassword(selectedSiteModel))
                .willReturn(OnApplicationPasswordDeleted(selectedSiteModel))
            val cleanupGate = CompletableDeferred<Unit>()
            whenever(pushNotificationRepository.unregisterDeviceFromPushNotifications()).doSuspendableAnswer {
                cleanupGate.await()
            }

            // WHEN
            val result = async { repository.logout() }
            runCurrent()

            // THEN
            assertThat(result.isCompleted).isFalse()

            cleanupGate.complete(Unit)
            result.await()
            advanceUntilIdle()
            assertThat(result.isCompleted).isTrue()
        }

    @Test
    fun `given app password login, when the site is reset during push cleanup, then the captured site password is deleted`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            given(siteStore.deleteApplicationPassword(selectedSiteModel))
                .willReturn(OnApplicationPasswordDeleted(selectedSiteModel))
            val cleanupGate = CompletableDeferred<Unit>()
            whenever(pushNotificationRepository.unregisterDeviceFromPushNotifications()).doSuspendableAnswer {
                cleanupGate.await()
            }

            // WHEN
            val result = async { repository.logout() }
            runCurrent()
            assertThat(result.isCompleted).isFalse()
            // A concurrent flow resets the selected site while the push cleanup is still in flight.
            // Stubbed leniently: the fix must not touch the selected site again after resuming.
            lenient().doReturn(null).whenever(selectedSite).getOrNull()
            lenient().doThrow(SelectedSite.SelectedSiteResetException()).whenever(selectedSite).get()
            cleanupGate.complete(Unit)

            // THEN
            assertThat(result.await()).isTrue()
            advanceUntilIdle()
            verify(siteStore).deleteApplicationPassword(selectedSiteModel)
            verify(selectedSite, never()).get()
            verify(selectedSite).reset()
        }

    @Test
    fun `given app password login, when the password deletion is in flight, then the selected site is reset only after it completes`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            val deletionGate = CompletableDeferred<Unit>()
            whenever(siteStore.deleteApplicationPassword(selectedSiteModel)).doSuspendableAnswer {
                deletionGate.await()
                OnApplicationPasswordDeleted(selectedSiteModel)
            }

            // WHEN
            val result = async { repository.logout() }
            runCurrent()

            // THEN
            assertThat(result.isCompleted).isFalse()
            verify(selectedSite, never()).reset()

            deletionGate.complete(Unit)
            assertThat(result.await()).isTrue()
            verify(selectedSite).reset()
        }

    @Test
    fun `given app password login, when the password deletion hangs, then logout completes after the timeout`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            val deletionGate = CompletableDeferred<Unit>()
            whenever(siteStore.deleteApplicationPassword(selectedSiteModel)).doSuspendableAnswer {
                deletionGate.await()
                OnApplicationPasswordDeleted(selectedSiteModel)
            }

            // WHEN
            val result = async { repository.logout() }
            advanceTimeBy(5_001L)

            // THEN
            assertThat(result.isCompleted).isTrue()
            assertThat(result.await()).isTrue()
            verify(selectedSite).reset()
            deletionGate.complete(Unit)
        }

    @Test
    fun `given app password login, when the password deletion times out, then the local credentials are still deleted`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            val selectedSiteModel = SiteModel()
            given(selectedSite.getOrNull()).willReturn(selectedSiteModel)
            val deletionGate = CompletableDeferred<Unit>()
            whenever(siteStore.deleteApplicationPassword(selectedSiteModel)).doSuspendableAnswer {
                deletionGate.await()
                OnApplicationPasswordDeleted(selectedSiteModel)
            }

            // WHEN
            val result = async { repository.logout() }
            advanceTimeBy(5_001L)
            result.await()

            // THEN
            verify(applicationPasswordsStore).deleteCredentials(selectedSiteModel)
            deletionGate.complete(Unit)
        }

    @Test
    fun `given app password login and no selected site, when logout is called, then no password is deleted`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            given(selectedSite.getOrNull()).willReturn(null)

            // WHEN
            val result = repository.logout()
            advanceUntilIdle()

            // THEN
            assertThat(result).isTrue()
            verify(selectedSite).reset()
            verify(siteStore, never()).deleteApplicationPassword(any())
        }

    @Test
    fun `given POS protection and onboarding were saved, when logging out, then both are cleared`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        given(selectedSite.getOrNull()).willReturn(SiteModel().apply { id = 1 })
        val realPosDataStore = PreferenceDataStoreFactory.create(scope = appCoroutineScope) {
            temporaryFolder.newFolder().resolve("pos.preferences_pb")
        }
        val posPreferences = WooPosPreferencesRepository(selectedSite, realPosDataStore)
        posPreferences.markOnboardingGuideCompleted()
        val settings = WooPosLockSettings(realPosDataStore, appCoroutineScope)
        settings.setPOSActive(1, true) { true }
        settings.update(1) { it.copy(locksInBackground = false, locksAfterSale = true) }

        // WHEN
        assertThat(createRepository(realPosDataStore).logout()).isTrue()
        advanceUntilIdle()

        // THEN
        assertThat(posPreferences.hasCompletedOnboardingGuide()).isFalse()
        assertThat(settings.shouldReopenPOS(1)).isFalse()
        assertThat(settings.preferences(1).first()).isEqualTo(WooPosLockPreferences())
    }

    @Test
    fun `given signed in using wordpress_com, when logout is called, then cached flags are cleared and fetched again after the site reset`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(true)

            // WHEN
            assertThat(repository.logout()).isTrue()
            advanceUntilIdle()

            // THEN
            inOrder(selectedSite, remoteFeatureFlagRepository, loggedOutFeatureFlagsFetcher) {
                verify(selectedSite).reset()
                verify(remoteFeatureFlagRepository).clearCachedFeatureFlags()
                verify(loggedOutFeatureFlagsFetcher).fetchInBackground()
            }
        }

    @Test
    fun `given signed in using app password, when logout is called, then cached flags are cleared and fetched again after the site reset`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(false)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            given(selectedSite.getOrNull()).willReturn(null)

            // WHEN
            assertThat(repository.logout()).isTrue()
            advanceUntilIdle()

            // THEN
            inOrder(selectedSite, remoteFeatureFlagRepository, loggedOutFeatureFlagsFetcher) {
                verify(selectedSite).reset()
                verify(remoteFeatureFlagRepository).clearCachedFeatureFlags()
                verify(loggedOutFeatureFlagsFetcher).fetchInBackground()
            }
        }

    @Test
    fun `given account closes, when closing account, then cached flags are cleared and fetched again after the site reset`() =
        testBlocking {
            // GIVEN
            whenever(closeAccountStore.closeAccount()).thenReturn(CloseAccountStore.CloseAccountResult())

            // WHEN
            assertThat(repository.closeAccount()).isEqualTo(AccountRepository.CloseAccountResult.Success)
            advanceUntilIdle()

            // THEN
            inOrder(selectedSite, remoteFeatureFlagRepository, loggedOutFeatureFlagsFetcher) {
                verify(selectedSite).reset()
                verify(remoteFeatureFlagRepository).clearCachedFeatureFlags()
                verify(loggedOutFeatureFlagsFetcher).fetchInBackground()
            }
        }

    @Test
    fun `given clearing cached flags is suspended, when logout is called, then logout completes and flags are fetched after the clear`() =
        testBlocking {
            // GIVEN
            given(accountStore.hasAccessToken()).willReturn(true)
            var sitesRemoved = false
            dispatcher.registerActionHandler(SiteAction.REMOVE_ALL_SITES) { sitesRemoved = true }
            val clearGate = CompletableDeferred<Unit>()
            whenever(remoteFeatureFlagRepository.clearCachedFeatureFlags()).doSuspendableAnswer {
                clearGate.await()
            }

            // WHEN
            val result = async { repository.logout() }
            runCurrent()

            // THEN
            assertThat(result.isCompleted).isTrue()
            assertThat(result.await()).isTrue()
            assertThat(sitesRemoved).isTrue()
            verify(loggedOutFeatureFlagsFetcher, never()).fetchInBackground()

            clearGate.complete(Unit)
            advanceUntilIdle()
            verify(loggedOutFeatureFlagsFetcher).fetchInBackground()
        }

    @Test
    fun `given sign out fails, when logging out, then cached flags are kept`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)
        dispatcher.registerActionHandler(AccountAction.SIGN_OUT) {
            appCoroutineScope.launch {
                yield()
                emitChange(AccountStore.OnAccountChanged().apply {
                    error = AccountError(AccountErrorType.GENERIC_ERROR, "Sign out failed")
                    causeOfChange = AccountAction.SIGN_OUT
                })
            }
        }

        // WHEN
        assertThat(repository.logout()).isFalse()
        advanceUntilIdle()

        // THEN
        verify(remoteFeatureFlagRepository, never()).clearCachedFeatureFlags()
        verify(loggedOutFeatureFlagsFetcher, never()).fetchInBackground()
    }

    @Test
    fun `given closing the account fails, when closing account, then cached flags are kept`() = testBlocking {
        // GIVEN
        whenever(closeAccountStore.closeAccount()).thenReturn(
            CloseAccountStore.CloseAccountResult(
                CloseAccountStore.CloseAccountError(CloseAccountStore.CloseAccountErrorType.GENERIC_ERROR)
            )
        )

        // WHEN
        assertThat(repository.closeAccount()).isEqualTo(AccountRepository.CloseAccountResult.Error(false))
        advanceUntilIdle()

        // THEN
        verify(remoteFeatureFlagRepository, never()).clearCachedFeatureFlags()
        verify(loggedOutFeatureFlagsFetcher, never()).fetchInBackground()
    }

    @Test
    fun `when logging out, then notifications are removed from the system bar`() = testBlocking {
        // GIVEN
        given(accountStore.hasAccessToken()).willReturn(true)

        // WHEN
        assertThat(repository.logout()).isTrue()

        // THEN
        inOrder(selectedSite, notificationMessageHandler).apply {
            verify(selectedSite).reset()
            verify(notificationMessageHandler).removeAllNotificationsFromSystemsBar()
        }
    }
}
