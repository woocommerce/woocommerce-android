package com.woocommerce.android.ui.woopos.roles.lock

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.security.keystore.KeyInfo
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.e2e.helpers.TestBase
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosEncryptedPINStorage
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINAuthenticator
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningState
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosElapsedTime
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.mobile.FeatureFlagsStore
import java.io.File
import java.security.KeyStore
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class WooPosPINIntegrationTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var siteStore: SiteStore

    @Inject
    lateinit var flags: FeatureFlagRepository

    @Inject
    lateinit var featureFlagsStore: FeatureFlagsStore

    @Inject
    @AppCoroutineScope
    lateinit var appScope: CoroutineScope

    @Inject
    lateinit var analyticsTracker: WooPosAnalyticsTracker

    @Inject
    lateinit var applicationLockSettings: WooPosLockSettings

    private val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(baseContext.noBackupFilesDir, "pin-integration-test")
    private val pinFile = File(directory, "woopos-pins/$SITE_ID.pins")
    private val attemptsDirectory = File(directory, "woopos-pin-attempts")
    private val attemptsFile = File(attemptsDirectory, "$SITE_ID.attempts")
    private val context = object : ContextWrapper(baseContext) {
        override fun getApplicationContext(): Context = this
        override fun getNoBackupFilesDir(): File = directory.apply { mkdirs() }
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            super.getSharedPreferences(PREFERENCES, mode)
    }
    private val dispatchers = CoroutineDispatchers()
    private val containmentStoreJob = SupervisorJob()
    private val lockSettings = WooPosLockSettings(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(containmentStoreJob + Dispatchers.IO)) {
            File(directory, "containment.preferences_pb")
        },
        CoroutineScope(containmentStoreJob + Dispatchers.IO),
    )
    private val encrypted = WooPosEncryptedPINStorage(context, KEY_ALIAS)
    private val attempts = WooPosFilePINAttemptStorage(context)
    private lateinit var selectedSite: SelectedSite
    private lateinit var store: WooPosLocalPINStore

    @Before
    fun setUp(): Unit = runBlocking {
        AppPrefs.init(context)
        hiltRule.inject()
        flags.setFlagOverride(FeatureFlag.WOO_POS_ROLES, true)
        selectedSite = SelectedSite(context, siteStore).apply { set(SiteModel().apply { id = SITE_ID }) }
        encrypted.clearAll()
        attempts.clearAll()
        store = WooPosLocalPINStore(encrypted, dispatchers)
        store.setPIN(SITE_ID, WooPosLocalRole.ADMIN, ADMIN_PIN).getOrThrow()
        store.setPIN(SITE_ID, WooPosLocalRole.CASHIER, CASHIER_PIN).getOrThrow()
        reportKeySecurity()
    }

    @After
    fun tearDown(): Unit = runBlocking {
        containmentStoreJob.cancelAndJoin()
        try {
            encrypted.clearAll()
            attempts.clearAll()
            check(directory.deleteRecursively())
            check(baseContext.deleteSharedPreferences(PREFERENCES))
        } finally {
            if (::appScope.isInitialized) appScope.cancel()
            AppPrefs.init(baseContext)
        }
    }

    @Test
    fun applicationScopeResolvesLockSettingsWithoutAnActivity() {
        assertThat(applicationLockSettings).isNotNull()
    }

    @Test
    fun savedPINsUnlockRecreatedSessionAndOnlyAdminResetsFailures(): Unit = runBlocking(Dispatchers.Main) {
        // GIVEN
        val session = createSession(createLimiter())
        session.initialize()
        assertThat(session.state.value.isLocked).isTrue()

        // WHEN
        session.unlock(WRONG_PIN)
        val previous = attempts.read(SITE_ID)

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Incorrect)
        assertThat(session.state.value.activeRole).isNull()
        assertThat(previous.failures).isEqualTo(1)
        session.unlock(CASHIER_PIN)
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.CASHIER)
        assertThat(attempts.read(SITE_ID)).isEqualTo(previous)
        session.lock()
        assertThat(session.state.value.activeRole).isNull()
        session.unlock(ADMIN_PIN)
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
        assertThat(attempts.read(SITE_ID)).isEqualTo(WooPosPINAttemptState.NO_FAILURES)
    }

    @Test
    fun sharedWaitSurvivesRecreationAndExpiresUsingAndroidClock(): Unit = runBlocking(Dispatchers.Main) {
        // GIVEN
        val limiter = createLimiter()
        val session = createSession(limiter)
        session.initialize()
        session.unlock(CASHIER_PIN)
        repeat(5) {
            assertThat(limiter.authenticate(SITE_ID, CASHIER_PIN, WooPosCapability.ISSUE_REFUNDS))
                .isInstanceOf(WooPosLocalRateLimiterResult.Incorrect::class.java)
        }
        val previous = attempts.read(SITE_ID)
        assertThat(previous.failures).isEqualTo(5)
        assertThat(previous.waitMillis).isEqualTo(30_000)

        // WHEN
        session.lock()

        // THEN
        val initialWait = (session.state.value.status as WooPosPINEntryStatus.Wait).remainingSeconds
        assertThat(initialWait).isBetween(1, 30)
        assertThat(session.state.value.activeRole).isNull()
        session.unlock(ADMIN_PIN)
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(limiter.authenticate(SITE_ID, ADMIN_PIN))
            .isInstanceOf(WooPosLocalRateLimiterResult.Waiting::class.java)
        assertThat(attempts.read(SITE_ID)).isEqualTo(previous)

        val recreatedLimiter = createLimiter()
        val recreated = createSession(recreatedLimiter)
        recreated.initialize()
        val remainingWait = (recreated.state.value.status as WooPosPINEntryStatus.Wait).remainingSeconds
        assertThat(remainingWait).isBetween(1, initialWait)
        assertThat(recreatedLimiter.authenticate(SITE_ID, ADMIN_PIN))
            .isInstanceOf(WooPosLocalRateLimiterResult.Waiting::class.java)
        assertThat(attempts.read(SITE_ID)).isEqualTo(previous)
        withTimeout(35_000) {
            while (recreated.state.value.status is WooPosPINEntryStatus.Wait) {
                delay(1000)
                recreated.refreshWait()
            }
        }
        assertThat(recreated.state.value.status).isEqualTo(WooPosPINEntryStatus.Idle)
        recreated.unlock(CASHIER_PIN)
        assertThat(recreated.state.value.isLocked).isFalse()
        assertThat(attempts.read(SITE_ID)).isEqualTo(previous)
        recreated.lock()
        recreated.unlock(ADMIN_PIN)
        assertThat(recreated.state.value.isLocked).isFalse()
        assertThat(attempts.read(SITE_ID)).isEqualTo(WooPosPINAttemptState.NO_FAILURES)
    }

    @Test
    fun tapToPayKeepsPOSUnlockedUntilItsPaymentOwnerClears(): Unit = runBlocking(Dispatchers.Main) {
        val session = createSession(createLimiter())
        session.initialize()
        session.unlock(ADMIN_PIN)
        val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val lockPreferences = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(directory, "auto-lock.preferences_pb")
        }
        try {
            val autoLock = WooPosAutoLock(
                session,
                WooPosLockSettings(lockPreferences, storeScope),
                selectedSite,
                WooPosElapsedTime(),
            )
            val tapToPayOwner = WooPosAutoLock.PaymentOwner()
            val scanToPayOwner = WooPosAutoLock.PaymentOwner()

            autoLock.onPaymentActivityChanged(tapToPayOwner, WooPosAutoLock.PaymentActivity.TapToPay)
            autoLock.onPaymentActivityChanged(scanToPayOwner, WooPosAutoLock.PaymentActivity.Collecting)
            autoLock.onPaymentActivityChanged(scanToPayOwner, WooPosAutoLock.PaymentActivity.Idle)
            autoLock.lockManually()
            autoLock.onAppBackgrounded()
            assertThat(session.state.value.isLocked).isFalse()

            autoLock.onPaymentActivityChanged(tapToPayOwner, WooPosAutoLock.PaymentActivity.Idle)
            autoLock.onAppBackgrounded()
            assertThat(session.state.value.isLocked).isTrue()
        } finally {
            storeScope.cancel()
        }
    }

    @Test
    fun corruptAttemptsBlockCorrectPINWithoutChangingPINsOrRepairingRecord(): Unit = runBlocking(Dispatchers.Main) {
        // GIVEN
        createLimiter().authenticate(SITE_ID, WRONG_PIN)
        val corrupt = attemptsFile.readBytes().copyOf(1)
        attemptsFile.writeBytes(corrupt)
        val pins = pinFile.readBytes()
        val limiter = createLimiter()
        val session = createSession(limiter)

        // WHEN
        session.initialize()
        session.unlock(ADMIN_PIN)

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        assertThat(session.state.value.activeRole).isNull()
        assertThat(limiter.authenticate(SITE_ID, ADMIN_PIN)).isEqualTo(WooPosLocalRateLimiterResult.Unavailable)
        assertThat(attemptsFile.readBytes()).isEqualTo(corrupt)
        assertThat(pinFile.readBytes()).isEqualTo(pins)
        assertThat(store.getPINs(SITE_ID).getOrThrow()).containsKeys(WooPosLocalRole.ADMIN, WooPosLocalRole.CASHIER)
    }

    @Test
    fun missingKeystoreKeyKeepsProtectionEnabledAndSessionLocked(): Unit = runBlocking(Dispatchers.Main) {
        // GIVEN
        val original = pinFile.readBytes()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        val limiter = createLimiter()
        val session = createSession(limiter)

        // WHEN
        session.initialize()
        session.unlock(ADMIN_PIN)

        // THEN
        assertThat(session.isEnabled).isTrue()
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        assertThat(session.state.value.activeRole).isNull()
        assertThat(limiter.authenticate(SITE_ID, ADMIN_PIN)).isEqualTo(WooPosLocalRateLimiterResult.Unavailable)
        assertThat(pinFile.readBytes()).isEqualTo(original)
    }

    @Test
    fun unwritableAttemptRecordBlocksCorrectPIN(): Unit = runBlocking(Dispatchers.Main) {
        // GIVEN
        val limiter = createLimiter()
        limiter.authenticate(SITE_ID, WRONG_PIN)
        val previous = attempts.read(SITE_ID)
        val session = createSession(limiter)
        session.initialize()
        check(attemptsFile.setWritable(false))
        check(attemptsDirectory.setWritable(false))
        try {
            // WHEN
            session.unlock(ADMIN_PIN)

            // THEN
            assertThat(session.state.value.isLocked).isTrue()
            assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
            assertThat(session.state.value.activeRole).isNull()
            assertThat(attempts.read(SITE_ID)).isEqualTo(previous)
        } finally {
            check(attemptsDirectory.setWritable(true))
            check(attemptsFile.setWritable(true))
        }
        assertThat(store.getPINs(SITE_ID).getOrThrow()).containsKeys(WooPosLocalRole.ADMIN, WooPosLocalRole.CASHIER)
    }

    @Test
    fun mobileFeatureFlagsPreserveConfiguredPINsAndApplyOnNextSession(): Unit = runBlocking {
        val server = TestBase().wireMockRule
        val flag = FeatureFlag.WOO_POS_ROLES
        flags.removeFlagOverride(flag)
        server.start()
        try {
            for (remove in listOf(null, WooPosLocalRole.CASHIER, WooPosLocalRole.ADMIN)) {
                if (remove != null) store.removePIN(SITE_ID, remove) { true }.getOrThrow()
                val hasAdmin = remove != WooPosLocalRole.ADMIN
                val hasCashier = remove == null
                featureFlagsStore.clearFeatureFlags()
                val repository = FeatureFlagRepository(featureFlagsStore, appScope)
                withTimeout(5_000) { repository.awaitRemoteFlagsLoaded() }
                assertThat(repository.getFlagState(flag).remoteValue).isNull()
                assertThat(repository.getFlagState(flag).overrideValue).isNull()

                suspend fun checkResponse(body: String, remote: Boolean?, status: Int = 200): WooPosAccessSession {
                    val url = "/wpcom/v2/mobile/feature-flags/"
                    val path = urlPathEqualTo(url)
                    server.resetAll()
                    server.stubFor(
                        get(path).atPriority(1).willReturn(
                            aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body)
                        )
                    )
                    val result = withTimeout(15_000) {
                        featureFlagsStore.fetchFeatureFlags("", "test", "", "", "android")
                    }
                    server.verify(getRequestedFor(path))
                    val request = server.allServeEvents.first { it.request.url.startsWith(url) }
                    assertThat(request.responseDefinition.status).isEqualTo(status)
                    assertThat(result.isError).isEqualTo(status != 200)
                    withTimeout(5_000) {
                        val cached = featureFlagsStore.observeFeatureFlags().first()
                        assertThat(cached.singleOrNull { it.key == "woo_pos_roles" }?.value).isEqualTo(remote)
                        while (repository.getFlagState(flag).remoteValue != remote) delay(10)
                    }
                    assertThat(repository.getFlagState(flag).remoteValue).isEqualTo(remote)
                    return withContext(Dispatchers.Main) {
                        val limiter = createLimiter()
                        val session = createSession(limiter, repository)
                        session.initialize()
                        assertThat(session.state.value.isLocked).isEqualTo(hasAdmin)
                        assertThat(session.rolesEnabled).isEqualTo(hasAdmin || remote != false)
                        assertThat(WooPosShouldReopenPOS(selectedSite, lockSettings, limiter)()).isEqualTo(hasAdmin)
                        if (hasCashier) {
                            session.unlock(CASHIER_PIN)
                            assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.CASHIER)
                            assertThat(session.canSetUpPINs()).isFalse()
                            session.lock()
                        }
                        if (hasAdmin) {
                            session.unlock(ADMIN_PIN)
                            assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
                        }
                        assertThat(session.allows(WooPosCapability.PROCESS_SALES)).isTrue()
                        assertThat(session.canSetUpPINs()).isEqualTo(hasAdmin || remote != false)
                        session
                    }
                }

                checkResponse("{}", null)
                checkResponse("{}", null, 503)
                val enabled = checkResponse("""{"woo_pos_roles":true}""", true)
                val disabled = checkResponse("""{"woo_pos_roles":false}""", false)
                checkResponse("{}", false, 503)
                if (!hasAdmin) {
                    withContext(Dispatchers.Main) { assertThat(enabled.canSetUpPINs()).isTrue() }
                    checkResponse("""{"woo_pos_roles":true}""", true)
                    withContext(Dispatchers.Main) { assertThat(disabled.canSetUpPINs()).isFalse() }
                }
            }
        } finally {
            server.stop()
            featureFlagsStore.clearFeatureFlags()
        }
    }

    private fun createLimiter(): WooPosLocalRateLimiter {
        val pinStore = WooPosLocalPINStore(WooPosEncryptedPINStorage(context, KEY_ALIAS), dispatchers)
        return WooPosLocalRateLimiter(
            pinStore,
            WooPosPINAuthenticator(dispatchers),
            WooPosFilePINAttemptStorage(context),
            WooPosAndroidPINClock(context),
            dispatchers,
        )
    }

    private fun createSession(
        limiter: WooPosLocalRateLimiter,
        flags: FeatureFlagRepository = this.flags,
    ): WooPosAccessSession {
        lateinit var session: WooPosAccessSession
        val analytics = WooPosRolesAnalyticsTracker(
            analyticsTracker,
            { session },
            store,
            selectedSite,
            WooPosAppPinningState(context),
            limiter,
        )
        session = WooPosAccessSession(flags, selectedSite, limiter, analytics, lockSettings)
        return session
    }

    @Suppress("DEPRECATION")
    private fun reportKeySecurity() {
        val key = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(KEY_ALIAS, null) as SecretKey
        val info = SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore")
            .getKeySpec(key, KeyInfo::class.java) as KeyInfo
        Log.i("WooPosPINIntegration", "Hardware-backed test key: ${info.isInsideSecureHardware}")
    }

    companion object {
        private const val SITE_ID = 1
        private const val ADMIN_PIN = "1234"
        private const val CASHIER_PIN = "5678"
        private const val WRONG_PIN = "0000"
        private const val PREFERENCES = "woopos-pin-integration-test"
        private const val KEY_ALIAS = "woopos.pin-integration-test"
    }
}
