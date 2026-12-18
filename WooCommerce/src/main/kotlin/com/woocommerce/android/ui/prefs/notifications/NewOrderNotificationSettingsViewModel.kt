package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.NotificationChannelsHandler.NewOrderNotificationSoundStatus
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NewOrderNotificationSettingsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    parameterRepository: ParameterRepository,
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val orderNotificationSoundFixHandler: OrderNotificationSoundFixHandler,
) : ScopedViewModel(savedStateHandle) {
    private val _viewState = MutableStateFlow(
        ViewState(
            currencySymbol = null,
            newOrderNotificationSoundStatus = notificationChannelsHandler.checkNewOrderNotificationSound()
        )
    )
    val viewState = _viewState.asLiveData()

    init {
        launch {
            val currencySymbol = parameterRepository.getParameters().currencySymbol.orEmpty()
            _viewState.update { it.copy(currencySymbol = currencySymbol) }
        }
    }

    fun refreshNotificationSettings() {
        _viewState.update {
            it.copy(newOrderNotificationSoundStatus = notificationChannelsHandler.checkNewOrderNotificationSound())
        }
    }

    fun onEnableChaChingSoundClicked() {
        val soundStatus = orderNotificationSoundFixHandler.fix(
            source = OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS,
            coroutineScope = this,
            triggerEvent = ::triggerEvent
        )
        _viewState.update { it.copy(newOrderNotificationSoundStatus = soundStatus) }
    }

    data class ViewState(
        val currencySymbol: String?,
        val newOrderNotificationSoundStatus: NewOrderNotificationSoundStatus
    )
}
