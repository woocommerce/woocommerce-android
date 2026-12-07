package com.woocommerce.android.ui.woopos.roles.forgotpin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosPINResetReminderViewModel @Inject constructor(
    private val reminder: WooPosPINResetReminder,
) : ViewModel() {
    private val _state = MutableStateFlow<WooPosPINResetReminder.Pending?>(null)
    internal val state = _state.asStateFlow()
    private var isEligible = false
    private var check: Job? = null

    internal fun onEligibilityChanged(isEligible: Boolean) {
        this.isEligible = isEligible
        if (!isEligible) {
            check?.cancel()
            _state.value = null
            return
        }
        if (_state.value != null || check?.isActive == true) return
        check = viewModelScope.launch {
            val pending = reminder.findPending() ?: return@launch
            if (this@WooPosPINResetReminderViewModel.isEligible) _state.value = pending
        }
    }

    internal fun onShown() {
        val pending = _state.value ?: return
        if (!reminder.markShown(pending)) _state.value = null
    }

    internal fun dismiss() {
        _state.value = null
    }

    internal fun confirm(): Boolean {
        if (_state.value == null) return false
        _state.value = null
        return true
    }
}
