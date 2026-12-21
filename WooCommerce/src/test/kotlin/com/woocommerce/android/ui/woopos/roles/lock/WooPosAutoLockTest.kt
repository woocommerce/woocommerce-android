package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock.PaymentActivity
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock.PaymentOwner
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.LockReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosElapsedTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosAutoLockTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule(StandardTestDispatcher())

    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(
        WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
    )
    private val accessSession: WooPosAccessSession = mock { on { state }.thenReturn(sessionState) }
    private val preferences = MutableStateFlow(
        WooPosLockPreferences(inactivityTimeout = WooPosInactivityLockTimeout.ONE_MINUTE)
    )
    private val lockSettings: WooPosLockSettings = mock { on { preferences(SITE_ID) }.thenReturn(preferences) }
    private val site = SiteModel().apply { id = SITE_ID }
    private val selectedSite: SelectedSite = mock {
        on { observe() }.thenReturn(flowOf(site))
        on { getOrNull() }.thenReturn(site)
    }
    private val clock: WooPosElapsedTime = mock { on { milliseconds() }.thenReturn(0) }
    private val paymentOwner = PaymentOwner()
    private val autoLock = WooPosAutoLock(accessSession, lockSettings, selectedSite, clock)

    @Test
    fun `given capture is unconfirmed, when collection stops, then exit stays blocked but locking is allowed`() {
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Collecting)
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Unconfirmed)

        assertThat(autoLock.blocksExit.value).isTrue()
        assertThat(autoLock.isPaymentInProgress.value).isFalse()

        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Idle)
        assertThat(autoLock.blocksExit.value).isFalse()
    }

    @Test
    fun `given two payment screens, when the old screen clears, then the active capture is still reported`() {
        val oldScreen = PaymentOwner()
        val currentScreen = PaymentOwner()
        autoLock.onPaymentCapturingChanged(oldScreen, isCapturing = true)
        autoLock.onPaymentCapturingChanged(currentScreen, isCapturing = true)

        autoLock.onPaymentCapturingChanged(oldScreen, isCapturing = false)
        assertThat(autoLock.isCapturingPayment.value).isTrue()

        autoLock.onPaymentCapturingChanged(currentScreen, isCapturing = false)
        assertThat(autoLock.isCapturingPayment.value).isFalse()
    }

    @Test
    fun `given two payment screens, when the old screen clears, then the active payment still pauses inactivity`() = runTest {
        val oldScreen = PaymentOwner()
        val currentScreen = PaymentOwner()
        startInactivityTimer()
        autoLock.onPaymentActivityChanged(oldScreen, PaymentActivity.Collecting)
        autoLock.onPaymentActivityChanged(currentScreen, PaymentActivity.Collecting)

        autoLock.onPaymentActivityChanged(oldScreen, PaymentActivity.Idle)
        advanceTimeBy(ONE_MINUTE + 1)

        assertThat(autoLock.isPaymentInProgress.value).isTrue()
        verify(accessSession, never()).lock(any())
        autoLock.onPaymentActivityChanged(currentScreen, PaymentActivity.Idle)
        runCurrent()
        advanceTimeBy(ONE_MINUTE + 1)
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given unlocked staff, when the timeout passes without activity, then POS locks`() = runTest {
        // GIVEN
        startInactivityTimer()

        // WHEN
        advanceTimeBy(ONE_MINUTE + 1)

        // THEN
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given POS is unprotected, when observing inactivity, then settings are not read until unlock`() = runTest {
        // GIVEN
        sessionState.value = WooPosAccessSessionState.Unprotected
        startInactivityTimer()

        // WHEN
        advanceTimeBy(ONE_MINUTE + 1)

        // THEN
        verify(lockSettings, never()).preferences(SITE_ID)
        verify(accessSession, never()).lock(any())

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER)
        advanceTimeBy(ONE_MINUTE + 1)

        // THEN
        verify(lockSettings).preferences(SITE_ID)
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given unlocked staff, when they interact before the timeout, then the full timeout restarts`() = runTest {
        // GIVEN
        startInactivityTimer()
        advanceTimeBy(ONE_MINUTE - 1_000)

        // WHEN
        autoLock.onUserActivity()
        advanceTimeBy(ONE_MINUTE - 1_000)

        // THEN
        verify(accessSession, never()).lock(any())
        advanceTimeBy(1_001)
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given a new timeout is chosen, when the old timeout passes, then the new timeout counts from the change`() =
        runTest {
            // GIVEN
            startInactivityTimer()
            advanceTimeBy(ONE_MINUTE - 1_000)

            // WHEN
            preferences.value = preferences.value.copy(inactivityTimeout = WooPosInactivityLockTimeout.TWO_MINUTES)
            advanceTimeBy(ONE_MINUTE)

            // THEN
            verify(accessSession, never()).lock(any())
            advanceTimeBy(ONE_MINUTE + 1)
            verify(accessSession).lock(LockReason.INACTIVITY)
        }

    @Test
    fun `given the device slept past the timeout, when the app returns, then POS locks`() = runTest {
        // GIVEN
        startInactivityTimer()
        whenever(clock.milliseconds()).thenReturn(ONE_MINUTE)

        // WHEN
        autoLock.onAppForegrounded()

        // THEN
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given the timeout has not passed, when the app returns, then POS stays unlocked`() = runTest {
        // GIVEN
        startInactivityTimer()
        whenever(clock.milliseconds()).thenReturn(ONE_MINUTE - 1)

        // WHEN
        autoLock.onAppForegrounded()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given the device slept before the deadline, when it returns, then only the remaining interval is used`() =
        runTest {
            // GIVEN
            startInactivityTimer()
            advanceTimeBy(10_000)
            whenever(clock.milliseconds()).thenReturn(50_000)

            // WHEN
            autoLock.onAppForegrounded()
            runCurrent()
            advanceTimeBy(9_999)
            runCurrent()

            // THEN
            verify(accessSession, never()).lock(any())
            advanceTimeBy(1)
            runCurrent()
            verify(accessSession).lock(LockReason.INACTIVITY)
        }

    @Test
    fun `given a payment in progress, when the timeout passes, then POS stays unlocked`() = runTest {
        // GIVEN
        startInactivityTimer()
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Collecting)

        // WHEN
        advanceTimeBy(ONE_MINUTE * 2)

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given an almost expired timeout, when Tap to Pay ends, then a full interval starts`() = runTest {
        // GIVEN
        startInactivityTimer()
        advanceTimeBy(ONE_MINUTE - 1_000)
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.TapToPay)
        runCurrent()
        advanceTimeBy(ONE_MINUTE * 2)
        whenever(clock.milliseconds()).thenReturn(ONE_MINUTE * 3)
        autoLock.onAppForegrounded()
        verify(accessSession, never()).lock(any())

        // WHEN
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Idle)
        runCurrent()
        advanceTimeBy(ONE_MINUTE - 1)
        runCurrent()

        // THEN
        verify(accessSession, never()).lock(any())
        advanceTimeBy(1)
        runCurrent()
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given a running timeout, when Never is selected, then its deadline no longer locks POS`() = runTest {
        // GIVEN
        startInactivityTimer()
        advanceTimeBy(ONE_MINUTE - 1_000)

        // WHEN
        preferences.value = preferences.value.copy(inactivityTimeout = WooPosInactivityLockTimeout.NEVER)
        runCurrent()
        advanceTimeBy(ONE_MINUTE * 20)
        whenever(clock.milliseconds()).thenReturn(ONE_MINUTE * 20)
        autoLock.onAppForegrounded()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given the timeout is Never, when time passes, then POS stays unlocked`() = runTest {
        // GIVEN
        preferences.value = preferences.value.copy(inactivityTimeout = WooPosInactivityLockTimeout.NEVER)
        startInactivityTimer()

        // WHEN
        advanceTimeBy(ONE_MINUTE * 20)

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given the timeout fires, when locking changes the session, then the lock still finishes`() = runTest {
        // GIVEN
        whenever { accessSession.lock(LockReason.INACTIVITY) }.doSuspendableAnswer {
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
            delay(1)
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        }
        startInactivityTimer()

        // WHEN
        advanceTimeBy(ONE_MINUTE + 10)

        // THEN
        assertThat(sessionState.value).isEqualTo(WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle))
    }

    @Test
    fun `given a card refund, when it ends after inactivity, then lock starts a fresh interval`() = runTest {
        val refundOwner = PaymentOwner()
        startInactivityTimer()
        autoLock.onPaymentActivityChanged(refundOwner, PaymentActivity.Refund)
        runCurrent()

        advanceTimeBy(ONE_MINUTE + 1)
        whenever(clock.milliseconds()).thenReturn(ONE_MINUTE + 1)
        autoLock.lockManually()
        verify(accessSession, never()).lock(any())

        autoLock.onPaymentActivityChanged(refundOwner, PaymentActivity.Idle)
        autoLock.onAppForegrounded()
        runCurrent()
        advanceTimeBy(ONE_MINUTE)
        verify(accessSession, never()).lock(any())
        advanceTimeBy(1)
        verify(accessSession).lock(LockReason.INACTIVITY)
    }

    @Test
    fun `given a card refund, when POS goes to background, then POS locks and the refund stays active`() = runTest {
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Refund)

        autoLock.onAppBackgrounded()

        verify(accessSession).lock(LockReason.BACKGROUND)
        assertThat(autoLock.isPaymentInProgress.value).isTrue()
    }

    @Test
    fun `given background locking is on, when the app goes to background, then POS locks`() = runTest {
        // WHEN
        autoLock.onAppBackgrounded()

        // THEN
        verify(accessSession).lock(LockReason.BACKGROUND)
    }

    @Test
    fun `given background locking is off, when the app goes to background, then POS stays unlocked`() = runTest {
        // GIVEN
        preferences.value = preferences.value.copy(locksInBackground = false)

        // WHEN
        autoLock.onAppBackgrounded()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given Tap to Pay is active, when the app goes to background, then POS stays unlocked`() = runTest {
        // GIVEN
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.TapToPay)

        // WHEN
        autoLock.onAppBackgrounded()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given Tap to Pay is active, when another owner clears, then Tap to Pay keeps both lock guards`() = runTest {
        // GIVEN
        val otherOwner = PaymentOwner()
        startInactivityTimer()
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.TapToPay)
        autoLock.onPaymentActivityChanged(otherOwner, PaymentActivity.Collecting)

        // WHEN
        autoLock.onPaymentActivityChanged(otherOwner, PaymentActivity.Idle)
        advanceTimeBy(ONE_MINUTE * 2)
        autoLock.onAppBackgrounded()
        autoLock.lockManually()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given Tap to Pay ended, when the app goes to background, then POS locks`() = runTest {
        // GIVEN
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.TapToPay)
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Idle)

        // WHEN
        autoLock.onAppBackgrounded()

        // THEN
        verify(accessSession).lock(LockReason.BACKGROUND)
    }

    @Test
    fun `given POS is already locked, when the app goes to background, then the lock is not restarted`() = runTest {
        // GIVEN
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Wait(30))

        // WHEN
        autoLock.onAppBackgrounded()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given POS is already locked and settings never load, when the app goes to background, then it does not wait`() =
        runTest {
            // GIVEN
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Wait(30))
            whenever(lockSettings.preferences(SITE_ID)).thenReturn(flow { awaitCancellation() })

            // WHEN
            val backgrounding = backgroundScope.launch { autoLock.onAppBackgrounded() }
            runCurrent()

            // THEN
            assertThat(backgrounding.isCompleted).isTrue()
            verify(accessSession, never()).lock(any())
        }

    @Test
    fun `given POS locks while settings load, when the app goes to background, then the lock is not restarted`() =
        runTest {
            // GIVEN
            val saved = CompletableDeferred<WooPosLockPreferences>()
            whenever(lockSettings.preferences(SITE_ID)).thenReturn(flow { emit(saved.await()) })
            backgroundScope.launch { autoLock.onAppBackgrounded() }
            runCurrent()

            // WHEN
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
            saved.complete(WooPosLockPreferences(locksInBackground = true))
            runCurrent()

            // THEN
            verify(accessSession, never()).lock(any())
        }

    @Test
    fun `given PIN protection is off and settings never load, when a new order starts, then it does not wait`() =
        runTest {
            // GIVEN
            sessionState.value = WooPosAccessSessionState.Unprotected
            whenever(lockSettings.preferences(SITE_ID)).thenReturn(flow { awaitCancellation() })

            // WHEN
            val newOrder = backgroundScope.launch { autoLock.onNewOrderStarted() }
            runCurrent()

            // THEN
            assertThat(newOrder.isCompleted).isTrue()
            verify(accessSession, never()).lock(any())
        }

    @Test
    fun `given after-sale locking is on, when a new order starts, then POS locks`() = runTest {
        // GIVEN
        preferences.value = preferences.value.copy(locksAfterSale = true)

        // WHEN
        autoLock.onNewOrderStarted()

        // THEN
        verify(accessSession).lock(LockReason.AFTER_SALE)
    }

    @Test
    fun `given after-sale locking is off, when a new order starts, then POS stays unlocked`() = runTest {
        // WHEN
        autoLock.onNewOrderStarted()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    @Test
    fun `given a payment in progress, when locking manually, then POS stays unlocked`() = runTest {
        // GIVEN
        autoLock.onPaymentActivityChanged(paymentOwner, PaymentActivity.Collecting)

        // WHEN
        autoLock.lockManually()

        // THEN
        verify(accessSession, never()).lock(any())
    }

    private fun TestScope.startInactivityTimer() {
        backgroundScope.launch { autoLock.lockAfterInactivity() }
        runCurrent()
    }

    private companion object {
        const val SITE_ID = 1
        const val ONE_MINUTE = 60_000L
    }
}
