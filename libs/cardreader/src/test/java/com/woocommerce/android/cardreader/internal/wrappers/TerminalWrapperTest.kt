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
import org.assertj.core.api.Assertions.assertThatThrownBy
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
    private val result = argumentCaptor<PaymentIntentCallback>()

    private val wrapper = TerminalWrapper { terminal }

    @Test
    fun `given collection before server preparation, when collecting, then updates the server payment intent`() =
        testBlocking {
            // GIVEN
            val config = argumentCaptor<CollectPaymentIntentConfiguration>()
            whenever(terminal.collectPaymentMethod(any(), result.capture(), config.capture())).thenReturn(command)

            // WHEN
            val collecting = async { wrapper.collectPaymentMethod(intent) }
            result.firstValue.onSuccess(intent)

            // THEN
            assertThat(config.firstValue.updatePaymentIntent).isTrue()
            assertThat(collecting.await()).isSameAs(intent)
        }

    @Test
    fun `given waiting collection, when asked to stop, then the collection stays observed until Stripe cancels it`() =
        testBlocking {
            // GIVEN
            givenProcessStarted(PaymentStatus.WAITING_FOR_INPUT)
            val collecting = async { runCatching { wrapper.processPaymentIntent(intent) } }

            // WHEN
            val isRequested = wrapper.cancelPaymentWaitingForInput()

            // THEN
            assertThat(isRequested).isTrue()
            verify(command).cancel(any())
            assertThat(collecting.isCompleted).isFalse()

            // WHEN
            val canceled = TerminalException(TerminalErrorCode.CANCELED, "cancelled")
            result.firstValue.onFailure(canceled)

            // THEN
            assertThat(collecting.await().exceptionOrNull()).isSameAs(canceled)
        }

    @Test
    fun `given Stripe refuses to stop, when the payment succeeds, then the collection returns its result`() =
        testBlocking {
            // GIVEN
            givenProcessStarted(PaymentStatus.WAITING_FOR_INPUT)
            doAnswer {
                it.getArgument<Callback>(0).onFailure(TerminalException(TerminalErrorCode.CANCEL_FAILED, "busy"))
            }.whenever(command).cancel(any())
            val collecting = async { wrapper.processPaymentIntent(intent) }

            // WHEN
            val isRequested = wrapper.cancelPaymentWaitingForInput()
            result.firstValue.onSuccess(intent)

            // THEN
            assertThat(isRequested).isTrue()
            assertThat(collecting.await()).isSameAs(intent)
        }

    @Test
    fun `given processing collection, when asked to stop, then the SDK command continues`() = testBlocking {
        // GIVEN
        givenProcessStarted(PaymentStatus.PROCESSING)
        val collecting = async { wrapper.processPaymentIntent(intent) }

        // WHEN
        val isRequested = wrapper.cancelPaymentWaitingForInput()

        // THEN
        assertThat(isRequested).isFalse()
        verify(command, never()).cancel(any())
        result.firstValue.onSuccess(intent)
        assertThat(collecting.await()).isSameAs(intent)
    }

    @Test
    fun `given completed collection, when asked to stop, then a finished command is not cancelled`() = testBlocking {
        // GIVEN
        givenProcessStarted(PaymentStatus.WAITING_FOR_INPUT)
        val collecting = async { wrapper.processPaymentIntent(intent) }
        result.firstValue.onSuccess(intent)
        collecting.await()

        // WHEN
        val isRequested = wrapper.cancelPaymentWaitingForInput()

        // THEN
        assertThat(isRequested).isFalse()
        verify(command, never()).cancel(any())
    }

    @Test
    fun `given command completes between checks, when asked to stop, then no cancellation request is reported`() =
        testBlocking {
            // GIVEN
            givenProcessStarted(PaymentStatus.WAITING_FOR_INPUT)
            val collecting = async { runCatching { wrapper.processPaymentIntent(intent) } }
            whenever(command.isCompleted).thenReturn(false, true)

            // WHEN
            val isRequested = wrapper.cancelPaymentWaitingForInput()
            val canceled = TerminalException(TerminalErrorCode.CANCELED, "cancelled")
            result.firstValue.onFailure(canceled)

            // THEN
            verify(command, never()).cancel(any())
            assertThat(collecting.await().exceptionOrNull()).isSameAs(canceled)
            assertThat(isRequested).isFalse()
        }

    @Test
    fun `given collection in progress, when its coroutine is cancelled, then the SDK command is cancelled`() =
        testBlocking {
            // GIVEN
            givenProcessStarted(PaymentStatus.PROCESSING)
            val collecting = async { wrapper.processPaymentIntent(intent) }

            // WHEN
            collecting.cancel()

            // THEN
            verify(command).cancel(any())
        }

    @Test
    fun `given cancelled coroutine, when Stripe fails to cancel, then the failure is rethrown as Stripe's extensions do`() =
        testBlocking {
            // GIVEN
            givenProcessStarted(PaymentStatus.PROCESSING)
            val collecting = async { wrapper.processPaymentIntent(intent) }
            collecting.cancel()
            val cancellation = argumentCaptor<Callback>()
            verify(command).cancel(cancellation.capture())
            val failure = TerminalException(TerminalErrorCode.CANCEL_FAILED, "busy")

            // WHEN / THEN
            assertThatThrownBy { cancellation.firstValue.onFailure(failure) }.isSameAs(failure)
        }

    @Test
    fun `given Stripe reports twice, when collecting, then only the first result is used`() = testBlocking {
        // GIVEN
        givenProcessStarted(PaymentStatus.WAITING_FOR_INPUT)
        val collecting = async { wrapper.processPaymentIntent(intent) }

        // WHEN
        result.firstValue.onSuccess(intent)
        result.firstValue.onFailure(TerminalException(TerminalErrorCode.CANCELED, "cancelled"))

        // THEN
        assertThat(collecting.await()).isSameAs(intent)
    }

    private fun givenProcessStarted(status: PaymentStatus) {
        whenever(terminal.processPaymentIntent(any(), any(), any(), result.capture())).thenReturn(command)
        whenever(terminal.paymentStatus).thenReturn(status)
    }
}
