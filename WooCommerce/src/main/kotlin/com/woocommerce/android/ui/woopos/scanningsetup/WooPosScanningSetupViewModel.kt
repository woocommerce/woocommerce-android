package com.woocommerce.android.ui.woopos.scanningsetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector
import com.woocommerce.android.ui.woopos.scanningsetup.WooPosScanningSetupState.Companion.TEST_BARCODE_EAN13
import com.woocommerce.android.ui.woopos.scanningsetup.WooPosScanningSetupState.ScanningSetupStep
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosScanningSetupViewModel @Inject constructor(
    private val navigator: WooPosScannerSetupNavigator,
    private val analyticsTracker: WooPosScanningSetupAnalyticsTracker,
    private val scannerDetectionService: WooPosScannerDetectionServiceForTracking,
) : ViewModel() {

    private val _state = MutableStateFlow(
        WooPosScanningSetupState(
            currentStep = navigator.getInitialStep(),
            selectedDevice = null
        )
    )
    val state: StateFlow<WooPosScanningSetupState> = _state.asStateFlow()

    private val _openBluetoothSettingsEvent = MutableSharedFlow<Unit>()
    val openBluetoothSettingsEvent: SharedFlow<Unit> = _openBluetoothSettingsEvent.asSharedFlow()

    private val _openSettingsEvent = MutableSharedFlow<Unit>()
    val openSettingsEvent: SharedFlow<Unit> = _openSettingsEvent.asSharedFlow()

    private val _dismissDialogEvent = MutableSharedFlow<Unit>()
    val dismissDialogEvent: SharedFlow<Unit> = _dismissDialogEvent.asSharedFlow()

    private var autoNavigationJob: Job? = null

    fun onUiEvent(event: WooPosScanningSetupUiEvent) {
        when (event) {
            WooPosScanningSetupUiEvent.OnDialogShown -> {
                if (_state.value.wasDialogShown) return
                viewModelScope.launch {
                    analyticsTracker.trackDialogShown()
                }
                scannerDetectionService.startPeriodicDetection(viewModelScope) {
                    _state.value.selectedDevice
                }
                _state.value = _state.value.copy(wasDialogShown = true)
            }

            is WooPosScanningSetupUiEvent.OnDeviceSelected -> {
                _state.value = _state.value.copy(
                    selectedDevice = event.device
                )

                viewModelScope.launch {
                    analyticsTracker.trackScannerSelected(event.device)
                }

                val nextStep = navigator.getNextStep(event.device, _state.value.currentStep)
                _state.value = _state.value.copy(currentStep = nextStep)
            }

            WooPosScanningSetupUiEvent.OnPrimaryButtonClicked -> {
                handlePrimaryButtonClick()
            }

            WooPosScanningSetupUiEvent.OnBackClicked -> {
                handleBackClick()
            }

            WooPosScanningSetupUiEvent.OnOpenBluetoothSettings -> {
                viewModelScope.launch {
                    analyticsTracker.trackOpenSystemSettingsTapped(_state.value.selectedDevice!!)
                }
                viewModelScope.launch {
                    _openBluetoothSettingsEvent.emit(Unit)
                }
            }

            WooPosScanningSetupUiEvent.OnOpenSettings -> {
                viewModelScope.launch {
                    _openSettingsEvent.emit(Unit)
                }
            }

            is WooPosScanningSetupUiEvent.OnBarcodeScanned -> {
                handleBarcodeScanned(event.barcodeResult)
            }

            WooPosScanningSetupUiEvent.OnDismissed -> {
                val currentSelectedDevice = _state.value.selectedDevice
                val currentStep = _state.value.currentStep
                _state.value = _state.value.copy(wasDialogShown = false)
                viewModelScope.launch {
                    analyticsTracker.trackDismissed(currentSelectedDevice, currentStep)
                }
            }
        }
    }

    private fun handlePrimaryButtonClick() {
        val selectedDevice = _state.value.selectedDevice
        if (selectedDevice != null) {
            viewModelScope.launch {
                analyticsTracker.trackNextTapped(selectedDevice, _state.value.currentStep)
            }
        }

        when (_state.value.currentStep) {
            is ScanningSetupStep.ScannerHIDModeSetup,
            is ScanningSetupStep.ScannerPairModeSetup,
            is ScanningSetupStep.PairYourScanner,
            is ScanningSetupStep.ScannerSetupInfo,
            is ScanningSetupStep.SoftwareKeyboardSetup,
            is ScanningSetupStep.ScannerSetupSuccess -> {
                navigateToNextStep()
            }

            is ScanningSetupStep.ScannerSetupBarcodesOnProducts -> {
                viewModelScope.launch {
                    _dismissDialogEvent.emit(Unit)
                }
            }

            is ScanningSetupStep.TestYourScannerScanFailed -> {
                viewModelScope.launch {
                    analyticsTracker.trackRetryTapped(_state.value.selectedDevice!!)
                }
                resetToInitialState()
            }

            is ScanningSetupStep.DeviceSelection,
            is ScanningSetupStep.TestYourScanner,
            is ScanningSetupStep.TestYourScannerTimeout ->
                error(
                    "Primary button should not be available on ${_state.value.currentStep::class.simpleName} step"
                )
        }
    }

    private fun handleBackClick() {
        val selectedDevice = _state.value.selectedDevice
        if (selectedDevice != null) {
            viewModelScope.launch {
                analyticsTracker.trackBackTapped(selectedDevice, _state.value.currentStep)
            }
        }
        val previousStep = if (selectedDevice != null) {
            navigator.getPreviousStep(selectedDevice, _state.value.currentStep)
        } else {
            navigator.getInitialStep()
        }

        requireNotNull(previousStep) { "Previous step cannot be null if Back is present" }
        _state.value = _state.value.copy(currentStep = previousStep)

        if (previousStep is ScanningSetupStep.TestYourScanner) {
            startAutoNavigationToTestYourScannerFailedStep()
        }
    }

    fun resetToInitialState() {
        _state.value = _state.value.copy(
            currentStep = navigator.getInitialStep(),
            selectedDevice = null
        )
    }

    fun stopScannerDetection() {
        scannerDetectionService.stopPeriodicDetection()
    }

    private fun navigateToNextStep() {
        val selectedDevice = requireNotNull(_state.value.selectedDevice) { "Selected device cannot be null" }
        val nextStep = navigator.getNextStep(selectedDevice, _state.value.currentStep)
        _state.value = _state.value.copy(currentStep = nextStep)

        if (nextStep is ScanningSetupStep.TestYourScanner) {
            startAutoNavigationToTestYourScannerFailedStep()
        }
    }

    private fun handleBarcodeScanned(barcodeResult: BarcodeInputDetector.BarcodeResult) {
        val currentStep = _state.value.currentStep
        if (currentStep !is ScanningSetupStep.TestYourScanner &&
            currentStep !is ScanningSetupStep.TestYourScannerTimeout
        ) {
            return
        }
        val selectedDevice = requireNotNull(_state.value.selectedDevice) { "Selected device cannot be null" }
        val nextStep = if (barcodeResult.barcode == TEST_BARCODE_EAN13) {
            viewModelScope.launch { analyticsTracker.trackTestScanSuccess(selectedDevice) }
            navigator.getNextStepForValidBarcode(selectedDevice, _state.value.currentStep)
        } else {
            viewModelScope.launch { analyticsTracker.trackTestScanFailed(selectedDevice, barcodeResult.barcode) }
            navigator.getNextStepForInvalidBarcode(_state.value.currentStep)
        }
        _state.value = _state.value.copy(currentStep = nextStep)
    }

    private fun startAutoNavigationToTestYourScannerFailedStep() {
        autoNavigationJob?.cancel()
        autoNavigationJob = viewModelScope.launch {
            delay(AUTO_NAVIGATION_DELAY_MS)
            if (navigator.isStillOnTestBarcodeStep(_state.value.currentStep)) {
                analyticsTracker.trackTestScanTimedOut(_state.value.selectedDevice!!)
                val timeoutStep = navigator.getTestBarcodeTimeoutStep(_state.value.currentStep)
                _state.value = _state.value.copy(currentStep = timeoutStep)
            }
        }
    }

    override fun onCleared() {
        scannerDetectionService.stopPeriodicDetection()
        super.onCleared()
    }

    companion object {
        private const val AUTO_NAVIGATION_DELAY_MS = 10000L
    }
}
