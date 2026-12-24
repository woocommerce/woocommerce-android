package com.woocommerce.android.ui.woopos.cardreader.remote

import app.cash.turbine.test
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderDiscoveryEvents
import com.woocommerce.android.cardreader.connection.CardReaderTypesToDiscover
import com.woocommerce.android.cardreader.connection.CardReaderTypesToDiscover.SpecificReaders.ExternalReaders
import com.woocommerce.android.cardreader.connection.ReaderType.ExternalReader.Chipper2X
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.util.pairingIdentity
import com.woocommerce.android.util.siteIdHash
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.net.InetAddress

@ExperimentalCoroutinesApi
class WooPosUnifiedDiscoveryStreamTest {
    private val cardReaderManager: CardReaderManager = mock()
    private val remoteDiscovery: WooPosRemoteReaderDiscovery = mock()
    private val simulatedRemoteDiscovery: WooPosSimulatedRemoteReaderDiscovery = mock()
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { siteId = TABLET_SITE_ID })
    }
    private val logger: WooPosLogWrapper = mock()

    private val types: CardReaderTypesToDiscover = ExternalReaders(listOf(Chipper2X))

    @Test
    fun `when bluetooth and nsd emit, then both readers surface in the snapshot`() = runTest {
        // GIVEN
        val bluetoothReader: CardReader = mock { on { id }.thenReturn("chipper-1") }
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(
                CardReaderDiscoveryEvents.Started,
                CardReaderDiscoveryEvents.ReadersFound(listOf(bluetoothReader)),
            )
        )
        val phone = phone(name = "Pixel 7")
        whenever(remoteDiscovery.discover()).thenReturn(flowOf(WooPosPhoneDiscoveryEvent.Added(phone)))
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val btOnly = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(btOnly.readers).containsExactly(WooPosDiscoveredReader.Bluetooth(bluetoothReader))
            val combined = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(combined.readers).containsExactly(
                WooPosDiscoveredReader.Bluetooth(bluetoothReader),
                phone,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given bluetooth is excluded, when discovering, then phones surface without bluetooth discovery`() = runTest {
        // GIVEN
        val phone = phone(name = "Pixel 7")
        whenever(remoteDiscovery.discover()).thenReturn(flowOf(WooPosPhoneDiscoveryEvent.Added(phone)))
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.WifiLan),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val found = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(found.readers).containsExactly(phone)
            cancelAndIgnoreRemainingEvents()
        }
        verify(cardReaderManager, never()).discoverReaders(any(), any())
    }

    @Test
    fun `given bluetooth discovery throws before returning a flow, when discovering, then phones still surface`() = runTest {
        // GIVEN
        whenever(cardReaderManager.discoverReaders(false, types))
            .thenThrow(IllegalStateException("Terminal not initialized"))
        val phone = phone(name = "Pixel 7")
        whenever(remoteDiscovery.discover()).thenReturn(flowOf(WooPosPhoneDiscoveryEvent.Added(phone)))
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        ).test {
            val found = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(found.readers).containsExactly(phone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `when nsd reports a phone lost, then the phone is removed from the snapshot`() = runTest {
        // GIVEN
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(CardReaderDiscoveryEvents.Started)
        )
        val phone = phone(name = "Pixel 7")
        whenever(remoteDiscovery.discover()).thenReturn(
            flowOf(
                WooPosPhoneDiscoveryEvent.Added(phone),
                WooPosPhoneDiscoveryEvent.Removed(phone.serviceName),
            )
        )
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val withPhone = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(withPhone.readers).containsExactly(phone)
            val withoutPhone = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(withoutPhone.readers).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given phone whose display name differs from service name, when removed by service name, then phone is dropped`() =
        runTest {
            // GIVEN
            whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
                flowOf(CardReaderDiscoveryEvents.Started)
            )
            val phone = phone(name = "Pixel 8", serviceName = "woopos-remote-a3f4")
            whenever(remoteDiscovery.discover()).thenReturn(
                flowOf(
                    WooPosPhoneDiscoveryEvent.Added(phone),
                    WooPosPhoneDiscoveryEvent.Removed("woopos-remote-a3f4"),
                )
            )
            val sut = WooPosUnifiedDiscoveryStream(
                cardReaderManager,
                remoteDiscovery,
                simulatedRemoteDiscovery,
                selectedSite,
                logger,
            )

            // WHEN / THEN
            sut.discover(
                isSimulated = false,
                cardReaderTypesToDiscover = types,
                transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
            ).test {
                assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
                val withPhone = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
                assertThat(withPhone.readers).containsExactly(phone)
                val withoutPhone = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
                assertThat(withoutPhone.readers).isEmpty()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `given phone advertises different site hash, when discovered, then phone is not surfaced`() = runTest {
        // GIVEN
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(CardReaderDiscoveryEvents.Started)
        )
        val mismatchedPhone = phone(name = "Pixel 7", siteHash = siteIdHash(OTHER_SITE_ID))
        whenever(remoteDiscovery.discover()).thenReturn(
            flowOf(WooPosPhoneDiscoveryEvent.Added(mismatchedPhone))
        )
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            awaitComplete()
        }
    }

    @Test
    fun `given tablet has no blog id and phone has same store url, when discovered, then phone is surfaced`() = runTest {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { url = STORE_URL })
        val wpComIdentity = requireNotNull(
            SiteModel().apply {
                siteId = TABLET_SITE_ID
                url = STORE_URL
            }.pairingIdentity()
        )
        val matchingPhone = phone(
            name = "Pixel 7",
            siteHash = wpComIdentity.siteHash,
            siteUrlHash = wpComIdentity.siteUrlHash,
        )

        // WHEN / THEN
        discoverPhone(matchingPhone).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val found = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(found.readers).containsExactly(matchingPhone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given tablet has no blog id and older phone advertises id zero hash, when discovered, then phone is not surfaced`() =
        runTest {
            // GIVEN
            whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { url = STORE_URL })
            val olderPhone = phone(name = "Pixel 7", siteHash = siteIdHash(0L))

            // WHEN / THEN
            discoverPhone(olderPhone).test {
                assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
                awaitComplete()
            }
        }

    @Test
    fun `given phone advertises matching site hash, when discovered, then phone is surfaced`() = runTest {
        // GIVEN
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(CardReaderDiscoveryEvents.Started)
        )
        val matchingPhone = phone(name = "Pixel 7", siteHash = siteIdHash(TABLET_SITE_ID))
        whenever(remoteDiscovery.discover()).thenReturn(
            flowOf(WooPosPhoneDiscoveryEvent.Added(matchingPhone))
        )
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val found = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(found.readers).containsExactly(matchingPhone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given phone re-advertises after a session restart, when discovered, then only the new address is surfaced`() =
        runTest {
            // GIVEN
            whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
                flowOf(CardReaderDiscoveryEvents.Started)
            )
            val previousSession = phone(
                name = "Pixel 7",
                serviceName = "woopos-remote-2416",
                fingerprintBase64 = "AB4F",
                deviceId = "device-1",
                port = 35579,
            )
            val newSession = phone(
                name = "Pixel 7",
                serviceName = "woopos-remote-9c31",
                fingerprintBase64 = "CD8E",
                deviceId = "device-1",
                port = 35401,
                host = InetAddress.getByName("192.168.31.235"),
            )
            whenever(remoteDiscovery.discover()).thenReturn(
                flowOf(
                    WooPosPhoneDiscoveryEvent.Added(previousSession),
                    WooPosPhoneDiscoveryEvent.Added(newSession),
                )
            )
            val sut = WooPosUnifiedDiscoveryStream(
                cardReaderManager,
                remoteDiscovery,
                simulatedRemoteDiscovery,
                selectedSite,
                logger,
            )

            // WHEN / THEN
            sut.discover(
                isSimulated = false,
                cardReaderTypesToDiscover = types,
                transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
            ).test {
                assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
                assertThat((awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound).readers)
                    .containsExactly(previousSession)
                assertThat((awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound).readers)
                    .containsExactly(newSession)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `given phone restarts with the same fingerprint, when the old service is lost, then the phone stays`() =
        runTest {
            // GIVEN
            whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
                flowOf(CardReaderDiscoveryEvents.Started)
            )
            val previousSession = phone(name = "Pixel 7", serviceName = "woopos-remote-2416", port = 35579)
            val newSession = phone(name = "Pixel 7", serviceName = "woopos-remote-9c31", port = 35401)
            val anotherPhone = phone(name = "Pixel 8", fingerprintBase64 = "CD8E")
            whenever(remoteDiscovery.discover()).thenReturn(
                flowOf(
                    WooPosPhoneDiscoveryEvent.Added(previousSession),
                    WooPosPhoneDiscoveryEvent.Added(newSession),
                    WooPosPhoneDiscoveryEvent.Removed(previousSession.serviceName),
                    WooPosPhoneDiscoveryEvent.Added(anotherPhone),
                )
            )
            val sut = WooPosUnifiedDiscoveryStream(
                cardReaderManager,
                remoteDiscovery,
                simulatedRemoteDiscovery,
                selectedSite,
                logger,
            )

            // WHEN
            val events = sut.discover(
                isSimulated = false,
                cardReaderTypesToDiscover = types,
                transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
            ).toList()

            // THEN
            assertThat((events.last() as WooPosUnifiedDiscoveryEvent.ReadersFound).readers)
                .containsExactly(newSession, anotherPhone)
        }

    @Test
    fun `given a phone is listed, when a bluetooth reader appears and the phone returns, then the phone stays first`() =
        runTest {
            // GIVEN
            val phone = phone(name = "Pixel 7")
            val returned = phone.copy(serviceName = "woopos-remote-9c31", fingerprintBase64 = "CD8E")
            val bluetoothReader = mock<CardReader> { on { id }.thenReturn("CHB20") }
            val bluetoothEvents = MutableSharedFlow<CardReaderDiscoveryEvents>()
            val phoneEvents = MutableSharedFlow<WooPosPhoneDiscoveryEvent>()
            whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(bluetoothEvents)
            whenever(remoteDiscovery.discover()).thenReturn(phoneEvents)
            val sut = WooPosUnifiedDiscoveryStream(
                cardReaderManager,
                remoteDiscovery,
                simulatedRemoteDiscovery,
                selectedSite,
                logger,
            )

            sut.discover(
                isSimulated = false,
                cardReaderTypesToDiscover = types,
                transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
            ).test {
                runCurrent()
                phoneEvents.emit(WooPosPhoneDiscoveryEvent.Added(phone))
                awaitItem()

                // WHEN
                bluetoothEvents.emit(CardReaderDiscoveryEvents.ReadersFound(listOf(bluetoothReader)))
                val withBluetooth = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
                phoneEvents.emit(WooPosPhoneDiscoveryEvent.Added(returned))
                val withReturnedPhone = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound

                // THEN
                val bluetooth = WooPosDiscoveredReader.Bluetooth(bluetoothReader)
                assertThat(withBluetooth.readers).containsExactly(phone, bluetooth)
                assertThat(withReturnedPhone.readers).containsExactly(returned, bluetooth)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `given phones are excluded, when discovering, then only bluetooth readers surface`() = runTest {
        // GIVEN
        val bluetoothReader: CardReader = mock { on { id }.thenReturn("chipper-1") }
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(
                CardReaderDiscoveryEvents.Started,
                CardReaderDiscoveryEvents.ReadersFound(listOf(bluetoothReader)),
            )
        )
        val sut = WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        )

        // WHEN / THEN
        sut.discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth),
        ).test {
            assertThat(awaitItem()).isEqualTo(WooPosUnifiedDiscoveryEvent.Started)
            val found = awaitItem() as WooPosUnifiedDiscoveryEvent.ReadersFound
            assertThat(found.readers).containsExactly(WooPosDiscoveredReader.Bluetooth(bluetoothReader))
            cancelAndIgnoreRemainingEvents()
        }
        verify(remoteDiscovery, never()).discover()
    }

    private fun discoverPhone(phone: WooPosDiscoveredReader.Phone): Flow<WooPosUnifiedDiscoveryEvent> {
        whenever(cardReaderManager.discoverReaders(false, types)).thenReturn(
            flowOf(CardReaderDiscoveryEvents.Started)
        )
        whenever(remoteDiscovery.discover()).thenReturn(flowOf(WooPosPhoneDiscoveryEvent.Added(phone)))
        return WooPosUnifiedDiscoveryStream(
            cardReaderManager,
            remoteDiscovery,
            simulatedRemoteDiscovery,
            selectedSite,
            logger,
        ).discover(
            isSimulated = false,
            cardReaderTypesToDiscover = types,
            transports = setOf(WooPosDiscoveryTransport.Bluetooth, WooPosDiscoveryTransport.WifiLan),
        )
    }

    private fun phone(
        name: String,
        siteHash: String = siteIdHash(TABLET_SITE_ID),
        siteUrlHash: String? = null,
        serviceName: String = "woopos-remote-${name.hashCode().toString(16)}",
        fingerprintBase64: String = "AB4F",
        deviceId: String = "device-${name.hashCode().toString(16)}",
        port: Int = 9000,
        host: InetAddress = InetAddress.getLoopbackAddress(),
    ) = WooPosDiscoveredReader.Phone(
        serviceName = serviceName,
        deviceId = deviceId,
        name = name,
        host = host,
        port = port,
        fingerprintBase64 = fingerprintBase64,
        siteHash = siteHash,
        siteUrlHash = siteUrlHash,
    )

    private companion object {
        const val TABLET_SITE_ID = 123L
        const val OTHER_SITE_ID = 456L
        const val STORE_URL = "https://store.example.com"
    }
}
