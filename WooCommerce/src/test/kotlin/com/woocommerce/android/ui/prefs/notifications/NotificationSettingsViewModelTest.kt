package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.ShowTestNotification
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsViewModelTest : BaseUnitTest() {
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any()) } doAnswer { it.arguments[0].toString() }
    }
    private val notificationChannelsHandler: NotificationChannelsHandler = mock()
    private val showTestNotification: ShowTestNotification = mock()
    private val wooNotificationBuilder: WooNotificationBuilder = mock()
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private lateinit var viewModel: NotificationSettingsViewModel

    fun setup(prepareMocks: () -> Unit = {}) {
        whenever(wooNotificationBuilder.isNotificationsEnabled()).thenReturn(true)
        whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
            .thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT)
        prepareMocks()
        viewModel = NotificationSettingsViewModel(
            savedStateHandle = SavedStateHandle(),
            resourceProvider = resourceProvider,
            notificationChannelsHandler = notificationChannelsHandler,
            showTestNotification = showTestNotification,
            wooNotificationBuilder = wooNotificationBuilder,
            analyticsTracker = analyticsTracker
        )
    }

    @Test
    fun `given cha ching sound is enabled, when view is loaded, then expose correct state`() = testBlocking {
        val status = NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(status)
        }

        val isChaChingSoundEnabled = viewModel.newOrderNotificationSoundStatus.captureValues().last()

        assertThat(isChaChingSoundEnabled).isEqualTo(status)
    }

    @Test
    fun `given cha ching sound is disabled, when view is loaded, then expose correct state`() = testBlocking {
        val status = NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(status)
        }

        val isChaChingSoundEnabled = viewModel.newOrderNotificationSoundStatus.captureValues().last()

        assertThat(isChaChingSoundEnabled).isEqualTo(status)
    }

    @Test
    fun `given order notification sound modified, when view is loaded, then expose correct state`() = testBlocking {
        val status = NotificationChannelsHandler.NewOrderNotificationSoundStatus.SOUND_MODIFIED
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(status)
        }

        val isChaChingSoundEnabled = viewModel.newOrderNotificationSoundStatus.captureValues().last()

        assertThat(isChaChingSoundEnabled).isEqualTo(status)
    }

    @Test
    fun `when device notification settings action is clicked, then open device settings`() = testBlocking {
        setup()

        val event = viewModel.event.runAndCaptureValues {
            viewModel.onDeviceNotificationSettingsClicked()
        }.last()

        assertThat(event).isInstanceOf(NotificationSettingsViewModel.OpenDeviceNotificationSettings::class.java)
    }

    @Test
    fun `given system app notifications are enabled, when view model is loaded, then expose enabled state`() =
        testBlocking {
            setup {
                whenever(wooNotificationBuilder.isNotificationsEnabled()).thenReturn(true)
            }

            val isAppNotificationsEnabled = viewModel.isAppNotificationsEnabled.captureValues().last()

            assertThat(isAppNotificationsEnabled).isTrue()
        }

    @Test
    fun `given system app notifications are disabled, when view model is loaded, then expose disabled state`() =
        testBlocking {
            setup {
                whenever(wooNotificationBuilder.isNotificationsEnabled()).thenReturn(false)
            }

            val isAppNotificationsEnabled = viewModel.isAppNotificationsEnabled.captureValues().last()

            assertThat(isAppNotificationsEnabled).isFalse()
        }

    @Test
    fun `when device notification settings may have changed, then update system app notification state`() =
        testBlocking {
            setup {
                whenever(wooNotificationBuilder.isNotificationsEnabled()).thenReturn(false, true)
            }

            viewModel.refreshNotificationSettings()
            val isAppNotificationsEnabled = viewModel.isAppNotificationsEnabled.captureValues().last()

            assertThat(isAppNotificationsEnabled).isTrue()
        }

    @Test
    fun `when device notification settings may have changed, then update cha ching sound state`() = testBlocking {
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(
                NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT,
                NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED
            )
        }

        viewModel.refreshNotificationSettings()
        val soundStatus = viewModel.newOrderNotificationSoundStatus.captureValues().last()

        assertThat(soundStatus).isEqualTo(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
    }

    @Test
    fun `when enable cha ching sound is clicked, then recreate notification channel`() = testBlocking {
        setup()

        viewModel.onEnableChaChingSoundClicked()

        verify(notificationChannelsHandler).recreateNotificationChannel(NotificationChannelType.NEW_ORDER)
    }

    @Test
    fun `when enable cha ching sound is clicked, then show success snackbar`() = testBlocking {
        setup()

        val event = viewModel.event.runAndCaptureValues {
            viewModel.onEnableChaChingSoundClicked()
        }.last()

        assertThat(event).matches {
            it is Event.ShowActionStringSnackbar &&
                it.message == resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar) &&
                it.actionText == resourceProvider.getString(R.string.cha_ching_sound_succcess_snackbar_action)
        }
    }

    @Test
    fun `when enable cha ching sound is clicked and sound is restored, then track fix as restored`() = testBlocking {
        setup()

        viewModel.onEnableChaChingSoundClicked()

        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_SOURCE to "settings",
                AnalyticsTracker.KEY_RESULT to AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_RESTORED
            )
        )
    }

    @Test
    fun `given cha ching sound is still off after turning it on, when enable is clicked, then show settings fallback`() =
        testBlocking {
            setup {
                whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
                    .thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
                with(notificationChannelsHandler) {
                    whenever(NotificationChannelType.NEW_ORDER.getChannelId()).thenReturn("order-1")
                }
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.onEnableChaChingSoundClicked()
            }

            verify(analyticsTracker).track(
                AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_FIX_TAPPED,
                mapOf(
                    AnalyticsTracker.KEY_SOURCE to "settings",
                    AnalyticsTracker.KEY_RESULT to AnalyticsTracker.VALUE_NEW_ORDER_SOUND_FIX_FAILED
                )
            )
            assertThat(viewModel.newOrderNotificationSoundStatus.captureValues().last())
                .isEqualTo(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
            assertThat(events).noneMatch { it is Event.ShowActionStringSnackbar }
            val fallbackDialog = events.last() as Event.ShowDialog
            assertThat(fallbackDialog.titleId).isEqualTo(R.string.cha_ching_sound_fallback_dialog_title)

            val settingsEvents = viewModel.event.runAndCaptureValues {
                checkNotNull(fallbackDialog.positiveBtnAction).onClick(null, 0)
            }

            assertThat(settingsEvents.last())
                .isEqualTo(NotificationSettingsViewModel.OpenNotificationChannelSettings(channelId = "order-1"))
        }

    @Test
    fun `when test sound is clicked, then show test notification`() = testBlocking {
        setup()

        val event = viewModel.event.runAndCaptureValues {
            viewModel.onEnableChaChingSoundClicked()
        }.last()
        (event as Event.ShowActionStringSnackbar).action.onClick(null)

        verify(showTestNotification).invoke(
            title = resourceProvider.getString(R.string.cha_ching_sound_test_notification_title),
            message = resourceProvider.getString(R.string.cha_ching_sound_test_notification_message),
            channelType = NotificationChannelType.NEW_ORDER,
            dismissDelay = 10.seconds
        )
    }
}
