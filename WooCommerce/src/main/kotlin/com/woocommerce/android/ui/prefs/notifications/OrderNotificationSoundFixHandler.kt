package com.woocommerce.android.ui.prefs.notifications

import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.NotificationChannelsHandler.NewOrderNotificationSoundStatus
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

class OrderNotificationSoundFixHandler @Inject constructor(
    private val notificationChannelsHandler: NotificationChannelsHandler,
    private val showTestNotification: ShowTestNotification,
    private val resourceProvider: ResourceProvider,
    private val analyticsTracker: AnalyticsTrackerWrapper,
) {
    fun fix(
        source: Source,
        coroutineScope: CoroutineScope,
        triggerEvent: (MultiLiveEvent.Event) -> Unit,
    ): NewOrderNotificationSoundStatus {
        notificationChannelsHandler.recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
        val soundStatus = notificationChannelsHandler.checkNewOrderNotificationSound()
        val isSoundRestored = soundStatus == NewOrderNotificationSoundStatus.DEFAULT
        analyticsTracker.track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to source.analyticsValue,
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
                        coroutineScope.launch {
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
        return soundStatus
    }

    enum class Source(val analyticsValue: String) {
        ORDER_LIST("order_list"),
        SETTINGS("settings"),
        NEW_ORDER_SETTINGS("new_order_settings"),
    }

    data class OpenNotificationChannelSettings(val channelId: String) : MultiLiveEvent.Event()
}
