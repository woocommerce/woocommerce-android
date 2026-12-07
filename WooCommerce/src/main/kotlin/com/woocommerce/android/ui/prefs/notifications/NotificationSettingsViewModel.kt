package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val wooNotificationBuilder: WooNotificationBuilder,
    private val orderNotificationSoundFixHandler: OrderNotificationSoundFixHandler,
) : ScopedViewModel(savedStateHandle) {
    private val _newOrderNotificationSoundStatus = MutableStateFlow(
        notificationChannelsHandler.checkNewOrderNotificationSound()
    )
    val newOrderNotificationSoundStatus = _newOrderNotificationSoundStatus.asLiveData()

    private val _isAppNotificationsEnabled = MutableStateFlow(wooNotificationBuilder.isNotificationsEnabled())
    val isAppNotificationsEnabled = _isAppNotificationsEnabled.asLiveData()

    fun onDeviceNotificationSettingsClicked() {
        triggerEvent(OpenDeviceNotificationSettings)
    }

    fun refreshNotificationSettings() {
        _isAppNotificationsEnabled.value = wooNotificationBuilder.isNotificationsEnabled()
        _newOrderNotificationSoundStatus.value = notificationChannelsHandler.checkNewOrderNotificationSound()
    }

    fun onEnableChaChingSoundClicked() {
        _newOrderNotificationSoundStatus.value = orderNotificationSoundFixHandler.fix(
            source = OrderNotificationSoundFixHandler.Source.SETTINGS,
            coroutineScope = this,
            triggerEvent = ::triggerEvent
        )
    }

    object OpenDeviceNotificationSettings : MultiLiveEvent.Event()
}
