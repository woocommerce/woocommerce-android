package com.woocommerce.android.ui.woopos.cardreader

import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderDiscoveryEvents
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.ui.payments.cardreader.connect.CardReaderLocationRepository
import com.woocommerce.android.ui.payments.cardreader.connect.CardReaderLocationRepository.LocationIdFetchingResult
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingState
import com.woocommerce.android.ui.payments.cardreader.onboarding.PluginType
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.prefs.developer.DeveloperOptionsRepository
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosBuiltInReaderConnectorTest {
    @get:Rule
    val coroutinesTestRule = WooPosCoroutineTestRule()

    private val locationRepository: CardReaderLocationRepository = mock()
    private val onboardingChecker: CardReaderOnboardingChecker = mock()
    private val developerOptionsRepository: DeveloperOptionsRepository = mock {
        on { isSimulatedCardReaderEnabled() } doReturn false
    }
    private val trackingInfoKeeper: CardReaderTrackingInfoKeeper = mock()
    private val logger: WooPosLogWrapper = mock()
    private val readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
    private val cardReaderManager: CardReaderManager = mock {
        on { this.readerStatus } doReturn readerStatus
    }
    private val resourceProvider: ResourceProvider = mock {
        on { isDarkMode() } doReturn false
    }
    private val fineLocationPermissionCheck: WooPosFineLocationPermissionCheck = mock {
        on { isGranted() } doReturn true
    }

    private val sut = WooPosBuiltInReaderConnector(
        cardReaderManager,
        locationRepository,
        onboardingChecker,
        developerOptionsRepository,
        resourceProvider,
        fineLocationPermissionCheck,
        logger,
        trackingInfoKeeper,
        CoroutineScope(coroutinesTestRule.testDispatcher),
    )

    @Before
    fun setUp() {
        runBlocking {
            whenever(onboardingChecker.getOnboardingState()).thenReturn(
                CardReaderOnboardingState.OnboardingCompleted(
                    preferredPlugin = PluginType.WOOCOMMERCE_PAYMENTS,
                    version = null,
                    countryCode = "US",
                )
            )
        }
    }

    @Test
    fun `given reader connected, when disconnectInBackground, then reader is disconnected`() = runTest {
        readerStatus.value = CardReaderStatus.Connected(mock { on { type } doReturn "TAP_TO_PAY_DEVICE" })

        sut.disconnectInBackground()

        verify(cardReaderManager).disconnectReader()
    }

    @Test
    fun `given external reader connected, when disconnectInBackground, then reader stays connected`() = runTest {
        readerStatus.value = CardReaderStatus.Connected(mock { on { type } doReturn "STRIPE_M2" })

        sut.disconnectInBackground()

        verify(cardReaderManager, never()).disconnectReader()
    }

    @Test
    fun `given no reader connected, when disconnectInBackground, then disconnect is not called`() = runTest {
        sut.disconnectInBackground()

        verify(cardReaderManager, never()).disconnectReader()
    }

    @Test
    fun `given built-in reader connected, when connect, then returns success without discovering`() = runTest {
        readerStatus.value = CardReaderStatus.Connected(mock { on { type } doReturn "TAP_TO_PAY_DEVICE" })

        val result = sut.connect()

        assertThat(result.isSuccess).isTrue()
        verify(cardReaderManager, never()).discoverReaders(any(), any())
        verify(trackingInfoKeeper).setCardReaderModel("TAP_TO_PAY_DEVICE")
        verify(trackingInfoKeeper).setTransport("built_in")
    }

    @Test
    fun `given bluetooth reader connected, when connect, then it is disconnected before built-in discovery`() = runTest {
        // GIVEN
        readerStatus.value = CardReaderStatus.Connected(mock { on { type } doReturn "STRIPE_M2" })
        val builtInReader: CardReader = mock { on { type } doReturn "TAP_TO_PAY_DEVICE" }
        whenever(locationRepository.getDefaultLocationId(any())).thenReturn(LocationIdFetchingResult.Success("loc"))
        whenever(cardReaderManager.disconnectReader()).then {
            readerStatus.value = CardReaderStatus.NotConnected()
            true
        }
        whenever(cardReaderManager.discoverReaders(any(), any()))
            .thenReturn(flowOf(CardReaderDiscoveryEvents.ReadersFound(listOf(builtInReader))))
        whenever(cardReaderManager.startConnectionToReader(builtInReader, "loc")).then {
            readerStatus.value = CardReaderStatus.Connected(builtInReader)
        }

        // WHEN
        val result = sut.connect()

        // THEN
        assertThat(result.isSuccess).isTrue()
        inOrder(cardReaderManager) {
            verify(cardReaderManager).disconnectReader()
            verify(cardReaderManager).discoverReaders(any(), any())
            verify(cardReaderManager).startConnectionToReader(builtInReader, "loc")
        }
    }

    @Test
    fun `given bluetooth reader and no location permission, when connect, then the reader stays connected`() = runTest {
        // GIVEN
        readerStatus.value = CardReaderStatus.Connected(mock { on { type } doReturn "STRIPE_M2" })
        whenever(fineLocationPermissionCheck.isGranted()).thenReturn(false)

        // WHEN
        val result = sut.connect()

        // THEN
        assertThat(result.isFailure).isTrue()
        verify(cardReaderManager, never()).disconnectReader()
    }

    @Test
    fun `given fine location permission denied, when connect, then returns failure with permission exception`() = runTest {
        whenever(fineLocationPermissionCheck.isGranted()).thenReturn(false)

        val result = sut.connect()

        assertThat(result.isFailure).isTrue()
        assertThat(result.exceptionOrNull()).isInstanceOf(MissingFineLocationPermissionException::class.java)
        verify(cardReaderManager, never()).discoverReaders(any(), any())
    }

    @Test
    fun `given location fetch fails, when connect, then returns failure`() = runTest {
        whenever(locationRepository.getDefaultLocationId(any()))
            .thenReturn(LocationIdFetchingResult.Error.MissingAddress("plugin"))

        val result = sut.connect()

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `given no built-in reader discovered, when connect, then returns failure`() = runTest {
        whenever(locationRepository.getDefaultLocationId(any()))
            .thenReturn(LocationIdFetchingResult.Success("loc"))
        whenever(cardReaderManager.discoverReaders(any(), any()))
            .thenReturn(flowOf(CardReaderDiscoveryEvents.Failed("nope")))

        val result = sut.connect()

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `given discovery emits empty reader list, when connect, then returns failure with no message`() = runTest {
        whenever(locationRepository.getDefaultLocationId(any()))
            .thenReturn(LocationIdFetchingResult.Success("loc"))
        whenever(cardReaderManager.discoverReaders(any(), any()))
            .thenReturn(flowOf(CardReaderDiscoveryEvents.ReadersFound(emptyList())))

        val result = sut.connect()

        assertThat(result.isFailure).isTrue()
        assertThat(result.exceptionOrNull()).isInstanceOf(BuiltInReaderDiscoveryFailedException::class.java)
        assertThat(result.exceptionOrNull()?.message).isNull()
    }

    @Test
    fun `given reader discovered and connection succeeds, when connect, then returns success`() = runTest {
        val discoveredReader: CardReader = mock {
            on { id } doReturn "tap-to-pay"
            on { type } doReturn "TAP_TO_PAY_DEVICE"
        }
        whenever(locationRepository.getDefaultLocationId(any()))
            .thenReturn(LocationIdFetchingResult.Success("loc"))
        whenever(cardReaderManager.discoverReaders(any(), any()))
            .thenReturn(flowOf(CardReaderDiscoveryEvents.ReadersFound(listOf(discoveredReader))))
        whenever(cardReaderManager.startConnectionToReader(discoveredReader, "loc")).then {
            readerStatus.value = CardReaderStatus.Connected(discoveredReader)
        }

        val result = sut.connect()

        assertThat(result.isSuccess).isTrue()
        verify(cardReaderManager).startConnectionToReader(discoveredReader, "loc")
        verify(trackingInfoKeeper).setCardReaderModel("TAP_TO_PAY_DEVICE")
        verify(trackingInfoKeeper).setTransport("built_in")
    }
}
