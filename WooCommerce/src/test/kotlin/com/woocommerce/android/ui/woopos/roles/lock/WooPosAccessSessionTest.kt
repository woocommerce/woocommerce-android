package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.LockReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.PINFailureReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosAccessSessionTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val analytics: WooPosRolesAnalyticsTracker = mock()
    private val flags: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true)
    }
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 })
    }

    @Test
    fun `given flag off, when initialized and locked, then POS remains unprotected`() = runTest {
        // GIVEN
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture().apply { pins = Result.success(emptyMap()) })

        // WHEN
        session.initialize()
        session.lock()

        // THEN
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.isEnabled).isFalse()
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given protection on without an operator, when initializing, then full lock is immediate`() = runTest {
        // GIVEN
        val session = session(fixture())
        assertThat(session.state.value.isLocked).isTrue()

        // WHEN
        session.initialize()

        // THEN
        assertThat((session.state.value.status == WooPosPINEntryStatus.Idle)).isTrue()
        assertThat(session.state.value.activeRole).isNull()
        assertThat(session.isEnabled).isTrue()
    }

    @Test
    fun `given a previous unlocked POS visit, when a new session starts, then a PIN is required again`() = runTest {
        // GIVEN
        val fixture = fixture()
        val limiter = fixture.rateLimiter()
        val previous = session(fixture, limiter)
        previous.initialize()
        previous.unlock("5678")
        assertThat(previous.state.value.activeRole).isEqualTo(WooPosLocalRole.CASHIER)

        // WHEN
        val reopened = session(fixture, limiter)
        reopened.initialize()

        // THEN
        assertThat(reopened.state.value.isLocked).isTrue()
        assertThat(reopened.state.value.activeRole).isNull()
    }

    @Test
    fun `given no credentials, when initializing, then protection and manual lock are off`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        val session = session(fixture)

        // WHEN
        session.initialize()
        session.lock()

        // THEN
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.isEnabled).isFalse()
    }

    @Test
    fun `given source read failure, when initializing or entering PIN, then POS stays locked without charging`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.failure(IllegalStateException()) }
        val session = session(fixture)

        // WHEN
        session.initialize()
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        assertThat(fixture.records).isEmpty()
        verify(analytics, never()).track(argThat { this is Event.UnlockFailed })
    }

    @Test
    fun `when wrong then correct Cashier PINs are entered, then only correct configured PIN activates its permissions`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()

        // WHEN
        session.unlock("0000")

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Incorrect)

        // WHEN
        session.unlock("5678")

        // THEN
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.state.value.activeRole).isEqualTo(fixture.cashier)
        assertThat(fixture.records.getValue(1).failures).isEqualTo(1)
        verify(analytics).track(Event.UnlockFailed(PINFailureReason.INCORRECT_PIN))
        verify(analytics).track(Event.UnlockSuccess(fixture.cashier, WooPosLockPreferences()))
    }

    @Test
    fun `given an active Admin, when manual lock or process restart occurs, then authority is removed`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        session.unlock("1234")
        assertThat(session.state.value.activeRole).isEqualTo(fixture.admin)

        // WHEN
        session.lock()

        // THEN
        assertThat(session.state.value.activeRole).isNull()
        assertThat(session.state.value.isLocked).isTrue()
        val restarted = session(fixture)
        restarted.initialize()
        assertThat(restarted.state.value.isLocked).isTrue()
        assertThat(restarted.state.value.activeRole).isNull()
    }

    @Test
    fun `given wait, when PIN input is requested, then PIN is blocked and wait continues`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        repeat(5) { session.unlock("0000") }

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.isLocked).isTrue()

        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Wait(30))
        assertThat(session.state.value.status).isNotEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        fixture.elapsed += 1001
        session.refreshWait()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Wait(29))
    }

    @Test
    fun `given wait, when marker storage fails, then retry stays offered after the wait ends`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        repeat(5) { session.unlock("0000") }
        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(true), any())).thenReturn(false)

        // WHEN
        session.initialize()
        fixture.elapsed += 31_000
        session.refreshWait()

        // THEN
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
    }

    @Test
    fun `given active operator, when store changes or logs out, then authority cannot cross stores`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        session.unlock("1234")

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        session.initialize()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.activeRole).isNull()
        verify(fixture.lockSettings, never()).setPOSActive(eq(2), any(), any())

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        session.initialize()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.activeRole).isNull()
    }

    @Test
    fun `given protection was off, when Admin PIN is configured, then no operator means full lock`() = runTest {
        // GIVEN
        val fixture = fixture()
        val configured = fixture.pins
        fixture.pins = Result.success(emptyMap())
        val session = session(fixture)
        session.initialize()
        assertThat(session.state.value.isLocked).isFalse()

        // WHEN
        fixture.pins = configured
        session.initialize()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.activeRole).isNull()
    }

    @Test
    fun `given suspended unlock, when manual lock wins, then late success cannot reactivate the operator`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        val gate = CompletableDeferred<Unit>()
        fixture.pinReadGate = gate
        val unlock = async { session.unlock("1234") }
        runCurrent()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Checking)

        // WHEN
        val lock = async { session.lock() }
        runCurrent()
        assertThat(session.state.value.activeRole).isNull()
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Checking)
        assertThat((session.state.value.status == WooPosPINEntryStatus.Idle)).isFalse()
        gate.complete(Unit)
        unlock.await()
        lock.await()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.activeRole).isNull()
    }

    @Test
    fun `given suspended unlock, when logout resets the store, then late success cannot cross the session`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        val gate = CompletableDeferred<Unit>()
        fixture.pinReadGate = gate
        val unlock = async { session.unlock("1234") }
        runCurrent()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        val reset = async { session.initialize() }
        gate.complete(Unit)
        unlock.await()
        reset.await()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.activeRole).isNull()
    }

    @Test
    fun `given same-store refresh fails, when retried, then a valid PIN unlocks`() = runTest {
        // GIVEN
        val fixture = fixture()
        val configured = fixture.pins
        val session = session(fixture)
        session.initialize()
        fixture.pins = Result.failure(IllegalStateException())

        // WHEN
        session.initialize()
        fixture.pins = configured
        session.initialize()
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.isLocked).isFalse()
        assertThat(session.state.value.activeRole).isEqualTo(fixture.admin)
        assertThat(fixture.records.getValue(1).failures).isZero()
    }

    @Test
    fun `given no selected store, when four digits are entered, then the failed entry clears without unlock`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        val session = session(fixture())
        session.initialize()

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.isLocked).isTrue()

        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
    }

    @Test
    fun `given first PIN setup, when activating the saved PIN, then no intermediate lock is published`() = runTest {
        // GIVEN
        val fixture = fixture()
        val configured = fixture.pins
        fixture.pins = Result.success(emptyMap())
        val session = session(fixture)
        session.initialize()
        val lockedStates = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.state.collect { lockedStates += it.isLocked }
        }
        fixture.pins = configured

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.activeRole).isEqualTo(fixture.admin)
        assertThat(session.isEnabled).isTrue()
        assertThat(lockedStates).containsOnly(false)
    }

    @Test
    fun `given first PIN setup with failed attempt persistence, when activating, then the session stays locked`() = runTest {
        // GIVEN
        val fixture = fixture()
        val configured = fixture.pins
        fixture.pins = Result.success(emptyMap())
        val session = session(fixture)
        session.initialize()
        fixture.pins = configured
        fixture.writeError = true

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        assertThat(session.state.value.activeRole).isNull()
    }

    @Test
    fun `when an operator unlocks and locks, then the state flow exposes and removes the role`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        val roles = mutableListOf<WooPosLocalRole?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.state.map { it.activeRole }.distinctUntilChanged().collect { roles += it }
        }

        // WHEN
        session.unlock("5678")
        session.lock()

        // THEN
        assertThat(roles).containsExactly(null, fixture.cashier, null)
    }

    @Test
    fun `given an Admin guide, when locking then unlocking as Admin, then presentation can remain without lock authority`() = runTest {
        // GIVEN
        val session = session(fixture())
        session.initialize()
        session.unlock("1234")
        val capability = WooPosCapability.MANAGE_STORE_SETTINGS
        assertThat(session.canRetainProtectedState(capability)).isTrue()

        // WHEN
        session.lock()

        // THEN
        assertThat(session.canRetainProtectedState(capability)).isTrue()
        assertThat(session.allows(capability)).isFalse()

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.canRetainProtectedState(capability)).isTrue()
        assertThat(session.allows(capability)).isTrue()
    }

    @Test
    fun `given a retained guide during lock, when a Cashier unlocks, then it cannot remain`() = runTest {
        // GIVEN
        val session = session(fixture())
        session.initialize()
        val capability = WooPosCapability.MANAGE_STORE_SETTINGS
        assertThat(session.canRetainProtectedState(capability)).isTrue()

        // WHEN
        session.unlock("5678")

        // THEN
        assertThat(session.canRetainProtectedState(capability)).isFalse()
        assertThat(session.allows(capability)).isFalse()
    }

    @Test
    fun `given a retained guide during lock, when the store changes, then it cannot remain`() = runTest {
        // GIVEN
        val session = session(fixture())
        session.initialize()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })

        // THEN
        assertThat(session.canRetainProtectedState(WooPosCapability.MANAGE_STORE_SETTINGS)).isFalse()
    }

    @Test
    fun `given a retained guide during lock, when logout invalidates authority before site clearing, then it cannot remain`() = runTest {
        // GIVEN
        val fixture = fixture()
        val limiter = fixture.rateLimiter()
        val session = session(fixture, limiter)
        session.initialize()

        // WHEN
        limiter.onLogout()

        // THEN
        assertThat(selectedSite.getOrNull()?.id).isEqualTo(1)
        assertThat(session.canRetainProtectedState(WooPosCapability.MANAGE_STORE_SETTINGS)).isFalse()
    }

    @Test
    fun `given first protected unlock, when PIN succeeds, then the next launch must reopen POS`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        clearInvocations(fixture.lockSettings)

        // WHEN
        session.unlock("1234")

        // THEN
        verify(fixture.lockSettings).setPOSActive(eq(1), eq(true), any())
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
    }

    @Test
    fun `given an initialized session, when it ends, then old authority cannot return`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        session.unlock("1234")

        // WHEN
        session.end()
        session.initialize()
        session.unlock("1234")

        // THEN
        verify(fixture.lockSettings).setPOSActive(eq(1), eq(false), any())
        assertThat(session.allows(WooPosCapability.EXIT_POS)).isFalse()
        assertThat(session.approvalScope()).isNull()
    }

    @Test
    fun `given first PIN setup did not complete, when POS exits, then the active marker clears`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        val session = session(fixture)
        session.initialize()
        assertThat(session.preparePINActivation { true }).isTrue()

        // WHEN
        val exited = session.end()

        // THEN
        inOrder(fixture.lockSettings) {
            verify(fixture.lockSettings).setPOSActive(eq(1), eq(true), any())
            verify(fixture.lockSettings).setPOSActive(eq(1), eq(false), any())
        }
        assertThat(exited).isTrue()
        assertThat(session.state.value).isEqualTo(WooPosAccessSessionState.Unprotected)
    }

    @Test
    fun `given marker clear fails, when exiting POS, then require a fresh PIN before trying again`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        session.unlock("1234")
        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(false), any())).thenReturn(false)

        // WHEN
        val exited = session.end()

        // THEN
        assertThat(exited).isFalse()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        assertThat(session.allows(WooPosCapability.EXIT_POS)).isFalse()

        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(true), any())).thenReturn(false)
        session.retryStorage()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)

        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(true), any())).thenReturn(true)
        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(false), any())).thenReturn(true)
        session.retryStorage()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Idle)
        assertThat(session.allows(WooPosCapability.EXIT_POS)).isFalse()
        session.unlock("1234")
        assertThat(session.allows(WooPosCapability.EXIT_POS)).isTrue()
        assertThat(session.end()).isTrue()
    }

    @Test
    fun `given PIN storage fails, when POS initializes, then its next launch still requires containment`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.failure(IllegalStateException()) }
        val session = session(fixture)

        // WHEN
        session.initialize()

        // THEN
        verify(fixture.lockSettings).setPOSActive(eq(1), eq(true), any())
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
    }

    @Test
    fun `given protection is off, when mode cleanup fails, then POS does not require a nonexistent PIN`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        whenever(fixture.lockSettings.setPOSActive(eq(1), eq(false), any())).thenReturn(false)
        val session = session(fixture)

        // WHEN
        session.initialize()

        // THEN
        assertThat(session.state.value).isEqualTo(WooPosAccessSessionState.Unprotected)
        assertThat(session.isEnabled).isFalse()
    }

    private fun fixture() = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)

    @Test
    fun `given a protected entry, when refreshing and locking again, then entry is recorded once`() = runTest {
        // GIVEN
        val session = session(fixture())

        // WHEN
        session.initialize()
        session.initialize()
        session.lock()
        session.refreshWait()

        // THEN
        verify(analytics).track(
            Event.Locked(LockReason.ENTRY)
        )
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given an active operator, when credential reads fail repeatedly, then fail closed is recorded once`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        session.unlock("1234")
        clearInvocations(analytics)
        fixture.pins = Result.failure(IOException())

        // WHEN
        session.initialize()
        session.initialize()

        // THEN
        verify(analytics).track(
            Event.Locked(LockReason.FAIL_CLOSED)
        )
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given an initial credential read failure, when entry initializes, then reason remains entry`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.failure(IOException()) }
        val session = session(fixture)

        // WHEN
        session.initialize()

        // THEN
        verify(analytics).track(
            Event.Locked(LockReason.ENTRY)
        )
    }

    @Test
    fun `given an unlock submission, when attempt storage fails, then one verification error is tracked`() = runTest {
        // GIVEN
        val fixture = fixture()
        val session = session(fixture)
        session.initialize()
        clearInvocations(analytics)
        fixture.readError = true

        // WHEN
        session.unlock("1234")
        session.refreshWait()

        // THEN
        verify(analytics).track(Event.UnlockFailed(PINFailureReason.VERIFICATION_ERROR))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given changed lock settings, when a PIN is accepted, then the applied values are tracked`() = runTest {
        // GIVEN
        val applied = WooPosLockPreferences(
            locksInBackground = false,
            locksAfterSale = true,
            inactivityTimeout = WooPosInactivityLockTimeout.NEVER
        )
        val fixture = fixture()
        whenever(fixture.lockSettings.preferences(1)).thenReturn(flowOf(applied))
        val session = session(fixture)
        session.initialize()

        // WHEN
        session.unlock("5678")

        // THEN
        verify(analytics).track(Event.UnlockSuccess(WooPosLocalRole.CASHIER, applied))
    }

    @Test
    fun `given accepted PIN with pending preferences, when POS locks again, then both completed outcomes are tracked`() = runTest {
        // GIVEN
        val fixture = fixture()
        val preferencesReady = CompletableDeferred<Unit>()
        whenever(fixture.lockSettings.preferences(1)).thenReturn(
            flow {
                preferencesReady.await()
                emit(WooPosLockPreferences())
            }
        )
        val session = session(fixture)
        session.initialize()
        clearInvocations(analytics)
        val unlock = async { session.unlock("5678") }
        runCurrent()
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.CASHIER)

        // WHEN
        session.lock()
        preferencesReady.complete(Unit)
        unlock.await()

        // THEN
        verify(analytics).track(Event.Locked(LockReason.MANUAL))
        verify(analytics).track(Event.UnlockSuccess(WooPosLocalRole.CASHIER, WooPosLockPreferences()))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given accepted PIN with pending preferences, when logout retires the session, then no unlock is tracked`() = runTest {
        // GIVEN
        val fixture = fixture()
        val preferencesReady = CompletableDeferred<Unit>()
        whenever(fixture.lockSettings.preferences(1)).thenReturn(
            flow {
                preferencesReady.await()
                emit(WooPosLockPreferences())
            }
        )
        val limiter = fixture.rateLimiter()
        val session = session(fixture, limiter)
        session.initialize()
        clearInvocations(analytics)
        val unlock = async { session.unlock("5678") }
        runCurrent()

        // WHEN
        limiter.onLogout()
        preferencesReady.complete(Unit)
        unlock.await()

        // THEN
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given overlapping entry reads, when initialization completes, then the entry lock is tracked once`() = runTest {
        // GIVEN
        val pinsReady = CompletableDeferred<Unit>()
        val fixture = fixture().apply { pinReadGate = pinsReady }
        val session = session(fixture)

        // WHEN
        val first = async { session.initialize() }
        runCurrent()
        val second = async { session.initialize() }
        runCurrent()
        pinsReady.complete(Unit)
        first.await()
        second.await()

        // THEN
        verify(analytics).track(Event.Locked(LockReason.ENTRY))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given first Admin setup, when the saved PIN activates Admin, then no lock-screen unlock is recorded`() = runTest {
        // GIVEN
        val fixture = fixture()
        val configured = fixture.pins
        fixture.pins = Result.success(emptyMap())
        val session = session(fixture)
        session.initialize()
        fixture.pins = configured

        // WHEN
        session.unlock("1234")

        // THEN
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given initial unknown site, when entry initializes twice, then access stays blocked without site analytics`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        val session = session(fixture())

        // WHEN
        session.initialize()
        session.initialize()

        // THEN
        assertThat(session.state.value.isLocked).isTrue()
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given a running site session, when its selected site is cleared, then no new entry lock is recorded`() = runTest {
        // GIVEN
        val session = session(fixture())
        session.initialize()
        session.unlock("1234")
        clearInvocations(analytics)

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        session.initialize()
        session.initialize()
        session.lock()

        // THEN
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given PINs and remote off, when initializing, then Roles stays on without reading the flag`() = runTest {
        // GIVEN
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture())

        // WHEN
        session.initialize()
        session.unlock("1234")

        // THEN
        assertThat(session.rolesEnabled).isTrue()
        assertThat(session.state.value.activeRole).isEqualTo(WooPosLocalRole.ADMIN)
        verifyNoInteractions(flags)
    }

    @Test
    fun `given unreadable PINs and remote off, when initializing, then storage error stays locked without reading the flag`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.failure(IOException()) }
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture)

        // WHEN
        session.initialize()

        // THEN
        assertThat(session.rolesEnabled).isTrue()
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.StorageUnavailable)
        verifyNoInteractions(flags)
    }

    @Test
    fun `given no PINs, when remote changes, then only the next session uses the new value`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        val session = session(fixture)
        session.initialize()

        // WHEN
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        session.initialize()
        val next = session(fixture)
        next.initialize()

        // THEN
        assertThat(session.rolesEnabled).isTrue()
        assertThat(session.canSetUpPINs()).isTrue()
        assertThat(next.rolesEnabled).isFalse()
        assertThat(next.canSetUpPINs()).isFalse()
    }

    @Test
    fun `given remote off session, when remote turns on, then only the next session enables setup`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture)
        session.initialize()

        // WHEN
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(true)
        session.initialize()
        val next = session(fixture)
        next.initialize()

        // THEN
        assertThat(session.rolesEnabled).isFalse()
        assertThat(next.rolesEnabled).isTrue()
    }

    @Test
    fun `given PINs only on the previous site and remote off, when switching sites, then Roles is off for the new site`() = runTest {
        // GIVEN
        val fixture = fixture()
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        whenever(fixture.store.getPINs(2)).thenReturn(Result.success(emptyMap()))
        val previous = session(fixture)
        previous.initialize()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        val next = session(fixture)
        next.initialize()

        // THEN
        assertThat(previous.rolesEnabled).isFalse()
        assertThat(next.rolesEnabled).isFalse()
        assertThat(next.state.value).isEqualTo(WooPosAccessSessionState.Unprotected)
    }

    @Test
    fun `given Admin PIN only and remote off, when initializing, then Admin can still manage PINs`() = runTest {
        // GIVEN
        val fixture = fixture().apply {
            pins = pins.map { it.filterKeys { role -> role == WooPosLocalRole.ADMIN } }
        }
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture)

        // WHEN
        session.initialize()
        session.unlock("1234")

        // THEN
        assertThat(session.rolesEnabled).isTrue()
        assertThat(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).isTrue()
        verifyNoInteractions(flags)
    }

    @Test
    fun `when a session is constructed, then access is blocked until the async PIN check finishes`() {
        // GIVEN
        val fixture = fixture()

        // WHEN
        val session = session(fixture)

        // THEN
        assertThat(session.state.value.status).isEqualTo(WooPosPINEntryStatus.Initializing)
        assertThat(session.allows(WooPosCapability.MANAGE_STORE_SETTINGS)).isFalse()
        assertThat(fixture.pinReads).isZero()
        verifyNoInteractions(flags)
    }

    @Test
    fun `given a remote-off unprotected session, when the site changes, then its old authority is rejected`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val previous = session(fixture)
        previous.initialize()
        assertThat(previous.allows(WooPosCapability.EXIT_POS)).isTrue()

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        val current = session(fixture)
        current.initialize()

        // THEN
        assertThat(previous.allows(WooPosCapability.EXIT_POS)).isFalse()
        assertThat(current.allows(WooPosCapability.EXIT_POS)).isTrue()
    }

    @Test
    fun `given a remote-off unprotected session, when it exits, then its old authority is rejected`() = runTest {
        // GIVEN
        val fixture = fixture().apply { pins = Result.success(emptyMap()) }
        whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)
        val session = session(fixture)
        session.initialize()

        // WHEN
        assertThat(session.end()).isTrue()

        // THEN
        assertThat(session.allows(WooPosCapability.EXIT_POS)).isFalse()
    }

    private fun session(
        fixture: WooPosLocalRateLimiterTestFixture,
        rateLimiter: WooPosLocalRateLimiter = fixture.rateLimiter(),
    ) = WooPosAccessSession(
        flags,
        selectedSite,
        rateLimiter,
        analytics,
        fixture.lockSettings,
    )
}
