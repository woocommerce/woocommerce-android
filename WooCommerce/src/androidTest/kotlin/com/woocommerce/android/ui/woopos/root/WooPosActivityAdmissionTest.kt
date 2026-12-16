package com.woocommerce.android.ui.woopos.root

import android.app.Application
import android.app.Instrumentation.ActivityMonitor
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.woocommerce.android.AppInitializer
import com.woocommerce.android.R
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.LoginActivity
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminder
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import org.wordpress.android.fluxc.persistence.AccountStorePersistence
import org.wordpress.android.fluxc.persistence.SiteSqlUtils
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.SiteStore
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class WooPosActivityAdmissionTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var flags: FeatureFlagRepository

    @Inject
    lateinit var accessToken: AccessToken

    @Inject
    lateinit var selectedSite: SelectedSite

    @Inject
    lateinit var siteStore: SiteStore

    @Inject
    lateinit var accounts: AccountStorePersistence

    @Inject
    lateinit var siteSqlUtils: SiteSqlUtils

    @Inject
    lateinit var pins: WooPosLocalPINStore

    @Inject
    lateinit var initializer: AppInitializer

    @Inject
    lateinit var settings: WooPosLockSettings

    @Inject
    lateinit var limiter: WooPosLocalRateLimiter

    @Inject
    lateinit var reminder: WooPosPINResetReminder

    @Inject
    lateinit var accountStore: AccountStore

    @Inject
    @AppCoroutineScope
    lateinit var appScope: CoroutineScope

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val mainMonitor = ActivityMonitor(MainActivity::class.java.name, null, true)
    private val stages = CopyOnWriteArrayList<Stage>()
    private val recorder = ActivityLifecycleCallback { activity, stage ->
        if (activity is WooPosActivity) stages += stage
    }

    @Before
    fun setUp() {
        instrumentation.runOnMainSync { hiltRule.inject() }
        accessToken.set(null)
        selectedSite.reset()
        siteSqlUtils.deleteAllSites()
        flags.setFlagOverride(FeatureFlag.WOO_POS_ROLES, true)
        accounts.insertOrUpdateDefaultAccount(AccountModel().apply { userId = 42 })
        accountStore.account.userId = 42
        val site = SiteModel().apply {
            origin = SiteModel.ORIGIN_WPCOM_REST
            siteId = 42
            url = "https://example.invalid"
            setIsJetpackConnected(true)
        }
        check(siteStore.insertOrUpdateSite(site) == 1)
        selectedSite.set(requireNotNull(siteStore.getSiteBySiteId(42)))
        check(selectedSite.get().id > 0)
        instrumentation.addMonitor(mainMonitor)
        ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(recorder)
    }

    @After
    fun tearDown() {
        instrumentation.removeMonitor(mainMonitor)
        ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(recorder)
        accessToken.set(null)
        selectedSite.reset()
        accounts.deleteAccount()
        appScope.cancel()
    }

    @Test
    fun loggedOutPOSRoutesToMainBeforeItStarts() {
        initializeApplication()
        ActivityScenario.launch<WooPosActivity>(intent()).use {
            assertThat(it.state).isEqualTo(Lifecycle.State.DESTROYED)
        }
        assertThat(mainMonitor.hits).isEqualTo(1)
        assertThat(stages).doesNotContain(Stage.STARTED, Stage.RESUMED)
    }

    @Test
    fun restoredPOSAfterLoggedOutCleanupOpensLoginAndRemovesTheStaleSite(): Unit = runBlocking {
        // GIVEN
        val siteId = selectedSite.get().id
        pins.setPIN(siteId, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        limiter.authenticate(siteId, "0000")
        settings.setPOSActive(siteId, true) { true }
        settings.update(siteId) { it.copy(locksAfterSale = true) }
        assertThat(reminder.savePending()).isNotNull()
        initializeApplication()
        withTimeout(10_000) {
            while (settings.shouldReopenPOS(siteId)) delay(20)
        }
        assertThat(pins.getPINs(siteId).getOrThrow()).isEmpty()
        assertThat(limiter.remainingSeconds(siteId).getOrThrow()).isZero()
        assertThat(selectedSite.getOrNull()).isNotNull()
        instrumentation.removeMonitor(mainMonitor)
        val login = instrumentation.addMonitor(LoginActivity::class.java.name, null, false)
        try {
            // WHEN
            ActivityScenario.launch<WooPosActivity>(intent()).use {
                assertThat(it.state).isEqualTo(Lifecycle.State.DESTROYED)
            }

            // THEN
            val loginActivity = instrumentation.waitForMonitorWithTimeout(login, 10_000)
            assertThat(loginActivity).isInstanceOf(LoginActivity::class.java)
            assertThat(selectedSite.getOrNull()).isNull()
            assertThat(stages).doesNotContain(Stage.STARTED, Stage.RESUMED)
            instrumentation.runOnMainSync { loginActivity.finish() }
        } finally {
            instrumentation.removeMonitor(login)
        }
    }

    @Test
    fun authenticatedStartupKeepsPINsUntilForgotPINSignsOutAfterRecreation(): Unit = runBlocking {
        // GIVEN
        accessToken.set("instrumentation-only-token")
        val siteId = selectedSite.get().id
        pins.setPIN(siteId, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        pins.setPIN(siteId, WooPosLocalRole.CASHIER, "5678").getOrThrow()
        initializeApplication()
        val device = UiDevice.getInstance(instrumentation)
        val lock = text(R.string.woopos_lock_enter_pin)

        ActivityScenario.launch<WooPosActivity>(intent()).use { scenario ->
            // WHEN
            assertThat(device.wait(Until.hasObject(lock), 10_000)).isTrue()
            enterPIN(device, "0000")
            assertThat(device.wait(Until.hasObject(text(R.string.woopos_lock_incorrect)), 5_000)).isTrue()
            enterPIN(device, "1234")

            // THEN
            assertThat(device.wait(Until.gone(lock), 5_000)).isTrue()
            scenario.onActivity {
                assertThat(it.accessSessionProvider.get().state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
            }
            scenario.recreate()
            assertThat(scenario.state).isEqualTo(Lifecycle.State.RESUMED)
            assertThat(pins.getPINs(siteId).getOrThrow()).hasSize(2)
            lateinit var session: WooPosAccessSession
            scenario.onActivity { session = it.accessSessionProvider.get() }
            withContext(Dispatchers.Main) { session.lock() }
            assertThat(device.wait(Until.hasObject(lock), 5_000)).isTrue()
            enterPIN(device, "5678")
            assertThat(device.wait(Until.gone(lock), 5_000)).isTrue()
            scenario.onActivity {
                assertThat(it.accessSessionProvider.get().state.value.activeRole).isEqualTo(WooPosLocalRole.CASHIER)
            }
            withContext(Dispatchers.Main) { session.lock() }
            assertThat(device.wait(Until.hasObject(text(R.string.woopos_lock_forgot_pin)), 5_000)).isTrue()
            device.findObject(text(R.string.woopos_lock_forgot_pin)).click()
            val signOut = text(R.string.woopos_forgot_pin_reset_pins_action)
            assertThat(device.wait(Until.hasObject(signOut), 5_000)).isTrue()
            val login = instrumentation.addMonitor(LoginActivity::class.java.name, null, false)
            try {
                device.findObject(signOut).click()
                val loginActivity = instrumentation.waitForMonitorWithTimeout(login, 15_000)
                assertThat(loginActivity).isInstanceOf(LoginActivity::class.java)
                assertThat(accessToken.exists()).isFalse()
                assertThat(selectedSite.getOrNull()).isNull()
                assertThat(pins.getPINs(siteId).getOrThrow()).isEmpty()
                instrumentation.runOnMainSync { loginActivity.finish() }
            } finally {
                instrumentation.removeMonitor(login)
            }
        }
        assertThat(mainMonitor.hits).isZero()
    }

    private fun initializeApplication() {
        instrumentation.runOnMainSync {
            initializer.init(instrumentation.targetContext.applicationContext as Application)
        }
    }

    private fun enterPIN(device: UiDevice, pin: String) {
        pin.forEach { digit ->
            requireNotNull(device.wait(Until.findObject(By.text(digit.toString()).enabled(true)), 5_000)).click()
        }
    }

    private fun text(resource: Int) = By.text(instrumentation.targetContext.getString(resource))

    private fun intent() = Intent(instrumentation.targetContext, WooPosActivity::class.java)
}
