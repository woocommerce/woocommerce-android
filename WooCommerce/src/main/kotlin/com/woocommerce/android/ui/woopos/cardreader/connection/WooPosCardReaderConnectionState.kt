package com.woocommerce.android.ui.woopos.cardreader.connection

import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveredReader
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveryTransport

sealed interface WooPosCardReaderConnectionState {
    val showCloseButton: Boolean
        get() = true

    data class FoundReader(
        val id: String,
        val name: String,
        val transport: WooPosDiscoveryTransport,
        val fingerprintSuffix: String?,
        val onConnectClicked: () -> Unit,
    )

    data object Scanning : WooPosCardReaderConnectionState

    data class RemoteTapToPayExplainer(
        val onDismissClicked: () -> Unit,
        val onAllowLocalNetworkClicked: (() -> Unit)?,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data class ScanningFailed(
        val errorMessage: String,
        val onRetryClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class BluetoothDisabled(
        val onEnableBluetoothClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class LocationDisabled(
        val onEnableLocationClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class MissingLocationPermission(
        val onRequestPermissionClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class MissingLocalNetworkPermission(
        val phone: WooPosDiscoveredReader.Phone,
        val onRequestPermissionClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class MissingBluetoothPermission(
        val onRequestPermissionClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class ReaderFound(
        val reader: FoundReader,
        val onKeepSearchingClicked: () -> Unit,
        val bluetoothUnavailable: BluetoothUnavailable?,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = true
    }

    data class MultipleReadersFound(
        val readers: List<FoundReader>,
        val onCancelClicked: () -> Unit,
        val bluetoothUnavailable: BluetoothUnavailable?,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = true
    }

    data class BluetoothUnavailable(
        val requirement: BluetoothRequirement.Unmet,
        val onFixClicked: () -> Unit,
    )

    sealed interface BluetoothRequirement {
        data object Satisfied : BluetoothRequirement

        sealed interface Unmet : BluetoothRequirement {
            data object MissingBluetoothPermission : Unmet
            data object BluetoothOff : Unmet
            data object MissingLocationPermission : Unmet
            data object LocationOff : Unmet
        }
    }

    data object Connecting : WooPosCardReaderConnectionState

    data class ConnectingFailed(
        val errorMessage: String,
        val onRetryClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data object ConnectingFailedBatteryLow : WooPosCardReaderConnectionState

    data object InvalidMerchantAddress : WooPosCardReaderConnectionState

    data object InvalidPostalCode : WooPosCardReaderConnectionState

    data class Connected(
        val readerName: String,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data class UpdateRequired(
        val progress: Float,
        val onCancelClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data class UpdateAvailable(
        val progress: Float,
        val onCancelClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data object UpdateCompleted : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data class UpdateFailed(
        val errorMessage: String,
        val onRetryClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState

    data class UpdateFailedBatteryLow(
        val currentBatteryLevel: Float?,
        val onCancelClicked: () -> Unit,
    ) : WooPosCardReaderConnectionState {
        override val showCloseButton: Boolean = false
    }

    data class OnboardingError(
        val title: String,
        val message: String,
        val primaryButton: PrimaryButton?,
    ) : WooPosCardReaderConnectionState {
        data class PrimaryButton(
            val label: String,
            val onClick: () -> Unit,
        )
    }
}
