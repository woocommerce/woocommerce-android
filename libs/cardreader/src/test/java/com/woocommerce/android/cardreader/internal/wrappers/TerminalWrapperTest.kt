package com.woocommerce.android.cardreader.internal.wrappers

import com.stripe.stripeterminal.Terminal
import com.stripe.stripeterminal.external.callable.Callback
import com.stripe.stripeterminal.external.callable.Cancelable
import com.stripe.stripeterminal.external.callable.PaymentIntentCallback
import com.stripe.stripeterminal.external.models.CollectPaymentIntentConfiguration
import com.stripe.stripeterminal.external.models.PaymentIntent
import com.stripe.stripeterminal.external.models.PaymentStatus
import com.stripe.stripeterminal.external.models.TerminalErrorCode
import com.stripe.stripeterminal.external.models.TerminalException
import com.woocommerce.android.cardreader.internal.CardReaderBaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalWrapperTest : CardReaderBaseUnitTest() {
    private val terminal: Terminal = mock()
    private val command: Cancelable = mock()

    @Suppress("DoNotMockDataClass") // Stripe's PaymentIntent constructor is internal.
    private val intent: PaymentIntent = mock()

    private val wrapper = TerminalWrapper(mock()) { terminal }

    @Test
    fun `given collection before server preparation, when collecting, then updates the server payment intent`() = testBlocking {
        val config = argumentCaptor<CollectPaymentIntentConfiguration>()
        val callback = argumentCaptor<PaymentIntentCallback>()
        whenever(terminal.collectPaymentMethod(any(), callback.capture(), config.capture())).thenReturn(command)
        val collecting = async { wrapper.collectPaymentMethod(intent) }

        assertThat(config.firstValue.updatePaymentIntent).isTrue()
        callback.firstValue.onSuccess(intent)
        assertThat(collecting.await()).isSameAs(intent)
    }

    @Test
    fun `given waiting collection, when cancelling, then success waits for SDK confirmation`() = testBlocking {
        whenever(terminal.processPaymentIntent(any(), any(), any(), any())).thenReturn(command)
        whenever(terminal.paymentStatus).thenReturn(PaymentStatus.WAITING_FOR_INPUT)
        val collecting = async { wrapper.processPaymentIntent(intent) }
        val cancellation = async { wrapper.cancelPaymentWaitingForInput() }
        val callback = argumentCaptor<Callback>()
        verify(command).cancel(callback.capture())
        assertThat(cancellation.isCompleted).isFalse()

        callback.firstValue.onSuccess()

        assertThat(cancellation.await()).isTrue()
        whenever(command.isCompleted).thenReturn(true)
        collecting.cancel()
    }

    @Test
    fun `given processing collection, when cancelling, then SDK command continues`() = testBlocking {
        whenever(terminal.processPaymentIntent(any(), any(), any(), any())).thenReturn(command)
        whenever(terminal.paymentStatus).thenReturn(PaymentStatus.PROCESSING)
        val collecting = async { wrapper.processPaymentIntent(intent) }

        assertThat(wrapper.cancelPaymentWaitingForInput()).isFalse()
        verify(command, never()).cancel(any())
        whenever(command.isCompleted).thenReturn(true)
        collecting.cancel()
    }

    @Test
    fun `given SDK rejects cancellation, when cancelling, then does not report success`() = testBlocking {
        whenever(terminal.processPaymentIntent(any(), any(), any(), any())).thenReturn(command)
        whenever(terminal.paymentStatus).thenReturn(PaymentStatus.WAITING_FOR_INPUT)
        doAnswer {
            it.getArgument<Callback>(0).onFailure(TerminalException(TerminalErrorCode.CANCEL_FAILED, "busy"))
        }.whenever(command).cancel(any())
        val collecting = async { wrapper.processPaymentIntent(intent) }

        assertThat(wrapper.cancelPaymentWaitingForInput()).isFalse()
        whenever(command.isCompleted).thenReturn(true)
        collecting.cancel()
    }

    @Test
    fun `given completed command, when cancelling, then does not cancel a later payment`() = testBlocking {
        val callbacks = argumentCaptor<PaymentIntentCallback>()
        whenever(terminal.processPaymentIntent(any(), any(), any(), callbacks.capture())).thenReturn(command)
        val collecting = async { wrapper.processPaymentIntent(intent) }
        callbacks.firstValue.onSuccess(intent)
        collecting.await()

        assertThat(wrapper.cancelPaymentWaitingForInput()).isFalse()
        verify(command, never()).cancel(any())
    }
}
