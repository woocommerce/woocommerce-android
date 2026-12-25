package com.woocommerce.android.ui.products.inventory

import android.app.Dialog
import android.view.KeyEvent
import androidx.camera.core.ImageProxy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.window.DialogWindowProvider
import com.woocommerce.android.R
import com.woocommerce.android.ui.barcodescanner.BarcodeScannerScreen
import com.woocommerce.android.ui.barcodescanner.BarcodeScanningViewModel
import com.woocommerce.android.ui.barcodescanner.DefaultScannerOverlay
import com.woocommerce.android.ui.barcodescanner.HardwareBarcodeScannerInfoSheet
import com.woocommerce.android.ui.barcodescanner.HardwareBarcodeScannerTestFailure
import com.woocommerce.android.ui.compose.component.ProgressIndicator
import com.woocommerce.android.ui.compose.component.WCModalBottomSheet
import com.woocommerce.android.ui.compose.component.rememberWCModalBottomSheetState
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground

@Composable
fun ScanToUpdateInventoryScreen(
    onNewFrame: (ImageProxy) -> Unit,
    onBindingException: (Exception) -> Unit,
    permissionState: State<BarcodeScanningViewModel.PermissionState>,
    onCameraPermissionResult: (Boolean) -> Unit,
    viewState: State<ScanToUpdateInventoryViewModel.ViewState>,
    onScannerKeyDown: (Int, Boolean) -> Boolean,
    onBottomSheetDismissed: () -> Unit,
    onIncrementQuantityClicked: () -> Unit,
    onUpdateQuantityClicked: () -> Unit,
    onViewProductDetailsClicked: () -> Unit,
    onManualQuantityEntered: (String) -> Unit,
    onManageStockClicked: () -> Unit,
    isHardwareScannerInfoVisible: State<Boolean>,
    onHardwareScannerInfoClicked: () -> Unit,
    onHardwareScannerTestScanSucceeded: () -> Unit,
    onHardwareScannerTestScanFailed: (HardwareBarcodeScannerTestFailure) -> Unit,
    onHardwareScannerInfoDismissed: () -> Unit,
) = LegacyWooThemeWithBackground {
    BarcodeScannerScreen(
        onNewFrame = onNewFrame,
        onBindingException = onBindingException,
        permissionState = permissionState,
        onResult = onCameraPermissionResult,
        overlayContent = {
            DefaultScannerOverlay(
                onHardwareScannerInfoClicked = onHardwareScannerInfoClicked,
            )
        },
        onHardwareScannerInfoClicked = onHardwareScannerInfoClicked,
    )
    if (isHardwareScannerInfoVisible.value) {
        HardwareBarcodeScannerInfoSheet(
            onTestScanSucceeded = onHardwareScannerTestScanSucceeded,
            onTestScanFailed = onHardwareScannerTestScanFailed,
            onDismissRequest = onHardwareScannerInfoDismissed,
        )
    }
    QuickInventoryUpdateOverlay(
        viewState = viewState,
        onScannerKeyDown = onScannerKeyDown,
        onBottomSheetDismissed = onBottomSheetDismissed,
        onIncrementQuantityClicked = onIncrementQuantityClicked,
        onUpdateQuantityClicked = onUpdateQuantityClicked,
        onViewProductDetailsClicked = onViewProductDetailsClicked,
        onManualQuantityEntered = onManualQuantityEntered,
        onManageStockClicked = onManageStockClicked,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickInventoryUpdateOverlay(
    viewState: State<ScanToUpdateInventoryViewModel.ViewState>,
    onScannerKeyDown: (Int, Boolean) -> Boolean,
    onBottomSheetDismissed: () -> Unit,
    onIncrementQuantityClicked: () -> Unit,
    onUpdateQuantityClicked: () -> Unit,
    onViewProductDetailsClicked: () -> Unit,
    onManualQuantityEntered: (String) -> Unit,
    onManageStockClicked: () -> Unit,
) {
    if (viewState.value is ScanToUpdateInventoryViewModel.ViewState.Loading) {
        Box(modifier = Modifier.fillMaxSize().pointerInput(Unit) {}) {
            ProgressIndicator(backgroundColor = colorResource(id = R.color.color_scrim_background))
        }
    }
    val modalState = rememberWCModalBottomSheetState(skipPartiallyExpanded = true)
    viewState.value.let { state ->
        if (state is ScanToUpdateInventoryViewModel.ViewState.QuickInventoryBottomSheetVisible) {
            WCModalBottomSheet(
                sheetState = modalState,
                onDismissRequest = onBottomSheetDismissed
            ) {
                ListenForScannerKeys(onScannerKeyDown)
                QuickInventoryUpdateBottomSheet(
                    state = state,
                    onIncrementQuantityClicked = onIncrementQuantityClicked,
                    onManualQuantityEntered = onManualQuantityEntered,
                    onUpdateQuantityClicked = onUpdateQuantityClicked,
                    onViewProductDetailsClicked = onViewProductDetailsClicked,
                    onManageStockClicked = onManageStockClicked,
                )
            }
        }
        LaunchedEffect(state) {
            if (state is ScanToUpdateInventoryViewModel.ViewState.QuickInventoryBottomSheetVisible) {
                modalState.show()
            } else {
                modalState.hide()
            }
        }
    }
}

@Composable
private fun ListenForScannerKeys(onScannerKeyDown: (Int, Boolean) -> Boolean) {
    val dialog = (LocalView.current.parent as? DialogWindowProvider)?.window?.callback as? Dialog
    DisposableEffect(dialog, onScannerKeyDown) {
        dialog?.setOnKeyListener { _, _, event ->
            event.action == KeyEvent.ACTION_DOWN &&
                onScannerKeyDown(event.unicodeChar, dialog.currentFocus?.onCheckIsTextEditor() == true)
        }
        onDispose { dialog?.setOnKeyListener(null) }
    }
}
