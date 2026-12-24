package com.woocommerce.android.ui.woopos.cardreader.remote

import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderDiscoveryEvents
import com.woocommerce.android.cardreader.connection.CardReaderTypesToDiscover
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.util.pairingIdentity
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.InetAddress
import javax.inject.Inject

sealed class WooPosDiscoveredReader {
    abstract val transport: WooPosDiscoveryTransport

    data class Bluetooth(val cardReader: CardReader) : WooPosDiscoveredReader() {
        override val transport = WooPosDiscoveryTransport.Bluetooth
    }

    data class Phone(
        val serviceName: String,
        val deviceId: String,
        val name: String,
        val host: InetAddress,
        val port: Int,
        val fingerprintBase64: String,
        val siteHash: String,
        val siteUrlHash: String?,
        val isSimulated: Boolean = false,
    ) : WooPosDiscoveredReader() {
        override val transport = WooPosDiscoveryTransport.WifiLan
    }
}

sealed interface WooPosDiscoveryTransport {
    data object Bluetooth : WooPosDiscoveryTransport
    data object WifiLan : WooPosDiscoveryTransport
}

sealed class WooPosUnifiedDiscoveryEvent {
    data object Started : WooPosUnifiedDiscoveryEvent()
    data class ReadersFound(val readers: List<WooPosDiscoveredReader>) : WooPosUnifiedDiscoveryEvent()
    data class Failed(val msg: String) : WooPosUnifiedDiscoveryEvent()
    data object Succeeded : WooPosUnifiedDiscoveryEvent()
}

class WooPosUnifiedDiscoveryStream @Inject constructor(
    private val cardReaderManager: CardReaderManager,
    private val remoteDiscovery: WooPosRemoteReaderDiscovery,
    private val simulatedRemoteDiscovery: WooPosSimulatedRemoteReaderDiscovery,
    private val selectedSite: SelectedSite,
    private val logger: WooPosLogWrapper,
) {
    fun discover(
        isSimulated: Boolean,
        cardReaderTypesToDiscover: CardReaderTypesToDiscover,
        transports: Set<WooPosDiscoveryTransport>,
    ): Flow<WooPosUnifiedDiscoveryEvent> = channelFlow {
        val mutex = Mutex()
        val state = DiscoveryState()

        if (WooPosDiscoveryTransport.Bluetooth in transports) {
            launch {
                // discoverReaders() throws before returning its flow when Terminal is not initialised.
                flow { emitAll(cardReaderManager.discoverReaders(isSimulated, cardReaderTypesToDiscover)) }
                    .catch { throwable -> logger.e("BT discovery failed, degrading to phone-only", throwable) }
                    .collect { event ->
                        when (event) {
                            is CardReaderDiscoveryEvents.Started -> send(WooPosUnifiedDiscoveryEvent.Started)
                            is CardReaderDiscoveryEvents.ReadersFound -> {
                                updateBluetoothAndSendSnapshot(mutex, state, event.list)
                            }
                            is CardReaderDiscoveryEvents.Failed ->
                                send(WooPosUnifiedDiscoveryEvent.Failed(event.msg))
                            is CardReaderDiscoveryEvents.FailedTapToPayDeviceUnsupported ->
                                send(WooPosUnifiedDiscoveryEvent.Failed(event.msg))
                            is CardReaderDiscoveryEvents.FailedTapToPayInsecureEnvironment ->
                                send(WooPosUnifiedDiscoveryEvent.Failed(event.msg))
                            is CardReaderDiscoveryEvents.Succeeded -> send(WooPosUnifiedDiscoveryEvent.Succeeded)
                        }
                    }
            }
        } else {
            send(WooPosUnifiedDiscoveryEvent.Started)
        }

        if (WooPosDiscoveryTransport.WifiLan in transports) {
            val phoneSource: WooPosPhoneDiscoverySource =
                if (isSimulated) simulatedRemoteDiscovery else remoteDiscovery
            launch {
                phoneSource.discover()
                    // NSD failures must not tear down BT discovery — degrade to BT-only.
                    .catch { throwable -> logger.e("NSD discovery failed, degrading to BT-only", throwable) }
                    .collect { event ->
                        when (event) {
                            is WooPosPhoneDiscoveryEvent.Added ->
                                addPhoneAndSendSnapshot(mutex, state, event.phone)
                            is WooPosPhoneDiscoveryEvent.Removed ->
                                removePhoneAndSendSnapshot(mutex, state, event.name)
                        }
                    }
            }
        }
    }

    private suspend fun ProducerScope<WooPosUnifiedDiscoveryEvent>.updateBluetoothAndSendSnapshot(
        mutex: Mutex,
        state: DiscoveryState,
        readers: List<CardReader>,
    ) {
        mutex.withLock {
            state.bluetoothReaders = readers
            send(WooPosUnifiedDiscoveryEvent.ReadersFound(state.snapshot()))
        }
    }

    private suspend fun ProducerScope<WooPosUnifiedDiscoveryEvent>.addPhoneAndSendSnapshot(
        mutex: Mutex,
        state: DiscoveryState,
        phone: WooPosDiscoveredReader.Phone,
    ) {
        mutex.withLock {
            val identity = selectedSite.getOrNull()?.pairingIdentity()
            if (identity == null || !identity.matches(phone.siteHash, phone.siteUrlHash)) {
                logger.d("Dropping NSD phone with site mismatch")
                return@withLock
            }

            val fingerprint = phone.fingerprintBase64

            // The phone re-registers with a new fingerprint, name and port every session, and the
            // Lost event for the previous one may never arrive (Android NSD goodbye is unreliable).
            val staleServiceNames = state.phonesByFingerprint.values
                .filter { it.deviceId == phone.deviceId && it.fingerprintBase64 != fingerprint }
                .map { it.serviceName }
            staleServiceNames.forEach { serviceName ->
                val staleFp = state.fingerprintByServiceName.remove(serviceName)
                if (staleFp != null) state.phonesByFingerprint.remove(staleFp)
            }

            val isUpdate = state.phonesByFingerprint.containsKey(fingerprint)
            if (isUpdate || state.phonesByFingerprint.size < MAX_DISCOVERED_PHONES) {
                state.phonesByFingerprint[fingerprint] = phone
                state.fingerprintByServiceName[phone.serviceName] = fingerprint
                send(WooPosUnifiedDiscoveryEvent.ReadersFound(state.snapshot()))
            }
        }
    }

    private suspend fun ProducerScope<WooPosUnifiedDiscoveryEvent>.removePhoneAndSendSnapshot(
        mutex: Mutex,
        state: DiscoveryState,
        serviceName: String,
    ) {
        mutex.withLock {
            val fingerprint = state.fingerprintByServiceName.remove(serviceName) ?: return@withLock
            if (state.phonesByFingerprint[fingerprint]?.serviceName != serviceName) return@withLock
            state.phonesByFingerprint.remove(fingerprint)
            send(WooPosUnifiedDiscoveryEvent.ReadersFound(state.snapshot()))
        }
    }

    private class DiscoveryState {
        var bluetoothReaders: List<CardReader> = emptyList()
        val phonesByFingerprint: LinkedHashMap<String, WooPosDiscoveredReader.Phone> = linkedMapOf()
        val fingerprintByServiceName: MutableMap<String, String> = mutableMapOf()

        private var shownKeys: List<ReaderKey> = emptyList()

        fun snapshot(): List<WooPosDiscoveredReader> {
            val readers = bluetoothReaders.map(WooPosDiscoveredReader::Bluetooth) + phonesByFingerprint.values
            val keys = readers.map { it.key() }
            shownKeys = shownKeys.filter { it in keys } + keys.filterNot { it in shownKeys }
            return readers.sortedBy { shownKeys.indexOf(it.key()) }
        }

        private fun WooPosDiscoveredReader.key(): ReaderKey = when (this) {
            is WooPosDiscoveredReader.Bluetooth -> ReaderKey(WooPosDiscoveryTransport.Bluetooth, cardReader.id)
            is WooPosDiscoveredReader.Phone -> ReaderKey(WooPosDiscoveryTransport.WifiLan, deviceId)
        }
    }

    private data class ReaderKey(val transport: WooPosDiscoveryTransport, val id: String?)

    private companion object {
        const val MAX_DISCOVERED_PHONES = 8
    }
}
