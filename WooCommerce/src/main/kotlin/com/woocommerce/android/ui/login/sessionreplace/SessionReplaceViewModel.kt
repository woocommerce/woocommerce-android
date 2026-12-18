package com.woocommerce.android.ui.login.sessionreplace

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Click
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Flow
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Step
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionReplaceViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val accountRepository: AccountRepository,
    private val unifiedLoginTracker: UnifiedLoginTracker,
) : ScopedViewModel(savedState) {

    private val _uiState = MutableStateFlow<UiState>(
        UiState.Confirming(
            SessionReplaceAccountDetails(
                currentSession = accountRepository.getCurrentSessionLabel(),
                incomingTarget = savedState.get<String>(ARG_INCOMING_TARGET),
            )
        )
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        unifiedLoginTracker.track(Flow.LOGIN_QR, Step.QR_SESSION_REPLACE_WARNING)
    }

    fun onConfirm() {
        when (_uiState.value) {
            is UiState.Confirming -> unifiedLoginTracker.trackClick(Click.SUBMIT)
            UiState.LogoutFailed -> unifiedLoginTracker.trackClick(Click.QR_RETRY)
            UiState.SigningOut -> return
        }
        _uiState.value = UiState.SigningOut
        launch {
            if (accountRepository.logout()) {
                triggerEvent(Event.SessionReplaced)
            } else {
                unifiedLoginTracker.track(Flow.LOGIN_QR, Step.QR_ERROR)
                unifiedLoginTracker.trackFailure("$NETWORK_FAILURE_PREFIX:$SESSION_REPLACE_LOGOUT_FAILED")
                _uiState.value = UiState.LogoutFailed
            }
        }
    }

    fun onCancel() {
        if (_uiState.value == UiState.SigningOut) return
        unifiedLoginTracker.trackClick(Click.DISMISS)
        triggerEvent(Event.Dismissed)
    }

    fun onHelpClicked() {
        unifiedLoginTracker.trackClick(Click.SHOW_HELP)
        triggerEvent(Event.ShowHelp)
    }

    fun currentAnalyticsStep(): Step = when (_uiState.value) {
        is UiState.Confirming, UiState.SigningOut -> Step.QR_SESSION_REPLACE_WARNING
        UiState.LogoutFailed -> Step.QR_ERROR
    }

    sealed interface UiState {
        data class Confirming(val accountDetails: SessionReplaceAccountDetails) : UiState
        data object SigningOut : UiState
        data object LogoutFailed : UiState
    }

    sealed class Event : MultiLiveEvent.Event() {
        data object SessionReplaced : Event()
        data object Dismissed : Event()
        data object ShowHelp : Event()
    }

    companion object {
        const val ARG_INCOMING_TARGET = "arg-session-replace-incoming-target"
        private const val NETWORK_FAILURE_PREFIX = "Network"
        private const val SESSION_REPLACE_LOGOUT_FAILED = "session_replace_logout_failed"
    }
}
