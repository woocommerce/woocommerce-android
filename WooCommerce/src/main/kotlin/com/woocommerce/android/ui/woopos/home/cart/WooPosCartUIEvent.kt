package com.woocommerce.android.ui.woopos.home.cart

import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector

sealed class WooPosCartUIEvent {
    data object CheckoutClicked : WooPosCartUIEvent()
    data class ItemRemovedFromCart(
        val item: WooPosCartItemViewState
    ) : WooPosCartUIEvent()
    data class EditCustomAmountClicked(
        val item: WooPosCartItemViewState.CustomAmount
    ) : WooPosCartUIEvent()
    data object ClearAllClicked : WooPosCartUIEvent()
    data object ParkClicked : WooPosCartUIEvent()
    data object BackClicked : WooPosCartUIEvent()
    data class OnBarcodeEvent(
        val result: BarcodeInputDetector.BarcodeResult
    ) : WooPosCartUIEvent()
    data object BarcodeSetupClicked : WooPosCartUIEvent()
    data object ParkedCartWarningDismissed : WooPosCartUIEvent()
}
