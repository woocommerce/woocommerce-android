package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsViewModelTest : BaseUnitTest() {
    private val notificationChannelsHandler: NotificationChannelsHandler = mock()
    private val wooNotificationBuilder: WooNotificationBuilder = mock()
    private val orderNotificationSoundFixHandler: OrderNotificationSoundFixHandler = mock()
    private lateinit var viewModel: NotificationSettingsViewModel

    fun setup(prepareMocks: () -> Unit = {}) {
        whenever(wooNotificationBuilder.isNotificationsEnabled()).thenReturn(true)
        whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
            .thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT)
        whenever(
            orderNotificationSoundFixHandler.fix(
                source = eq(OrderNotificationSoundFixHandler.Source.SETTINGS),
                coroutineScope = any(),
                triggerEvent = any()
            )
        ).thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT)
        prepareMocks()
        viewModel = NotificationSettingsViewModel(
            savedStateHandle = SavedStateHandle(),
            notificationChannelsHandler = notificationChannelsHandler,
            wooNotificationBuilder = wooNotificationBuilder,
            orderNotificationSoundFixHandler = orderNotificationSoundFixHandler,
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
    fun `when enable cha ching sound is clicked, then fix sound from settings`() = testBlocking {
        setup()

        viewModel.onEnableChaChingSoundClicked()

        verify(orderNotificationSoundFixHandler).fix(
            source = eq(OrderNotificationSoundFixHandler.Source.SETTINGS),
            coroutineScope = eq(viewModel),
            triggerEvent = any()
        )
    }

    @Test
    fun `when enable cha ching sound is clicked, then expose sound status returned by fix handler`() = testBlocking {
        setup {
            whenever(
                orderNotificationSoundFixHandler.fix(
                    source = eq(OrderNotificationSoundFixHandler.Source.SETTINGS),
                    coroutineScope = any(),
                    triggerEvent = any()
                )
            ).thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
        }

        viewModel.onEnableChaChingSoundClicked()

        val soundStatus = viewModel.newOrderNotificationSoundStatus.captureValues().last()
        assertThat(soundStatus).isEqualTo(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
    }

    @Test
    fun `when enable cha ching sound is clicked, then forward events triggered by fix handler`() = testBlocking {
        setup {
            whenever(
                orderNotificationSoundFixHandler.fix(
                    source = eq(OrderNotificationSoundFixHandler.Source.SETTINGS),
                    coroutineScope = any(),
                    triggerEvent = any()
                )
            ).doAnswer { invocation ->
                @Suppress("UNCHECKED_CAST")
                val triggerEvent = invocation.arguments[2] as (Event) -> Unit
                triggerEvent(Event.Exit)
                NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT
            }
        }

        val events = viewModel.event.runAndCaptureValues {
            viewModel.onEnableChaChingSoundClicked()
        }

        assertThat(events.last()).isEqualTo(Event.Exit)
    }
}
