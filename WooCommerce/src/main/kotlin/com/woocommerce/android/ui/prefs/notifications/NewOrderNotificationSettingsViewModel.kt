package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.NotificationChannelsHandler.NewOrderNotificationSoundStatus
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class NewOrderNotificationSettingsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    parameterRepository: ParameterRepository,
    private val resourceProvider: ResourceProvider,
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val showTestNotification: ShowTestNotification,
    private val analyticsTracker: AnalyticsTrackerWrapper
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
        notificationChannelsHandler.recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
        val soundStatus = notificationChannelsHandler.checkNewOrderNotificationSound()
        _viewState.update { it.copy(newOrderNotificationSoundStatus = soundStatus) }
        val isSoundRestored = soundStatus == NewOrderNotificationSoundStatus.DEFAULT
        analyticsTracker.track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to "new_order_settings",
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

    data class ViewState(
        val currencySymbol: String?,
        val newOrderNotificationSoundStatus: NewOrderNotificationSoundStatus
    )

    data class OpenNotificationChannelSettings(val channelId: String) : MultiLiveEvent.Event()
}
