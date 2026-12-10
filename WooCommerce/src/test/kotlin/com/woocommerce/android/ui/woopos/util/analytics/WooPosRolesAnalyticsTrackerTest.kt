package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINHash
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningState
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.LockReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRolesAnalyticsTrackerTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val tracker: WooPosAnalyticsTracker = mock()
    private val accessSession: WooPosAccessSession = mock {
        on { state }.thenReturn(MutableStateFlow(WooPosAccessSessionState.Unprotected))
    }
    private val store: WooPosLocalPINStore = mock()
    private val selectedSite: SelectedSite = mock()
    private val appPinning: WooPosAppPinningState = mock()
    private val logoutVersion = MutableStateFlow(0L)
    private val rateLimiter: WooPosLocalRateLimiter = mock {
        on { logoutVersion }.thenReturn(this@WooPosRolesAnalyticsTrackerTest.logoutVersion)
    }
    private val analytics = WooPosRolesAnalyticsTracker(
        tracker,
        { accessSession },
        store,
        selectedSite,
        appPinning,
        rateLimiter,
    )

    @Before
    fun setUp() {
        whenever(accessSession.rolesEnabled).thenReturn(true)
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = SITE_ID })
    }

    @Test
    fun `given session initialization in progress, when loading analytics, then wait for the effective Roles value`() = runTest {
        // GIVEN
        val state = MutableStateFlow<WooPosAccessSessionState>(
            WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Initializing)
        )
        whenever(accessSession.state).thenReturn(state)
        whenever(accessSession.rolesEnabled).thenReturn(false)
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.success(emptyMap()))
        val properties = async(start = CoroutineStart.UNDISPATCHED) { analytics.loadedProperties() }
        assertThat(properties.isCompleted).isFalse()

        // WHEN
        whenever(accessSession.rolesEnabled).thenReturn(true)
        state.value = WooPosAccessSessionState.Unprotected

        // THEN
        assertThat(properties.await()).containsEntry("access_control_mode", "none")
    }

    @Test
    fun `given Roles off, when tracking and loading, then no event or Roles data is read`() = runTest {
        // GIVEN
        whenever(accessSession.rolesEnabled).thenReturn(false)

        // WHEN
        analytics.track(Event.Locked(LockReason.ENTRY))
        val properties = analytics.loadedProperties()
        analytics.refreshDeviceSecurityState()
        analytics.observeDeviceSecurity()

        // THEN
        assertThat(properties).isEmpty()
        verifyNoInteractions(tracker, store, appPinning)
    }

    @Test
    fun `given Roles on, when tracking a Roles event, then the existing tracker receives it`() = runTest {
        // GIVEN
        val event = Event.Locked(LockReason.MANUAL)

        // WHEN
        analytics.track(event)

        // THEN
        verify(tracker).enqueue(event)
    }

    @Test
    fun `given both local PIN slots and active App Pinning, when loading, then snapshots use native Booleans`() = runTest {
        // GIVEN
        whenever(store.getPINs(SITE_ID)).thenReturn(
            Result.success(mapOf(WooPosLocalRole.ADMIN to mock(), WooPosLocalRole.CASHIER to mock()))
        )
        whenever(appPinning.isActive()).thenReturn(true)

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(
            mapOf("access_control_mode" to "local", "cashier_pin_configured" to true, "device_security_active" to true)
        )
    }

    @Test
    fun `given only the Admin PIN and inactive App Pinning, when loading, then Cashier and device snapshots are false`() = runTest {
        // GIVEN
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.success(mapOf(WooPosLocalRole.ADMIN to mock())))
        whenever(appPinning.isActive()).thenReturn(false)

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(
            mapOf(
                "access_control_mode" to "local",
                "cashier_pin_configured" to false,
                "device_security_active" to false,
            )
        )
    }

    @Test
    fun `given no saved PINs, when loading, then access mode is none and Cashier is false`() = runTest {
        // GIVEN
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.success(emptyMap()))

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsEntry("access_control_mode", "none")
        assertThat(properties).containsEntry("cashier_pin_configured", false)
        assertThat(properties).doesNotContainKeys("lock_on_background", "lock_after_sale", "inactivity_timeout")
    }

    @Test
    fun `given failed credentials and an unknown OS state, when loading, then unknown fields are omitted`() = runTest {
        // GIVEN
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.failure(IOException()))
        whenever(appPinning.isActive()).thenReturn(null)

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).isEmpty()
    }

    @Test
    fun `given failed credentials and a known OS state, when loading, then only the device snapshot is included`() = runTest {
        // GIVEN
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.failure(IOException()))
        whenever(appPinning.isActive()).thenReturn(false)

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(mapOf("device_security_active" to false))
    }

    @Test
    fun `given no selected store, when loading, then only known device security is included`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)
        whenever(appPinning.isActive()).thenReturn(true)

        // WHEN
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(mapOf("device_security_active" to true))
        verifyNoInteractions(store)
    }

    @Test
    fun `given a credential read in progress, when the store changes, then old PIN snapshots are omitted`() = runTest {
        // GIVEN
        val pins = CompletableDeferred<Result<Map<WooPosLocalRole, WooPosPINHash>>>()
        whenever(store.getPINs(SITE_ID)).doSuspendableAnswer { pins.await() }
        whenever(appPinning.isActive()).thenReturn(false)
        val properties = async(start = CoroutineStart.UNDISPATCHED) { analytics.loadedProperties() }

        // WHEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { id = SITE_ID + 1 })
        pins.complete(Result.success(mapOf(WooPosLocalRole.ADMIN to mock(), WooPosLocalRole.CASHIER to mock())))

        // THEN
        assertThat(properties.await()).containsExactlyInAnyOrderEntriesOf(mapOf("device_security_active" to false))
    }

    @Test
    fun `given a credential read in progress, when logout retires the session, then all Roles snapshots are omitted`() = runTest {
        // GIVEN
        val pins = CompletableDeferred<Result<Map<WooPosLocalRole, WooPosPINHash>>>()
        whenever(store.getPINs(SITE_ID)).doSuspendableAnswer { pins.await() }
        whenever(appPinning.isActive()).thenReturn(false)
        val properties = async(start = CoroutineStart.UNDISPATCHED) { analytics.loadedProperties() }

        // WHEN
        logoutVersion.value++
        pins.complete(Result.success(mapOf(WooPosLocalRole.ADMIN to mock(), WooPosLocalRole.CASHIER to mock())))

        // THEN
        assertThat(properties.await()).isEmpty()
    }

    @Test
    fun `given logout retired the tracker, when tracking and loading, then no event or Roles data is read`() = runTest {
        // GIVEN
        logoutVersion.value++

        // WHEN
        analytics.track(Event.Locked(LockReason.ENTRY))
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).isEmpty()
        verifyNoInteractions(tracker, store, appPinning)
    }

    @Test
    fun `given known and unknown OS readings, when the known state changes, then only transitions are tracked`() = runTest {
        // GIVEN
        whenever(appPinning.isActive()).thenReturn(null, false, false, null, false, true, true, false)

        // WHEN
        repeat(8) { analytics.refreshDeviceSecurityState() }

        // THEN
        verify(tracker).enqueue(Event.DeviceSecurityStateChanged(true))
        verify(tracker).enqueue(Event.DeviceSecurityStateChanged(false))
        verifyNoMoreInteractions(tracker)
    }

    @Test
    fun `given a credential read in progress, when the session retires, then all Roles fields are omitted`() = runTest {
        // GIVEN
        val pins = CompletableDeferred<Result<Map<WooPosLocalRole, WooPosPINHash>>>()
        whenever(store.getPINs(SITE_ID)).doSuspendableAnswer { pins.await() }
        whenever(appPinning.isActive()).thenReturn(false)
        val properties = async(start = CoroutineStart.UNDISPATCHED) { analytics.loadedProperties() }

        // WHEN
        whenever(accessSession.rolesEnabled).thenReturn(false)
        pins.complete(Result.success(emptyMap()))

        // THEN
        assertThat(properties.await()).isEmpty()
    }

    @Test
    fun `given pinning changes before catalog completion, when loading finishes, then its initial snapshot is retained`() = runTest {
        // GIVEN
        whenever(appPinning.isActive()).thenReturn(false, true)
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.success(emptyMap()))
        analytics.refreshDeviceSecurityState()

        // WHEN
        analytics.refreshDeviceSecurityState()
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).containsEntry("device_security_active", false)
        verify(tracker).enqueue(Event.DeviceSecurityStateChanged(true))
        verifyNoMoreInteractions(tracker)
    }

    @Test
    fun `given the first OS reading is unknown, when a known state arrives, then loaded keeps the unknown initial snapshot`() = runTest {
        // GIVEN
        whenever(appPinning.isActive()).thenReturn(null, true)
        whenever(store.getPINs(SITE_ID)).thenReturn(Result.success(emptyMap()))
        analytics.refreshDeviceSecurityState()

        // WHEN
        analytics.refreshDeviceSecurityState()
        val properties = analytics.loadedProperties()

        // THEN
        assertThat(properties).doesNotContainKey("device_security_active")
        verifyNoInteractions(tracker)
    }

    @Test
    fun `given the sink rejects an event, when tracking, then the security caller can continue`() {
        // GIVEN
        val event = Event.Locked(LockReason.MANUAL)
        doThrow(IllegalStateException()).whenever(tracker).enqueue(event)

        // WHEN
        analytics.track(event)

        // THEN
        verify(tracker).enqueue(event)
    }

    private companion object {
        const val SITE_ID = 1
    }
}
