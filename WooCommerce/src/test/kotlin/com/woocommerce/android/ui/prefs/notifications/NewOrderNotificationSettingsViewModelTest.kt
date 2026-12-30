package com.woocommerce.android.ui.prefs.notifications

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.notifications.NotificationChannelsHandler
import com.woocommerce.android.ui.products.ParameterRepository
import com.woocommerce.android.ui.products.models.SiteParameters
import com.woocommerce.android.util.getOrAwaitValue
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class NewOrderNotificationSettingsViewModelTest : BaseUnitTest() {
    private val parameterRepository: ParameterRepository = mock()
    private val notificationChannelsHandler: NotificationChannelsHandler = mock()
    private val orderNotificationSoundFixHandler: OrderNotificationSoundFixHandler = mock()
    private lateinit var viewModel: NewOrderNotificationSettingsViewModel

    private fun setup(prepareMocks: () -> Unit = {}) {
        parameterRepository.stub {
            on { getParameters() } doReturn SiteParameters(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFormattingParameters = null,
                weightUnit = null,
                dimensionUnit = null,
                gmtOffset = 0f
            )
        }
        whenever(notificationChannelsHandler.checkNewOrderNotificationSound())
            .thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT)
        whenever(
            orderNotificationSoundFixHandler.fix(
                source = eq(OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS),
                coroutineScope = any(),
                triggerEvent = any()
            )
        ).thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT)
        prepareMocks()
        viewModel = NewOrderNotificationSettingsViewModel(
            savedStateHandle = SavedStateHandle(),
            parameterRepository = parameterRepository,
            notificationChannelsHandler = notificationChannelsHandler,
            orderNotificationSoundFixHandler = orderNotificationSoundFixHandler,
        )
    }

    @Test
    fun `when view is loaded, then expose currency symbol`() = testBlocking {
        setup()

        assertThat(viewModel.viewState.getOrAwaitValue().currencySymbol).isEqualTo("$")
    }

    @Test
    fun `given cha ching sound is modified, when view is loaded, then expose modified state`() = testBlocking {
        val status = NotificationChannelsHandler.NewOrderNotificationSoundStatus.SOUND_MODIFIED
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(status)
        }

        assertThat(viewModel.viewState.getOrAwaitValue().newOrderNotificationSoundStatus)
            .isEqualTo(status)
    }

    @Test
    fun `when notification settings are refreshed, then update cha ching sound state`() = testBlocking {
        setup {
            whenever(notificationChannelsHandler.checkNewOrderNotificationSound()).thenReturn(
                NotificationChannelsHandler.NewOrderNotificationSoundStatus.DEFAULT,
                NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED
            )
        }

        viewModel.refreshNotificationSettings()

        assertThat(viewModel.viewState.getOrAwaitValue().newOrderNotificationSoundStatus)
            .isEqualTo(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
    }

    @Test
    fun `when enable cha ching sound is clicked, then fix sound from new order settings`() = testBlocking {
        setup()

        viewModel.onEnableChaChingSoundClicked()

        verify(orderNotificationSoundFixHandler).fix(
            source = eq(OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS),
            coroutineScope = eq(viewModel),
            triggerEvent = any()
        )
    }

    @Test
    fun `when enable cha ching sound is clicked, then expose sound status returned by fix handler`() = testBlocking {
        setup {
            whenever(
                orderNotificationSoundFixHandler.fix(
                    source = eq(OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS),
                    coroutineScope = any(),
                    triggerEvent = any()
                )
            ).thenReturn(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
        }

        viewModel.onEnableChaChingSoundClicked()

        assertThat(viewModel.viewState.getOrAwaitValue().newOrderNotificationSoundStatus)
            .isEqualTo(NotificationChannelsHandler.NewOrderNotificationSoundStatus.DISABLED)
    }

    @Test
    fun `when enable cha ching sound is clicked, then forward events triggered by fix handler`() = testBlocking {
        setup {
            whenever(
                orderNotificationSoundFixHandler.fix(
                    source = eq(OrderNotificationSoundFixHandler.Source.NEW_ORDER_SETTINGS),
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
