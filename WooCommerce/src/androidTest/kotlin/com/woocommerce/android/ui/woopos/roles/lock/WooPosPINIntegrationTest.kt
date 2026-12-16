package com.woocommerce.android.ui.woopos.roles.lock

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.security.keystore.KeyInfo
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.common.UserEligibilityFetcher
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminder
import com.woocommerce.android.ui.woopos.roles.pin.WooPosClearLocalPINData
import com.woocommerce.android.ui.woopos.roles.pin.WooPosClearLocalPINDataOnStartup
import com.woocommerce.android.ui.woopos.roles.pin.WooPosEncryptedPINStorage
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINAuthenticator
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINStorage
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
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.SiteStore
import java.io.File
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
    @AppCoroutineScope
    lateinit var appScope: CoroutineScope

    @Inject
    lateinit var analyticsTracker: WooPosAnalyticsTracker

    @Inject
    lateinit var applicationLockSettings: WooPosLockSettings

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accessToken: AccessToken

    @Inject
    lateinit var accountStore: AccountStore

    @Inject
    lateinit var applicationSelectedSite: SelectedSite

    @Inject
    lateinit var userEligibilityFetcher: UserEligibilityFetcher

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
    private val preferences = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(containmentStoreJob + Dispatchers.IO),
    ) { File(directory, "containment.preferences_pb") }
    private val lockSettings = WooPosLockSettings(
        preferences,
        CoroutineScope(containmentStoreJob + Dispatchers.IO),
    )
    private val encrypted = WooPosEncryptedPINStorage(context, KEY_ALIAS)
    private val attempts = WooPosFilePINAttemptStorage(context)
    private lateinit var selectedSite: SelectedSite
    private lateinit var store: WooPosLocalPINStore

    @Before
    fun setUp(): Unit = runBlocking {
        AppPrefs.init(context)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { hiltRule.inject() }
        accessToken.set(null)
        applicationSelectedSite.reset()
        flags.setFlagOverride(FeatureFlag.WOO_POS_ROLES, true)
        selectedSite = SelectedSite(context, siteStore).apply {
            set(
                SiteModel().apply {
                    id = SITE_ID
                    siteId = 42
                }
            )
        }
        encrypted.clearAll()
        attempts.clearAll()
        store = WooPosLocalPINStore(encrypted, dispatchers)
        store.setPIN(SITE_ID, WooPosLocalRole.ADMIN, ADMIN_PIN).getOrThrow()
        store.setPIN(SITE_ID, WooPosLocalRole.CASHIER, CASHIER_PIN).getOrThrow()
        reportKeySecurity()
    }

    @After
    fun tearDown(): Unit = runBlocking {
        accessToken.set(null)
        accountStore.account.userId = 0
        applicationSelectedSite.reset()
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
    fun startupCleanupErasesOnlyLoggedOutProtectionAndKeepsTheRecoveryReminder(): Unit = runBlocking {
        val limiter = createLimiter()
        limiter.authenticate(SITE_ID, WRONG_PIN)
        store.setPIN(2, WooPosLocalRole.ADMIN, ADMIN_PIN).getOrThrow()
        lockSettings.setPOSActive(SITE_ID, true) { true }
        lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }
        val unrelated = booleanPreferencesKey("cleanup-unrelated")
        preferences.edit { it[unrelated] = true }
        accountStore.account.userId = 42
        val reminder = WooPosPINResetReminder(
            context,
            selectedSite,
            accountRepository,
            store,
            dispatchers,
            userEligibilityFetcher,
        )
        assertThat(reminder.savePending()).isNotNull()
        val reminderFile = File(context.noBackupFilesDir, "woopos-pin-reset-reminder")
        val reminderBytes = reminderFile.readBytes()
        val pins = pinFile.readBytes()
        val failures = attemptsFile.readBytes()

        accessToken.set("instrumentation-only-token")
        assertThat(accountRepository.isUserLoggedIn()).isTrue()
        runStartupCleanup(WooPosClearLocalPINData(store, limiter, lockSettings))
        assertThat(pinFile.readBytes()).isEqualTo(pins)
        assertThat(attemptsFile.readBytes()).isEqualTo(failures)
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isTrue()
        assertThat(limiter.authenticate(SITE_ID, ADMIN_PIN))
            .isEqualTo(WooPosLocalRateLimiterResult.Authenticated(WooPosLocalRole.ADMIN))

        accessToken.set(null)
        val directSite = SiteModel().apply {
            origin = SiteModel.ORIGIN_WPAPI
            url = "https://example.invalid"
        }
        check(siteStore.insertOrUpdateSite(directSite) == 1)
        applicationSelectedSite.set(siteStore.sites.first { it.origin == SiteModel.ORIGIN_WPAPI })
        assertThat(accountRepository.isUserLoggedIn()).isTrue()
        runStartupCleanup(WooPosClearLocalPINData(store, limiter, lockSettings))
        assertThat(pinFile.readBytes()).isEqualTo(pins)
        applicationSelectedSite.reset()
        accountStore.account.userId = 0
        assertThat(accountRepository.isUserLoggedIn()).isFalse()
        runStartupCleanup(WooPosClearLocalPINData(store, limiter, lockSettings))
        val recreated = WooPosLocalPINStore(WooPosEncryptedPINStorage(context, KEY_ALIAS), dispatchers)
        assertThat(recreated.getPINs(SITE_ID).getOrThrow()).isEmpty()
        assertThat(recreated.getPINs(2).getOrThrow()).isEmpty()
        assertThat(attemptsFile.exists()).isFalse()
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isFalse()
        assertThat(lockSettings.preferences(SITE_ID).first()).isEqualTo(WooPosLockPreferences())
        assertThat(preferences.data.first()[unrelated]).isTrue()
        assertThat(reminderFile.readBytes()).isEqualTo(reminderBytes)
        assertThat(limiter.logoutVersion.value).isZero()
        accountStore.account.userId = 42
        accessToken.set("instrumentation-only-token")
        val pending = requireNotNull(reminder.findPending())
        assertThat(reminder.consume(pending)).isTrue()
        assertThat(reminder.findPending()).isNull()
    }

    @Test
    fun loginAfterPINDeletionPreservesAttemptsAndNewLockSettings(): Unit = runBlocking {
        val limiter = createLimiter()
        limiter.authenticate(SITE_ID, WRONG_PIN)
        val failures = attemptsFile.readBytes()
        lockSettings.setPOSActive(SITE_ID, true) { true }
        lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }
        val storage = object : WooPosPINStorage by encrypted {
            override fun clearAll() {
                encrypted.clearAll()
                accessToken.set("instrumentation-only-token")
            }
        }
        val clear = WooPosClearLocalPINData(WooPosLocalPINStore(storage, dispatchers), limiter, lockSettings)

        runStartupCleanup(clear)

        assertThat(store.getPINs(SITE_ID).getOrThrow()).isEmpty()
        assertThat(attemptsFile.readBytes()).isEqualTo(failures)
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isTrue()
        assertThat(lockSettings.preferences(SITE_ID).first().locksAfterSale).isTrue()
        store.setPIN(SITE_ID, WooPosLocalRole.ADMIN, "4321").getOrThrow()
        assertThat(limiter.authenticate(SITE_ID, "4321"))
            .isEqualTo(WooPosLocalRateLimiterResult.Authenticated(WooPosLocalRole.ADMIN))
    }

    @Test
    fun failedStartupDeletionKeepsProtectionAndTheNextStartupRetries(): Unit = runBlocking {
        val limiter = createLimiter()
        limiter.authenticate(SITE_ID, WRONG_PIN)
        val pins = pinFile.readBytes()
        val failures = attemptsFile.readBytes()
        lockSettings.setPOSActive(SITE_ID, true) { true }
        lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }
        val failingStorage = WooPosEncryptedPINStorage(context, KEY_ALIAS) { error("Keystore unavailable") }
        val pinDirectory = requireNotNull(pinFile.parentFile)
        check(pinDirectory.setWritable(false))
        try {
            runStartupCleanup(
                WooPosClearLocalPINData(WooPosLocalPINStore(failingStorage, dispatchers), limiter, lockSettings)
            )
            assertThat(pinFile.readBytes()).isEqualTo(pins)
            assertThat(attemptsFile.readBytes()).isEqualTo(failures)
            assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isTrue()
            assertThat(lockSettings.preferences(SITE_ID).first().locksAfterSale).isTrue()
            assertThat(store.getPINs(SITE_ID).getOrThrow()).hasSize(2)
        } finally {
            check(pinDirectory.setWritable(true))
        }
        runStartupCleanup(WooPosClearLocalPINData(store, limiter, lockSettings))
        assertThat(store.getPINs(SITE_ID).getOrThrow()).isEmpty()
        assertThat(attemptsFile.exists()).isFalse()
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isFalse()
    }

    @Test
    fun slowStartupDeletionDoesNotBlockMainAndCannotErasePINsCreatedAfterLogin(): Unit = runBlocking {
        // GIVEN
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val storage = object : WooPosPINStorage by encrypted {
            override fun clearAll() {
                entered.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                encrypted.clearAll()
            }
        }
        val pinStore = WooPosLocalPINStore(storage, dispatchers)
        val limiter = createLimiter()
        limiter.authenticate(SITE_ID, WRONG_PIN)
        val failures = attemptsFile.readBytes()
        val job = SupervisorJob()
        val startup = WooPosClearLocalPINDataOnStartup(
            { accountRepository },
            WooPosClearLocalPINData(pinStore, limiter, lockSettings),
            CoroutineScope(job + Dispatchers.Default),
        )
        try {
            // WHEN
            InstrumentationRegistry.getInstrumentation().runOnMainSync { startup() }
            check(entered.await(5, TimeUnit.SECONDS))
            var mainIsResponsive = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync { mainIsResponsive = true }
            assertThat(mainIsResponsive).isTrue()
            accessToken.set("instrumentation-only-token")
            lockSettings.setPOSActive(SITE_ID, true) { true }
            lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }
            val freshPIN = async(Dispatchers.IO) { pinStore.setPIN(SITE_ID, WooPosLocalRole.ADMIN, "4321") }
            release.countDown()
            withTimeout(10_000) { job.children.toList().joinAll() }
            freshPIN.await().getOrThrow()

            // THEN
            assertThat(attemptsFile.readBytes()).isEqualTo(failures)
            assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isTrue()
            assertThat(lockSettings.preferences(SITE_ID).first().locksAfterSale).isTrue()
            assertThat(limiter.authenticate(SITE_ID, "4321"))
                .isEqualTo(WooPosLocalRateLimiterResult.Authenticated(WooPosLocalRole.ADMIN))
        } finally {
            release.countDown()
            job.cancelAndJoin()
        }
    }

    private suspend fun runStartupCleanup(clear: WooPosClearLocalPINData) {
        val job = SupervisorJob()
        try {
            WooPosClearLocalPINDataOnStartup({ accountRepository }, clear, CoroutineScope(job + Dispatchers.Default))()
            withTimeout(10_000) { job.children.toList().joinAll() }
        } finally {
            job.cancelAndJoin()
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

    private fun createSession(limiter: WooPosLocalRateLimiter): WooPosAccessSession {
        val analytics = WooPosRolesAnalyticsTracker(
            analyticsTracker,
            flags,
            store,
            selectedSite,
            WooPosAppPinningState(context),
            limiter,
        )
        return WooPosAccessSession(flags, selectedSite, limiter, analytics, lockSettings)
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
