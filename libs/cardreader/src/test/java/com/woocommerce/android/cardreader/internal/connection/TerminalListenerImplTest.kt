package com.woocommerce.android.cardreader.internal.connection

import com.stripe.stripeterminal.external.models.ConnectionStatus
import com.stripe.stripeterminal.external.models.PaymentStatus
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
class TerminalListenerImplTest {
    private val logWrapper: LogWrapper = mock()

    private val listener = TerminalListenerImpl(logWrapper)

    @Test
    fun `when reader disconnects, then not connected status emitted`() {
        listener.onConnectionStatusChange(ConnectionStatus.NOT_CONNECTED)

        assertThat(listener.readerStatus.value).isEqualTo(CardReaderStatus.NotConnected())
    }

    @Test
    fun `when reader disconnected, then not connected status emitted`() {
        listener.onConnectionStatusChange(ConnectionStatus.NOT_CONNECTED)

        assertThat(listener.readerStatus.value).isEqualTo(CardReaderStatus.NotConnected())
    }

    @Test
    fun `when update reader status with not connected, then not connected status emitted`() {
        val newStatus = CardReaderStatus.NotConnected()

        listener.updateReaderStatus(newStatus)

        assertThat(listener.readerStatus.value).isEqualTo(newStatus)
    }

    @Test
    fun `when update reader status with connecting, then connecting status emitted`() {
        val newStatus = CardReaderStatus.Connecting

        listener.updateReaderStatus(newStatus)

        assertThat(listener.readerStatus.value).isEqualTo(newStatus)
    }

    @Test
    fun `when update reader status with connected, then connected status emitted`() {
        val newStatus = CardReaderStatus.Connected(mock())

        listener.updateReaderStatus(newStatus)

        assertThat(listener.readerStatus.value).isEqualTo(newStatus)
    }

    @Test
    fun `when payment status goes through a whole payment, then card collected emitted once on processing`() = runTest {
        // GIVEN
        val events = mutableListOf<Unit>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { listener.cardCollectedEvents.toList(events) }

        // WHEN
        listener.onPaymentStatusChange(PaymentStatus.WAITING_FOR_INPUT)
        val eventsBeforeProcessing = events.size
        listener.onPaymentStatusChange(PaymentStatus.PROCESSING)
        listener.onPaymentStatusChange(PaymentStatus.READY)

        // THEN
        assertThat(eventsBeforeProcessing).isZero()
        assertThat(events).hasSize(1)
        collector.cancel()
    }
}
