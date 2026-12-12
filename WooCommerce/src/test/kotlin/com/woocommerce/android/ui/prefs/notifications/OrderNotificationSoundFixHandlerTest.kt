package com.woocommerce.android.ui.prefs.notifications

import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.NotificationChannelsHandler.NewOrderNotificationSoundStatus
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class OrderNotificationSoundFixHandlerTest : BaseUnitTest() {
    private val notificationChannelsHandler: NotificationChannelsHandler = mock()
    private val showTestNotification: ShowTestNotification = mock()
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) } doAnswer { it.arguments[0].toString() }
    }
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private val events = mutableListOf<Event>()

    private val handler = OrderNotificationSoundFixHandler(
        notificationChannelsHandler = notificationChannelsHandler,
        showTestNotification = showTestNotification,
        resourceProvider = resourceProvider,
        analyticsTracker = analyticsTracker,
    )

    @Test
    fun `given recreated sound is restored, when fix is called, then show success snackbar that plays test sound`() =
        testBlocking {
            // GIVEN
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
                .thenReturn(NewOrderNotificationSoundStatus.DEFAULT)

            // WHEN
            val status = whenSoundIsFixed(OrderNotificationSoundFixHandler.Source.ORDER_LIST)

            // THEN
            verify(notificationChannelsHandler).recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
            verify(analyticsTracker).track(
                AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
                mapOf(
                    AnalyticsTracker.KEY_SOURCE to "order_list",
                    AnalyticsTracker.KEY_RESULT to AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_RESTORED
                )
            )
            assertThat(status).isEqualTo(NewOrderNotificationSoundStatus.DEFAULT)
            val snackbar = events.single() as Event.ShowActionStringSnackbar
            assertThat(snackbar.message)
                .isEqualTo(resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar))
            assertThat(snackbar.actionText)
                .isEqualTo(resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar_action))

            // WHEN
            snackbar.action.onClick(null)

            // THEN
            verify(showTestNotification).invoke(
                title = resourceProvider.getString(R.string.cha_ching_sound_test_notification_title),
                message = resourceProvider.getString(R.string.cha_ching_sound_test_notification_message),
                channelType = NotificationChannelType.NEW_ORDER,
                dismissDelay = 10.seconds
            )
        }

    @Test
    fun `given recreated sound is still disabled, when fix is called, then show settings fallback dialog`() =
        testBlocking {
            // GIVEN
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
                .thenReturn(NewOrderNotificationSoundStatus.DISABLED)
            with(notificationChannelsHandler) {
                whenever(NotificationChannelType.NEW_ORDER.getChannelId()).thenReturn("order-1")
            }

            // WHEN
            val status = whenSoundIsFixed(OrderNotificationSoundFixHandler.Source.SETTINGS)

            // THEN
            verify(notificationChannelsHandler).recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
            verify(analyticsTracker).track(
                AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
                mapOf(
                    AnalyticsTracker.KEY_SOURCE to "settings",
                    AnalyticsTracker.KEY_RESULT to AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_FAILED
                )
            )
            assertThat(status).isEqualTo(NewOrderNotificationSoundStatus.DISABLED)
            val fallbackDialog = events.single() as Event.ShowDialog
            assertThat(fallbackDialog.titleId).isEqualTo(R.string.cha_ching_sound_fallback_dialog_title)
            assertThat(fallbackDialog.messageId).isEqualTo(R.string.cha_ching_sound_fallback_dialog_message)
            assertThat(fallbackDialog.positiveButtonId)
                .isEqualTo(R.string.cha_ching_sound_fallback_dialog_open_settings)
            assertThat(fallbackDialog.negativeButtonId).isEqualTo(R.string.cancel)

            // WHEN
            checkNotNull(fallbackDialog.positiveBtnAction).onClick(null, 0)

            // THEN
            assertThat(events.last())
                .isEqualTo(OrderNotificationSoundFixHandler.OpenNotificationChannelSettings(channelId = "order-1"))
        }

    @Test
    fun `given recreated sound is modified, when fix is called, then show settings fallback dialog`() = testBlocking {
        // GIVEN
        whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
            .thenReturn(NewOrderNotificationSoundStatus.SOUND_MODIFIED)

        // WHEN
        val status = whenSoundIsFixed(OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS)

        // THEN
        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to "new_order_settings",
                AnalyticsTracker.KEY_RESULT to AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_FAILED
            )
        )
        assertThat(status).isEqualTo(NewOrderNotificationSoundStatus.SOUND_MODIFIED)
        assertThat(events.single()).isInstanceOf(Event.ShowDialog::class.java)
    }

    private fun TestScope.whenSoundIsFixed(
        source: OrderNotificationSoundFixHandler.Source
    ): NewOrderNotificationSoundStatus =
        handler.fix(
            source = source,
            coroutineScope = this,
            triggerEvent = { events.add(it) },
        )
}
