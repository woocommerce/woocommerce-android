package com.woocommerce.android.ui.woopos.home.toolbar

import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosMenuAvailability @Inject constructor() {
    private val _isOrdersEnabled = MutableStateFlow(true)
    val isOrdersEnabled: StateFlow<Boolean> = _isOrdersEnabled.asStateFlow()

    // Opening Orders cancels checkout, but a payment that is already capturing can't be cancelled.
    fun onPaymentCapturingChanged(isCapturing: Boolean) {
        _isOrdersEnabled.value = !isCapturing
    }
}
