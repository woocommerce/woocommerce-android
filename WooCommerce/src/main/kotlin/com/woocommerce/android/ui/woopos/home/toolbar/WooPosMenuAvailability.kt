package com.woocommerce.android.ui.woopos.home.toolbar

import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosMenuAvailability @Inject constructor() {
    private val _isMenuEnabled = MutableStateFlow(true)
    val isMenuEnabled: StateFlow<Boolean> = _isMenuEnabled.asStateFlow()

    // A payment that is already capturing can't be cancelled, so the cashier has to wait for its result.
    fun onPaymentCapturingChanged(isCapturing: Boolean) {
        _isMenuEnabled.value = !isCapturing
    }
}
