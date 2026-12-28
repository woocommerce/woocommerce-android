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

    // The customer may already be charged, so checkout can't be left through the menu until the result is known.
    fun onAwaitingPaymentResultChanged(isAwaitingResult: Boolean) {
        _isMenuEnabled.value = !isAwaitingResult
    }
}
