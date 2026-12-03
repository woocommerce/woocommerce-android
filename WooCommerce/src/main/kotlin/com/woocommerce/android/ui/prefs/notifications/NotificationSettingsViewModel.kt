package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val resourceProvider: ResourceProvider,
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val showTestNotification: ShowTestNotification,
    private val wooNotificationBuilder: WooNotificationBuilder,
    private val analyticsTracker: AnalyticsTrackerWrapper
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
        notificationChannelsHandler.recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
        val soundStatus = notificationChannelsHandler.checkNewOrderNotificationSound()
        _newOrderNotificationSoundStatus.value = soundStatus
        val isSoundRestored = soundStatus == NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT
        analyticsTracker.track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to "settings",
                AnalyticsTracker.KEY_RESULT to if (isSoundRestored) {
                    AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_RESTORED
                } else {
                    AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_FAILED
                }
            )
        )
        if (isSoundRestored) {
            triggerEvent(
                MultiLiveEvent.Event.ShowActionStringSnackbar(
                    message = resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar),
                    actionText = resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar_action),
                    action = {
                        launch {
                            showTestNotification(
                                title = resourceProvider.getString(R.string.cha_ching_sound_test_notification_title),
                                message = resourceProvider.getString(
                                    R.string.cha_ching_sound_test_notification_message
                                ),
                                channelType = NotificationChannelType.NEW_ORDER,
                                dismissDelay = 10.seconds
                            )
                        }
                    }
                )
            )
        } else {
            triggerEvent(
                MultiLiveEvent.Event.ShowDialog(
                    titleId = R.string.cha_ching_sound_fallback_dialog_title,
                    messageId = R.string.cha_ching_sound_fallback_dialog_message,
                    positiveButtonId = R.string.cha_ching_sound_fallback_dialog_open_settings,
                    negativeButtonId = R.string.cancel,
                    positiveBtnAction = { _, _ ->
                        triggerEvent(
                            OpenNotificationChannelSettings(
                                with(notificationChannelsHandler) { NotificationChannelType.NEW_ORDER.getChannelId() }
                            )
                        )
                    }
                )
            )
        }
    }

    object OpenDeviceNotificationSettings : MultiLiveEvent.Event()

    data class OpenNotificationChannelSettings(val channelId: String) : MultiLiveEvent.Event()
}
