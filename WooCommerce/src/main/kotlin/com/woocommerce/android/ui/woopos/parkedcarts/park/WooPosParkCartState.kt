package com.woocommerce.android.ui.woopos.parkedcarts.park

data class WooPosParkCartState(
    val itemCountText: String,
    val totalText: String?,
    val name: String,
    val isParking: Boolean,
    val errorMessage: String?,
)

sealed class WooPosParkCartUIEvent {
    data class NameChanged(val name: String) : WooPosParkCartUIEvent()
    data object ParkClicked : WooPosParkCartUIEvent()
    data object BackClicked : WooPosParkCartUIEvent()
}
