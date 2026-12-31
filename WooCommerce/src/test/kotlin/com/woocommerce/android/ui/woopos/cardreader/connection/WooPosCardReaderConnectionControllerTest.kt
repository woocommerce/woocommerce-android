package com.woocommerce.android.ui.woopos.cardreader.connection

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.event.SoftwareUpdateStatus
import com.woocommerce.android.ui.payments.cardreader.connect.CardReaderLocationRepository
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.prefs.developer.DeveloperOptionsRepository
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveryTransport
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderSession
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosUnifiedDiscoveryEvent
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosUnifiedDiscoveryStream
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.util.LocationUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.InetAddress

@ExperimentalCoroutinesApi
class WooPosCardReaderConnectionControllerTest {

    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val cardReaderManager: CardReaderManager = mock()
    private val locationRepository: CardReaderLocationRepository = mock()
    private val cardReaderOnboardingChecker: CardReaderOnboardingChecker = mock()
    private val developerOptionsRepository: DeveloperOptionsRepository = mock()
    private val context: Context = mock()
    private val locationUtils: LocationUtils = mock()
    private val logger: WooPosLogWrapper = mock()
    private val appPrefsWrapper: AppPrefsWrapper = mock()
    private val tracker: PaymentsFlowTracker = mock()
    private val cardReaderTrackingInfoKeeper: CardReaderTrackingInfoKeeper = mock()
    private val onboardingErrorMapper: WooPosOnboardingErrorMapper = mock()
    private val unifiedDiscoveryStream: WooPosUnifiedDiscoveryStream = mock()
    private val remoteReaderSession: WooPosRemoteReaderSession = mock()
    private val wooPosAnalyticsTracker: WooPosAnalyticsTracker = mock()

    private fun createController(scope: TestScope) = WooPosCardReaderConnectionController(
        cardReaderManager = cardReaderManager,
        locationRepository = locationRepository,
        cardReaderOnboardingChecker = cardReaderOnboardingChecker,
        developerOptionsRepository = developerOptionsRepository,
        dispatchers = coroutineTestRule.testDispatchers,
        scope = scope,
        context = context,
        locationUtils = locationUtils,
        logger = logger,
        appPrefsWrapper = appPrefsWrapper,
        tracker = tracker,
        cardReaderTrackingInfoKeeper = cardReaderTrackingInfoKeeper,
        onboardingErrorMapper = onboardingErrorMapper,
        unifiedDiscoveryStream = unifiedDiscoveryStream,
        remoteReaderSession = remoteReaderSession,
        wooPosAnalyticsTracker = wooPosAnalyticsTracker,
    )

    @Test
    fun `given scanning state, when explainer is shown, then explainer shown event tracked`() = runTest {
        // GIVEN
        val controller = createController(this)

        // WHEN
        controller.showRemoteTapToPayExplainer()
        advanceUntilIdle()

        // THEN
        verify(wooPosAnalyticsTracker).track(eq(WooPosAnalyticsEvent.Event.RemoteTapToPayExplainerShown))
    }

    @Test
    fun `given a connected reader, when disconnecting, then transport, model and battery are cleared`() = runTest {
        // GIVEN
        whenever(cardReaderManager.disconnectReader()).thenReturn(true)
        val controller = createController(this)

        // WHEN
        controller.disconnect()
        advanceUntilIdle()

        // THEN
        verify(cardReaderTrackingInfoKeeper).setTransport(null)
        verify(cardReaderTrackingInfoKeeper).setCardReaderModel(null)
        verify(cardReaderTrackingInfoKeeper).setCardReaderBatteryLevel(null)
    }

    @Test
    fun `given a connected reader, when disconnecting, then tap is tracked before reader info is cleared`() = runTest {
        // GIVEN
        whenever(cardReaderManager.disconnectReader()).thenReturn(true)
        val controller = createController(this)

        // WHEN
        controller.disconnect()
        advanceUntilIdle()

        // THEN
        inOrder(tracker, cardReaderTrackingInfoKeeper) {
            verify(tracker).trackDisconnectTapped()
            verify(cardReaderTrackingInfoKeeper).setCardReaderModel(null)
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `given bluetooth requirement shown and unchanged, when rechecking permissions, then discovery is not restarted`() =
        runTest {
            mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
                // GIVEN
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
                whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
                whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
                val controller = createController(this)
                controller.onBluetoothEnabled()
                advanceUntilIdle()

                // WHEN
                controller.recheckPermissions()
                advanceUntilIdle()

                // THEN
                assertThat(controller.state.value)
                    .isInstanceOf(WooPosCardReaderConnectionState.BluetoothDisabled::class.java)
                verify(unifiedDiscoveryStream, times(1)).discover(any(), any(), any())
            }
        }

    @Suppress("DEPRECATION")
    @Test
    fun `given bluetooth requirement shown and changed, when rechecking permissions, then discovery is restarted`() =
        runTest {
            mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
                // GIVEN
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
                whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
                whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
                val controller = createController(this)
                controller.onBluetoothEnabled()
                advanceUntilIdle()
                val enabledAdapter: BluetoothAdapter = mock { on { isEnabled } doReturn true }
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }
                    .thenReturn(enabledAdapter)

                mockStatic(ContextCompat::class.java).use { contextCompat ->
                    contextCompat.`when`<Int> { ContextCompat.checkSelfPermission(any(), any()) }
                        .thenReturn(PackageManager.PERMISSION_GRANTED)

                    // WHEN
                    controller.recheckPermissions()
                    advanceUntilIdle()
                }

                // THEN
                assertThat(controller.state.value)
                    .isInstanceOf(WooPosCardReaderConnectionState.LocationDisabled::class.java)
                verify(unifiedDiscoveryStream, times(2)).discover(any(), any(), any())
            }
        }

    @Suppress("DEPRECATION")
    @Test
    fun `given bluetooth is off, when discovery starts, then only wifi lan transport is used`() = runTest {
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            // GIVEN
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
            val controller = createController(this)

            // WHEN
            controller.onBluetoothEnabled()
            advanceUntilIdle()

            // THEN
            verify(unifiedDiscoveryStream).discover(any(), any(), eq(setOf(WooPosDiscoveryTransport.WifiLan)))
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `given explainer shown, when local network permission granted, then discovery is restarted`() = runTest {
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            // GIVEN
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
            val controller = createController(this)
            controller.showRemoteTapToPayExplainer()
            advanceUntilIdle()

            // WHEN
            controller.onLocalNetworkPermissionResult(granted = true, shouldShowRationale = false)
            advanceUntilIdle()

            // THEN
            assertThat(controller.state.value)
                .isNotInstanceOf(WooPosCardReaderConnectionState.RemoteTapToPayExplainer::class.java)
            verify(unifiedDiscoveryStream).discover(any(), any(), any())
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `given scanning, when local network permission granted, then discovery is restarted with wifi lan`() = runTest {
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            // GIVEN
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
            whenever(appPrefsWrapper.getLastConnectedPhoneDeviceId()).thenReturn("phone-device-id")
            val controller = createController(this)
            controller.onBluetoothEnabled()
            advanceUntilIdle()

            // WHEN
            controller.onLocalNetworkPermissionResult(granted = true, shouldShowRationale = false)
            advanceUntilIdle()

            // THEN
            assertThat(controller.state.value).isEqualTo(WooPosCardReaderConnectionState.Scanning)
            verify(unifiedDiscoveryStream, times(2))
                .discover(any(), any(), eq(setOf(WooPosDiscoveryTransport.WifiLan)))
        }
    }

    @Test
    fun `given the last phone has the same fingerprint, when it is found, then it connects automatically`() = runTest {
        // GIVEN
        val knownPhone = phone(deviceId = "device-1", port = 35579)
        givenLastConnectedPhone(knownPhone)
        whenever(remoteReaderSession.connect(any()))
            .thenReturn(WooPosRemoteReaderSession.State.Connected(knownPhone, "serial"))

        // WHEN
        val controller = discoverPhones(listOf(knownPhone))

        // THEN
        verify(remoteReaderSession).connect(knownPhone)
        assertThat(controller.state.value).isInstanceOf(WooPosCardReaderConnectionState.Connected::class.java)
    }

    @Test
    fun `given the last phone has another fingerprint, when it is found, then the merchant has to connect it`() =
        runTest {
            // GIVEN
            givenLastConnectedPhone(phone(deviceId = "device-1", port = 35579))
            val changedPhone = phone(deviceId = "device-1", port = 35579, fingerprintBase64 = "CD8E")

            // WHEN
            val controller = discoverPhones(listOf(changedPhone))

            // THEN
            verify(remoteReaderSession, never()).connect(any())
            assertThat(controller.state.value).isInstanceOf(WooPosCardReaderConnectionState.ReaderFound::class.java)
        }

    @Test
    fun `given the phone fingerprint changed after a failure, when retrying, then the merchant has to connect it`() =
        runTest {
            // GIVEN
            val knownPhone = phone(deviceId = "device-1", port = 35579)
            val changedPhone = phone(deviceId = "device-1", port = 35579, fingerprintBase64 = "CD8E")
            givenLastConnectedPhone(knownPhone)
            whenever(remoteReaderSession.connect(any())).thenReturn(aFailedConnection())
            val controller = discoverPhones(listOf(knownPhone), listOf(changedPhone))

            // WHEN
            (controller.state.value as WooPosCardReaderConnectionState.ConnectingFailed).onRetryClicked()
            advanceUntilIdle()

            // THEN
            verify(remoteReaderSession, never()).connect(changedPhone)
            assertThat(controller.state.value).isInstanceOf(WooPosCardReaderConnectionState.ReaderFound::class.java)
        }

    private fun givenLastConnectedPhone(phone: WooPosDiscoveredReader.Phone) {
        whenever(appPrefsWrapper.getLastConnectedPhoneDeviceId()).thenReturn(phone.deviceId)
        whenever(appPrefsWrapper.getLastConnectedPhoneFingerprint()).thenReturn(phone.fingerprintBase64)
    }

    @Suppress("DEPRECATION")
    private fun TestScope.discoverPhones(
        vararg snapshots: List<WooPosDiscoveredReader.Phone>,
    ): WooPosCardReaderConnectionController =
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            whenever(unifiedDiscoveryStream.discover(any(), any(), any()))
                .thenReturn(snapshots.map { WooPosUnifiedDiscoveryEvent.ReadersFound(it) }.asFlow())
            createController(this).also {
                it.onBluetoothEnabled()
                advanceUntilIdle()
            }
        }

    private fun aFailedConnection() = WooPosRemoteReaderSession.State.Failed(
        message = "failed",
        reason = WooPosRemoteReaderSession.State.Failed.Reason.CONNECT_REJECTED,
        errorDescription = "failed",
    )

    @Test
    fun `given the phone was re-advertised on a new port, when refreshing its address, then the new entry is used`() {
        // GIVEN
        val previousSession = phone(deviceId = "device-1", port = 35579)
        val newSession = phone(deviceId = "device-1", port = 35401, fingerprintBase64 = "CD8E")

        // WHEN
        val refreshed = listOf(newSession).refreshAddressOf(previousSession)

        // THEN
        assertThat(refreshed).isEqualTo(newSession)
    }

    @Test
    fun `given the phone has not been re-advertised, when refreshing its address, then the known entry is kept`() {
        // GIVEN
        val knownPhone = phone(deviceId = "device-1", port = 35579)
        val anotherPhone = phone(deviceId = "device-2", port = 40100)

        // WHEN
        val refreshed = listOf(anotherPhone).refreshAddressOf(knownPhone)

        // THEN
        assertThat(refreshed).isEqualTo(knownPhone)
    }

    @Test
    fun `given an optional update, when cancel is clicked, then the firmware update is cancelled`() = runTest {
        // GIVEN
        whenever(cardReaderManager.softwareUpdateStatus)
            .thenReturn(flowOf(SoftwareUpdateStatus.Installing(progress = 0.3f)))
        val controller = createController(this)
        controller.startUpdateFlow()
        advanceUntilIdle()

        // WHEN
        (controller.state.value as WooPosCardReaderConnectionState.UpdateAvailable).onCancelClicked()

        // THEN
        verify(cardReaderManager).cancelOngoingFirmwareUpdate()
    }

    @Suppress("DEPRECATION")
    @Test
    fun `given a reader update is installing, when discovery finds a reader, then the update stays on screen`() =
        runTest {
            mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
                // GIVEN
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
                whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
                whenever(cardReaderManager.softwareUpdateStatus)
                    .thenReturn(flowOf(SoftwareUpdateStatus.Installing(progress = 0.3f)))
                val discoveryEvents = MutableSharedFlow<WooPosUnifiedDiscoveryEvent>()
                whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(discoveryEvents)
                val controller = createController(this)
                controller.onBluetoothEnabled()
                advanceUntilIdle()
                controller.startUpdateFlow()
                advanceUntilIdle()

                // WHEN
                discoveryEvents.emit(
                    WooPosUnifiedDiscoveryEvent.ReadersFound(listOf(phone(deviceId = "phone", port = 1)))
                )
                advanceUntilIdle()

                // THEN
                assertThat(controller.state.value)
                    .isInstanceOf(WooPosCardReaderConnectionState.UpdateAvailable::class.java)
                controller.cancel()
            }
        }

    @Suppress("DEPRECATION")
    @Test
    fun `given a phone is listed, when a bluetooth reader is found, then it is added below the phone`() = runTest {
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            // GIVEN
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
            val discoveryEvents = MutableSharedFlow<WooPosUnifiedDiscoveryEvent>()
            whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(discoveryEvents)
            val bluetoothReader = mock<CardReader> { on { id }.thenReturn("CHB20") }
            val controller = createController(this)
            controller.onBluetoothEnabled()
            advanceUntilIdle()

            // WHEN
            discoveryEvents.emit(
                WooPosUnifiedDiscoveryEvent.ReadersFound(
                    listOf(phone(deviceId = "phone", port = 1), WooPosDiscoveredReader.Bluetooth(bluetoothReader))
                )
            )
            advanceUntilIdle()

            // THEN
            val state = controller.state.value as WooPosCardReaderConnectionState.MultipleReadersFound
            assertThat(state.readers.map { it.name }).containsExactly("Pixel 7", "CHB20")
            controller.cancel()
        }
    }

    @Test
    fun `given optional update started, when installing progress arrives, then the update stays optional`() = runTest {
        // GIVEN
        whenever(cardReaderManager.softwareUpdateStatus)
            .thenReturn(flowOf(SoftwareUpdateStatus.Installing(progress = 0.3f)))
        val controller = createController(this)

        // WHEN
        controller.startUpdateFlow()
        advanceUntilIdle()

        // THEN
        assertThat(controller.state.value).isInstanceOf(WooPosCardReaderConnectionState.UpdateAvailable::class.java)
        assertThat((controller.state.value as WooPosCardReaderConnectionState.UpdateAvailable).progress).isEqualTo(0.3f)
    }

    private fun phone(
        deviceId: String,
        port: Int,
        fingerprintBase64: String = "AB4F",
    ) = WooPosDiscoveredReader.Phone(
        serviceName = "woopos-remote-$fingerprintBase64",
        deviceId = deviceId,
        name = "Pixel 7",
        host = InetAddress.getLoopbackAddress(),
        port = port,
        fingerprintBase64 = fingerprintBase64,
        siteHash = "site-hash",
        siteUrlHash = null,
    )

    @Suppress("DEPRECATION")
    @Test
    fun `given a connected reader, when cancelling, then the connected state is kept`() = runTest {
        mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
            // GIVEN
            bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
            givenConnectedReader()
            val controller = createController(this)
            controller.onOnboardingCompleted()
            advanceUntilIdle()

            // WHEN
            controller.cancel()
            advanceUntilIdle()

            // THEN
            assertThat(controller.state.value).isInstanceOf(WooPosCardReaderConnectionState.Connected::class.java)
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `given a connected reader, when cancelling twice, then the remote reader session is not disconnected`() =
        runTest {
            mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
                // GIVEN
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
                givenConnectedReader()
                val controller = createController(this)
                controller.onOnboardingCompleted()
                advanceUntilIdle()

                // WHEN
                controller.cancel()
                controller.cancel()
                advanceUntilIdle()

                // THEN
                verify(remoteReaderSession, never()).disconnect()
            }
        }

    @Suppress("DEPRECATION")
    @Test
    fun `given a cancelled connection flow, when the dialog is closed, then the scanning state is entered`() =
        runTest {
            mockStatic(BluetoothAdapter::class.java).use { bluetoothAdapter ->
                // GIVEN
                bluetoothAdapter.`when`<BluetoothAdapter?> { BluetoothAdapter.getDefaultAdapter() }.thenReturn(null)
                givenConnectedReader()
                val controller = createController(this)
                controller.onOnboardingCompleted()
                advanceUntilIdle()
                controller.cancel()
                advanceUntilIdle()

                // WHEN
                controller.onDialogClosed()

                // THEN
                assertThat(controller.state.value).isEqualTo(WooPosCardReaderConnectionState.Scanning)
            }
        }

    private fun givenConnectedReader() {
        val cardReader: CardReader = mock {
            on { id } doReturn "reader-id"
        }
        whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(CardReaderStatus.Connected(cardReader)))
        whenever(cardReaderManager.softwareUpdateStatus).thenReturn(emptyFlow())
        whenever(unifiedDiscoveryStream.discover(any(), any(), any())).thenReturn(emptyFlow())
    }
}
