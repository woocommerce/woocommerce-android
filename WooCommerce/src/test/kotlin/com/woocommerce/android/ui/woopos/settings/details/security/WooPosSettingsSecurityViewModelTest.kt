package com.woocommerce.android.ui.woopos.settings.details.security

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole.ADMIN
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole.CASHIER
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosInactivityLockTimeout
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINError
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINHash
import com.woocommerce.android.ui.woopos.settings.SETTINGS_SECURITY_SOURCE_KEY
import com.woocommerce.android.ui.woopos.settings.details.security.WooPosSettingsSecurityState.Protected
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.SecurityOpenSource
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosSettingsSecurityViewModelTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val analytics: WooPosRolesAnalyticsTracker = mock()
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = 1 })
        on { observe() }.thenReturn(flowOf(SiteModel().apply { id = 1 }))
    }
    private val store: WooPosLocalPINStore = mock()
    private val lockSettings: WooPosLockSettings = mock {
        on { preferences(any()) }.thenReturn(flowOf(WooPosLockPreferences()))
    }
    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(WooPosAccessSessionState.Unprotected)
    private val session: WooPosAccessSession = mock {
        on { state }.thenReturn(sessionState)
        on { allows(any()) }.thenAnswer { sessionState.value.allows(it.getArgument(0)) }
        on { approvalScope() }.thenReturn(WooPosAccessSession.ApprovalScope(1, 1))
    }

    @Test
    fun `given no PINs, when Learn more is tapped, then the guide opens and the tap is tracked once`() = runTest {
        givenPINs()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val url = viewModel.onLearnMoreClicked()

        assertThat(url).isEqualTo("https://woocommerce.com/document/woocommerce-pos-security-pins/")
        verify(analytics).track(Event.RolesLearnMoreTapped)
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given Admin access, when Learn more is tapped, then the same guide opens and the tap is tracked once`() =
        runTest {
            givenAdminSession(ADMIN)
            val viewModel = createViewModel()
            advanceUntilIdle()

            val url = viewModel.onLearnMoreClicked()

            assertThat(url).isEqualTo("https://woocommerce.com/document/woocommerce-pos-security-pins/")
            verify(analytics).track(Event.RolesLearnMoreTapped)
            verifyNoMoreInteractions(analytics)
        }

    @Test
    fun `given a lock before the tap, when Learn more is tapped, then the guide stays closed without tracking`() =
        runTest {
            givenAdminSession(ADMIN)
            val viewModel = createViewModel()
            advanceUntilIdle()
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)

            assertThat(viewModel.onLearnMoreClicked()).isNull()
            verifyNoInteractions(analytics)
        }

    @Test
    fun `given an Admin change, when approval is requested, then a fresh Admin challenge is required`() = runTest {
        givenAdminSession(ADMIN)
        assertThat(createViewModel().approvalForPINChange(ADMIN))
            .isEqualTo(WooPosApprovalAction.ChangeAdminPIN)
    }

    @Test
    fun `given a Cashier change, when approval is requested, then no additional challenge is required`() = runTest {
        givenAdminSession(ADMIN)
        assertThat(createViewModel().approvalForPINChange(CASHIER)).isNull()
    }

    @Test
    fun `given Cashier removal fails, when deletion completes, then both PINs remain protected`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        whenever(store.removePIN(eq(1), eq(CASHIER), any()))
            .thenReturn(Result.failure(WooPosPINError.StaleRequest))
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.deleteCashierPIN()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = true, removalFailed = true))
        verify(session, never()).initialize()
    }

    @Test
    fun `given no PINs, when Security opens, then it offers access control setup`() = runTest {
        // GIVEN
        givenPINs()

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Off)
    }

    @Test
    fun `given only an Admin PIN, when Admin opens Security, then Cashier setup is offered`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = false, removalFailed = false))
    }

    @Test
    fun `given Admin on Security, when a lock choice changes, then it is saved and shown`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        val changed = WooPosLockPreferences(locksAfterSale = true)
        givenLockPreferenceWrites()
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // THEN
        assertThat((viewModel.state.value as Protected).lockPreferences).isEqualTo(changed)
        verify(analytics).track(Event.LockSettingChanged("lock_after_sale", "true"))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given Admin changes lock settings, when saved, then every new value is a String`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        givenLockPreferenceWrites()
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.updateBackgroundLock(false)
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()
        viewModel.updateBackgroundLock(true)
        viewModel.updateAfterSaleLock(false)
        advanceUntilIdle()
        val timeouts = listOf(
            WooPosInactivityLockTimeout.NEVER to "never",
            WooPosInactivityLockTimeout.ONE_MINUTE to "1",
            WooPosInactivityLockTimeout.TWO_MINUTES to "2",
            WooPosInactivityLockTimeout.FIVE_MINUTES to "5",
            WooPosInactivityLockTimeout.TEN_MINUTES to "10",
            WooPosInactivityLockTimeout.FIFTEEN_MINUTES to "15",
        )
        timeouts.forEach { (timeout, _) ->
            viewModel.updateInactivityTimeout(timeout)
            advanceUntilIdle()
        }

        // THEN
        verify(analytics).track(Event.LockSettingChanged("lock_on_background", "false"))
        verify(analytics).track(Event.LockSettingChanged("lock_on_background", "true"))
        verify(analytics).track(Event.LockSettingChanged("lock_after_sale", "true"))
        verify(analytics).track(Event.LockSettingChanged("lock_after_sale", "false"))
        timeouts.forEach { (_, value) ->
            verify(analytics).track(Event.LockSettingChanged("inactivity_timeout", value))
        }
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given stale displayed settings, when a saved value is selected twice, then only its first change is tracked`() =
        runTest {
            // GIVEN
            givenAdminSession(ADMIN)
            givenLockPreferenceWrites()
            whenever(lockSettings.preferences(1)).thenReturn(flowOf(WooPosLockPreferences()))
            val viewModel = createViewModel()
            advanceUntilIdle()

            // WHEN
            viewModel.updateAfterSaleLock(true)
            advanceUntilIdle()
            viewModel.updateAfterSaleLock(true)
            advanceUntilIdle()

            // THEN
            verify(analytics).track(Event.LockSettingChanged("lock_after_sale", "true"))
            verifyNoMoreInteractions(analytics)
        }

    @Test
    fun `given a store changes during a setting save, when it completes, then its event is omitted`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        whenever(lockSettings.update(eq(1), any())).doSuspendableAnswer {
            it.getArgument<(WooPosLockPreferences) -> WooPosLockPreferences>(1)(WooPosLockPreferences())
            whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
            true
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // THEN
        verifyNoInteractions(analytics)
    }

    @Test
    fun `given POS locks during a setting save, when it completes, then the committed change is tracked`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        whenever(lockSettings.update(eq(1), any())).doSuspendableAnswer {
            it.getArgument<(WooPosLockPreferences) -> WooPosLockPreferences>(1)(WooPosLockPreferences())
            sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
            true
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Restricted)
        verify(analytics).track(Event.LockSettingChanged("lock_after_sale", "true"))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given temporary default settings, when saved values arrive, then open Security updates without refresh`() =
        runTest {
            // GIVEN
            givenAdminSession(ADMIN)
            val preferences = MutableStateFlow(WooPosLockPreferences())
            whenever(lockSettings.preferences(1)).thenReturn(preferences)
            val viewModel = createViewModel()
            advanceUntilIdle()

            // WHEN
            val saved = WooPosLockPreferences(locksInBackground = false, locksAfterSale = true)
            preferences.value = saved
            advanceUntilIdle()

            // THEN
            assertThat((viewModel.state.value as Protected).lockPreferences).isEqualTo(saved)
        }

    @Test
    fun `given a save fails, when a lock choice changes, then Security reports the error and shows the saved value`() =
        runTest {
            // GIVEN
            givenAdminSession(ADMIN)
            whenever(lockSettings.update(eq(1), any())).doSuspendableAnswer {
                it.getArgument<(WooPosLockPreferences) -> WooPosLockPreferences>(1)(WooPosLockPreferences())
                false
            }
            val viewModel = createViewModel()
            advanceUntilIdle()

            // WHEN
            viewModel.updateAfterSaleLock(true)
            advanceUntilIdle()

            // THEN
            val state = viewModel.state.value as Protected
            assertThat(state.lockPreferencesSaveFailed).isTrue()
            assertThat(state.lockPreferences).isEqualTo(WooPosLockPreferences())
            verifyNoInteractions(analytics)
        }

    @Test
    fun `given a save failed, when a retry succeeds, then Security clears the error`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        whenever(lockSettings.update(eq(1), any())).thenReturn(false, true)
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // WHEN
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // THEN
        assertThat((viewModel.state.value as Protected).lockPreferencesSaveFailed).isFalse()
    }

    @Test
    fun `given Cashier on Security, when a lock choice changes, then nothing is saved`() = runTest {
        // GIVEN
        givenPINs(ADMIN, CASHIER)
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.updateAfterSaleLock(true)
        advanceUntilIdle()

        // THEN
        verify(lockSettings, never()).update(any(), any())
    }

    @Test
    fun `given both PINs, when Admin opens Security, then the Cashier PIN is shown as set`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = true, removalFailed = false))
    }

    @Test
    fun `given a Cashier session, when Security opens, then PIN controls are unavailable`() = runTest {
        // GIVEN
        givenPINs(ADMIN, CASHIER)
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Restricted)
    }

    @Test
    fun `given unreadable PIN storage, when Security opens, then it never offers setup`() = runTest {
        // GIVEN
        whenever(store.getPINs(1)).thenReturn(Result.failure(WooPosPINError.StorageFailure))

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Unavailable)
    }

    @Test
    fun `when the first Admin PIN unlocks the session, then Security shows protection on`() = runTest {
        // GIVEN
        givenPINs()
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        givenAdminSession(ADMIN)
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = false, removalFailed = false))
    }

    @Test
    fun `given a saved Cashier PIN, when Security refreshes, then the Cashier PIN is shown as set`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        givenPINs(ADMIN, CASHIER)
        viewModel.refresh()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = true, removalFailed = false))
    }

    @Test
    fun `when protection is turned off, then both PINs are removed and setup is offered again`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        whenever(store.removePIN(eq(1), eq(ADMIN), any())).doSuspendableAnswer {
            givenPINs()
            Result.success(Unit)
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        advanceUntilIdle()

        // THEN
        verify(store).removePIN(eq(1), eq(ADMIN), any())
        verify(analytics).track(Event.PINRemoved(ADMIN))
        verify(session, never()).initialize()
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Off)
    }

    @Test
    fun `given removal failure, when protection is turned off, then protection stays on with an error`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        whenever(store.removePIN(eq(1), eq(ADMIN), any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = true, removalFailed = true))
    }

    @Test
    fun `given a pending removal, when the toggle is switched again, then PINs are removed once`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        val gate = CompletableDeferred<Unit>()
        whenever(store.removePIN(eq(1), eq(ADMIN), any())).doSuspendableAnswer {
            gate.await()
            Result.success(Unit)
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        verify(store, times(1)).removePIN(any(), any(), any())
    }

    @Test
    fun `given a pending removal, when the selected store changes, then the new store's state is shown`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        whenever(store.getPINs(2)).thenReturn(Result.success(emptyMap()))
        val gate = CompletableDeferred<Unit>()
        whenever(store.removePIN(eq(1), eq(ADMIN), any())).doSuspendableAnswer {
            gate.await()
            Result.failure(WooPosPINError.StorageFailure)
        }
        val viewModel = createViewModel()
        advanceUntilIdle()
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = 2 })
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        verify(session, never()).initialize()
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Off)
    }

    @Test
    fun `given a Cashier session, when the toggle is switched off, then no PIN is removed`() = runTest {
        // GIVEN
        givenPINs(ADMIN, CASHIER)
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        advanceUntilIdle()

        // THEN
        verify(store, never()).removePIN(any(), any(), any())
    }

    @Test
    fun `given Admin Security, when the session becomes Cashier, then PIN controls close and stay ignored`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        advanceUntilIdle()
        launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Restricted)
        verify(store, never()).removePIN(any(), any(), any())
    }

    @Test
    fun `given committed removal, when its approval request is cancelled, then the session reads the removed PINs`() =
        runTest {
            // GIVEN
            givenAdminSession(ADMIN)
            val gate = CompletableDeferred<Unit>()
            whenever(store.removePIN(eq(1), eq(ADMIN), any())).doSuspendableAnswer {
                assertThat(it.getArgument<() -> Boolean>(2).invoke()).isTrue()
                givenPINs()
                gate.await()
                Result.success(Unit)
            }
            val viewModel = createViewModel()
            advanceUntilIdle()
            val request = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }

            // WHEN
            request.cancel()
            gate.complete(Unit)
            advanceUntilIdle()

            // THEN
            verify(session).initialize()
        }

    @Test
    fun `given removal before commit, when its approval request is cancelled, then protection is preserved`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        val gate = CompletableDeferred<Unit>()
        var committed = false
        whenever(store.removePIN(eq(1), eq(ADMIN), any())).doSuspendableAnswer {
            gate.await()
            if (it.getArgument<() -> Boolean>(2).invoke()) {
                committed = true
                givenPINs()
                Result.success(Unit)
            } else {
                Result.failure(WooPosPINError.StaleRequest)
            }
        }
        val viewModel = createViewModel()
        advanceUntilIdle()
        val request = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.removeProtection() }

        // WHEN
        request.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(committed).isFalse()
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = true, removalFailed = false))
        verify(session, never()).initialize()
    }

    @Test
    fun `given no selected store, when Security opens, then it never offers setup`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)

        // WHEN
        val viewModel = createViewModel()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Unavailable)
    }

    @Test
    fun `given POS locked in a wait, when the countdown updates, then PINs are not read`() = runTest {
        // GIVEN
        givenPINs(ADMIN)
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Wait(30))
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Wait(29))
        advanceUntilIdle()

        // THEN
        verify(store, never()).getPINs(any())
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Restricted)
    }

    @Test
    fun `given a pending read, when the session becomes Cashier, then the stale read is not shown`() = runTest {
        // GIVEN
        val gate = CompletableDeferred<Unit>()
        whenever(store.getPINs(1)).doSuspendableAnswer {
            gate.await()
            Result.success(mapOf(ADMIN to HASH))
        }
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
        val viewModel = createViewModel()

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(CASHIER)
        gate.complete(Unit)
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(WooPosSettingsSecurityState.Restricted)
    }

    @Test
    fun `given both PINs, when Cashier PIN is deleted, then Admin protection remains`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN, CASHIER)
        whenever(store.removePIN(eq(1), eq(CASHIER), any())).doSuspendableAnswer {
            givenPINs(ADMIN)
            Result.success(Unit)
        }
        val viewModel = createViewModel()
        advanceUntilIdle()

        // WHEN
        viewModel.deleteCashierPIN()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(protected(hasCashierPIN = false, removalFailed = false))
        verify(store, never()).removePIN(eq(1), eq(ADMIN), any())
        verify(session, never()).initialize()
    }

    @Test
    fun `given recovery entry, when a Security visit starts, then its source is recorded once`() = runTest {
        // GIVEN
        givenPINs()
        val viewModel = createViewModel(
            SavedStateHandle(
                mapOf(
                    SETTINGS_SECURITY_SOURCE_KEY to "RECOVERY_REMINDER"
                )
            )
        )

        // WHEN
        viewModel.onSecurityOpened()
        advanceUntilIdle()

        // THEN
        verify(analytics).track(Event.SecurityOpened(SecurityOpenSource.RECOVERY_REMINDER))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given Security paused for OS Settings, when it returns, then the new visit is recorded`() = runTest {
        // GIVEN
        givenAdminSession(ADMIN)
        val viewModel = createViewModel()
        val visit = viewModel.onSecurityOpened()
        advanceUntilIdle()

        // WHEN
        visit.cancel()
        viewModel.onSecurityOpened()
        advanceUntilIdle()

        // THEN
        verify(analytics, times(2)).track(Event.SecurityOpened(SecurityOpenSource.SETTINGS))
    }

    @Test
    fun `given Security waits behind a lock, when Admin unlocks twice in one visit, then the visit is recorded once`() = runTest {
        // GIVEN
        givenPINs(ADMIN)
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        val viewModel = createViewModel()
        viewModel.onSecurityOpened()
        advanceUntilIdle()
        verifyNoInteractions(analytics)

        // WHEN
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
        advanceUntilIdle()
        sessionState.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)
        advanceUntilIdle()
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
        advanceUntilIdle()

        // THEN
        verify(analytics).track(Event.SecurityOpened(SecurityOpenSource.SETTINGS))
        verifyNoMoreInteractions(analytics)
    }

    @Test
    fun `given recovery source was consumed, when its saved route is restored, then the next visit uses settings`() = runTest {
        // GIVEN
        givenPINs()
        val savedState = SavedStateHandle(mapOf(SETTINGS_SECURITY_SOURCE_KEY to "RECOVERY_REMINDER"))
        createViewModel(savedState).onSecurityOpened()
        advanceUntilIdle()

        // WHEN
        createViewModel(savedState).onSecurityOpened()
        advanceUntilIdle()

        // THEN
        verify(analytics).track(Event.SecurityOpened(SecurityOpenSource.RECOVERY_REMINDER))
        verify(analytics).track(Event.SecurityOpened(SecurityOpenSource.SETTINGS))
        verifyNoMoreInteractions(analytics)
    }

    private fun createViewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = WooPosSettingsSecurityViewModel(
        selectedSite,
        store,
        session,
        lockSettings,
        analytics,
        savedState
    )

    private suspend fun givenAdminSession(vararg pins: WooPosLocalRole) {
        givenPINs(*pins)
        sessionState.value = WooPosAccessSessionState.Unlocked(ADMIN)
    }

    private suspend fun givenLockPreferenceWrites() {
        val preferences = MutableStateFlow(WooPosLockPreferences())
        whenever(lockSettings.preferences(1)).thenReturn(preferences)
        whenever(lockSettings.update(eq(1), any())).doSuspendableAnswer {
            val change = it.getArgument<(WooPosLockPreferences) -> WooPosLockPreferences>(1)
            preferences.value = change(preferences.value)
            true
        }
    }

    private suspend fun givenPINs(vararg roles: WooPosLocalRole) {
        whenever(store.getPINs(1)).thenReturn(Result.success(roles.associateWith { HASH }))
    }

    private fun protected(hasCashierPIN: Boolean, removalFailed: Boolean) =
        Protected(hasCashierPIN, removalFailed, WooPosLockPreferences())

    private companion object {
        val HASH: WooPosPINHash = WooPosPINHash.create("1234")
    }
}
