package com.woocommerce.android.ui.woopos.roles.forgotpin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosPINResetReminderViewModel @Inject constructor(
    private val reminder: WooPosPINResetReminder,
    private val accessSession: WooPosAccessSession,
    private val analytics: WooPosRolesAnalyticsTracker,
) : ViewModel() {
    private val host = MutableStateFlow<Host?>(null)
    private val _state = MutableStateFlow<Presentation>(Presentation.Waiting)
    internal val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(host, accessSession.approvalScopeChanges) { _, _ -> canPresent() }
                .collectLatest { canPresent -> updatePresentation(canPresent) }
        }
    }

    internal fun onHostChanged(host: Host) {
        this.host.value = host
    }

    private fun canPresent() = host.value?.canPresent == true && accessSession.canSetUpPINs()

    private suspend fun updatePresentation(canPresent: Boolean) {
        val current = _state.value
        val next = when (current) {
            Presentation.Waiting -> {
                if (!canPresent) return
                val pending = reminder.findPending() ?: return
                Presentation.Ready(pending)
            }
            is Presentation.Ready -> {
                if (canPresent && reminder.isCurrent(current.pending)) current else Presentation.Waiting
            }
            is Presentation.Presented -> {
                when {
                    !canPresent -> current.copy(isVisible = false)
                    reminder.isCurrent(current.pending) -> current.copy(isVisible = true)
                    else -> Presentation.Dismissed
                }
            }
            Presentation.Dismissed -> return
        }
        _state.compareAndSet(current, next)
    }

    internal fun onShown() {
        val ready = _state.value as? Presentation.Ready ?: return
        if (!canPresent()) return
        _state.value = Presentation.Presented(ready.pending, isVisible = true)
        viewModelScope.launch {
            analytics.track(Event.PINRecoveryReminderShown)
            if (!reminder.consume(ready.pending) && !reminder.isCurrent(ready.pending)) {
                val current = _state.value as? Presentation.Presented
                if (current?.pending == ready.pending) _state.compareAndSet(current, Presentation.Dismissed)
            }
        }
    }

    internal fun dismiss() {
        if (_state.value is Presentation.Presented && _state.value.isVisible && canPresent()) {
            _state.value = Presentation.Dismissed
        }
    }

    internal fun confirm(): Boolean {
        if (_state.value !is Presentation.Presented || !_state.value.isVisible || !canPresent()) return false
        _state.value = Presentation.Dismissed
        return true
    }

    internal data class Host(
        val isWindowFocused: Boolean,
        val isHomeResumed: Boolean,
        val isShowingProducts: Boolean,
        val hasOpenDialog: Boolean,
    ) {
        val canPresent: Boolean get() = isWindowFocused && isHomeResumed && isShowingProducts && !hasOpenDialog
    }

    internal sealed interface Presentation {
        val isVisible: Boolean get() = false

        data object Waiting : Presentation
        data class Ready(val pending: WooPosPINResetReminder.Pending) : Presentation {
            override val isVisible get() = true
        }
        data class Presented(
            val pending: WooPosPINResetReminder.Pending,
            override val isVisible: Boolean,
        ) : Presentation
        data object Dismissed : Presentation
    }
}
