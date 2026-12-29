package com.woocommerce.android.cardreader.remote

import com.stripe.stripeterminal.external.models.TerminalErrorCode
import com.stripe.stripeterminal.external.models.TerminalException
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderDiscoveryEvents
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.internal.CardReaderBaseUnitTest
import com.woocommerce.android.cardreader.payments.CreatePaymentIntentResult
import com.woocommerce.android.cardreader.payments.PaymentIntentCanceledException
import com.woocommerce.android.cardreader.payments.RetrieveAndCollectResult
import com.woocommerce.android.cardreader.remote.CardReaderRemoteMessage.ConnectRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal
import java.net.SocketTimeoutException

@ExperimentalCoroutinesApi
class CardReaderRemoteSessionTest : CardReaderBaseUnitTest() {

    private val cardReaderManager: CardReaderManager = mock()
    private val logWrapper: LogWrapper = mock()

    @Test
    fun `given ConnectRequest arrives, when reader connect succeeds, then state transitions to WaitingForPayment`() =
        testBlocking {
            // GIVEN
            val reader: CardReader = mock { on { id } doReturn "reader-serial" }
            whenever(
                cardReaderManager.discoverReaders(any(), any())
            ).thenReturn(flowOf(CardReaderDiscoveryEvents.ReadersFound(listOf(reader))))

            val connection: CardReaderRemoteConnection = mock()
            val session = aSession()
            stubReaderStatus(CardReaderStatus.Connected(reader))

            // WHEN
            session.handleMessage(
                message = ConnectRequest(
                    requestId = "req-1",
                    connectionToken = "tok",
                    locationId = STORE_LOCATION_ID,
                ),
                accepted = connection,
                collectQueue = CardReaderRemoteCollectQueue(this, logWrapper),
            )

            // THEN
            assertThat(session.state.value)
                .isInstanceOf(CardReaderRemoteSessionState.WaitingForPayment::class.java)
            verify(cardReaderManager).startConnectionToReader(reader, STORE_LOCATION_ID)
        }

    @Test
    fun `given a collect waits for a card, when the tablet cancels it, then the collect is cancelled`() = testBlocking {
        // GIVEN
        val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
        val collectWasCancelled = stubCollectThatWaitsForCard()
        val loop = launch { aSession().runProtocolLoop(aConnection(messages)) }
        messages.send(aConnectRequest(STORE_LOCATION_ID))
        messages.send(aCollectRequest("collect-1"))

        // WHEN
        messages.send(CardReaderRemoteMessage.CancelPayment("collect-1"))

        // THEN
        assertThat(collectWasCancelled.isCompleted).isTrue()
        messages.close()
        loop.join()
    }

    @Test
    fun `given a collect waits for a card, when the tablet cancels another one, then the collect keeps waiting`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val collectWasCancelled = stubCollectThatWaitsForCard()
            val loop = launch { aSession().runProtocolLoop(aConnection(messages)) }
            messages.send(aConnectRequest(STORE_LOCATION_ID))
            messages.send(aCollectRequest("collect-1"))

            // WHEN
            messages.send(CardReaderRemoteMessage.CancelPayment("collect-0"))

            // THEN
            assertThat(collectWasCancelled.isCompleted).isFalse()
            messages.close()
            loop.join()
        }

    @Test
    fun `given a collect waits for a card, when the tablet disconnects, then the collect is cancelled`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val collectWasCancelled = stubCollectThatWaitsForCard()
            val loop = launch { aSession().runProtocolLoop(aConnection(messages)) }
            messages.send(aConnectRequest(STORE_LOCATION_ID))
            messages.send(aCollectRequest("collect-1"))

            // WHEN
            messages.close()
            loop.join()

            // THEN
            assertThat(collectWasCancelled.isCompleted).isTrue()
        }

    @Test
    fun `given the card read is canceled on the phone, when collecting, then the tablet gets canceled with the stripe code`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val connection = aConnection(messages)
            val session = aSession()
            stubCollectThatFails(TerminalErrorCode.CANCELED)
            val rejections = mutableListOf<CardReaderRemoteSession.PaymentRejection>()
            val rejectionsJob = launch { session.paymentRejections.toList(rejections) }
            val loop = launch { session.runProtocolLoop(connection) }

            // WHEN
            messages.send(aConnectRequest(STORE_LOCATION_ID))
            messages.send(aCollectRequest("collect-1"))

            // THEN
            val error = sentErrorMessage(connection)
            assertThat(error.requestId).isEqualTo("collect-1")
            assertThat(error.code).isEqualTo("canceled")
            assertThat(error.stripeErrorCode).isEqualTo("CANCELED")
            assertThat(rejections.single().error).isEqualTo(CardReaderRemoteError.Canceled)
            assertThat(rejections.single().stripeErrorCode).isEqualTo("CANCELED")
            messages.close()
            loop.join()
            rejectionsJob.cancel()
        }

    @Test
    fun `given the card read times out on the phone, when collecting, then the tablet gets card read timed out`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val connection = aConnection(messages)
            stubCollectThatFails(TerminalErrorCode.CARD_READ_TIMED_OUT)
            val loop = launch { aSession().runProtocolLoop(connection) }

            // WHEN
            messages.send(aConnectRequest(STORE_LOCATION_ID))
            messages.send(aCollectRequest("collect-1"))

            // THEN
            val error = sentErrorMessage(connection)
            assertThat(error.code).isEqualTo("card_read_timed_out")
            assertThat(error.stripeErrorCode).isEqualTo("CARD_READ_TIMED_OUT")
            messages.close()
            loop.join()
        }

    @Test
    fun `given the tablet sends another location, when it connects, then it is rejected before the reader is used`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val connection = aConnection(messages)
            stubConnectedReader()
            val loop = launch { aSession().runProtocolLoop(connection) }

            // WHEN
            messages.send(aConnectRequest("another-location"))

            // THEN
            assertThat(sentErrorMessage(connection).code).isEqualTo("connect_failed")
            verify(cardReaderManager, never()).startConnectionToReader(any(), any())
            messages.close()
            loop.join()
        }

    @Test
    fun `given stripe refuses the reader, when the tablet connects, then the tablet gets connect failed`() =
        testBlocking {
            // GIVEN
            val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            val connection = aConnection(messages)
            stubConnectedReader()
            stubReaderStatus(CardReaderStatus.NotConnected(errorMessage = "invalid token"))
            val loop = launch { aSession().runProtocolLoop(connection) }

            // WHEN
            messages.send(aConnectRequest(STORE_LOCATION_ID))

            // THEN
            assertThat(sentErrorMessage(connection).code).isEqualTo("connect_failed")
            messages.close()
            loop.join()
        }

    @Test
    fun `given the tablet did not connect, when it asks for a payment, then no payment is created`() = testBlocking {
        // GIVEN
        val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
        val connection = aConnection(messages)
        val loop = launch { aSession().runProtocolLoop(connection) }

        // WHEN
        messages.send(aCollectRequest("collect-1"))

        // THEN
        assertThat(sentErrorMessage(connection).code).isEqualTo("collect_failed")
        verify(cardReaderManager, never()).createPaymentIntent(any())
        messages.close()
        loop.join()
    }

    @Test
    fun `given a connected tablet timed out, when the next one asks for a payment, then it is rejected`() =
        testBlocking {
            // GIVEN
            stubConnectedReader()
            val timedOutMessages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            timedOutMessages.send(aConnectRequest(STORE_LOCATION_ID))
            timedOutMessages.close(SocketTimeoutException("Read timed out"))
            val nextMessages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
            nextMessages.send(aCollectRequest("collect-1"))
            val nextConnection = aConnection(nextMessages)
            val connections = ArrayDeque(listOf(aConnection(timedOutMessages), nextConnection))
            val server: CardReaderRemoteTlsServer = mock {
                on { fingerprint } doReturn "AB4F"
                on { acceptOne() } doSuspendableAnswer {
                    connections.removeFirstOrNull() ?: awaitCancellation()
                }
            }
            val nsd: CardReaderRemoteNsd = mock {
                on { advertise(any(), any(), any(), any(), anyOrNull(), any()) } doReturn
                    CardReaderRemoteNsdRegistration("service") {}
            }
            val session = aSession(tlsServerFactory = { server }, nsdFactory = { nsd })

            // WHEN
            session.start(this, siteHash = "site", siteUrlHash = null, deviceId = "device")
            runCurrent()

            // THEN
            assertThat(sentErrorMessage(nextConnection).code).isEqualTo("collect_failed")
            verify(cardReaderManager, never()).createPaymentIntent(any())
            session.stop()
        }

    @Test
    fun `given the tablet disconnected during a payment, when it asks for it again, then the payment intent is reused`() =
        testBlocking {
            // GIVEN
            stubCollectThatWaitsForCard()
            val session = aSession()
            collectAndDisconnect(session, aCollectRequest("collect-1"))

            // WHEN
            collectAndDisconnect(session, aCollectRequest("collect-2", amount = BigDecimal("1.00")))

            // THEN
            verify(cardReaderManager, times(1)).createPaymentIntent(any())
            verify(cardReaderManager, times(2)).retrieveAndCollectPayment(eq("secret"), any())
        }

    @Test
    fun `given a payment failed, when the tablet retries it, then the payment intent is reused`() = testBlocking {
        // GIVEN
        stubCollectThatFails(TerminalErrorCode.CARD_READ_TIMED_OUT)
        val session = aSession()

        // WHEN
        collectAndDisconnect(session, aCollectRequest("collect-1"), aCollectRequest("collect-2"))

        // THEN
        verify(cardReaderManager, times(1)).createPaymentIntent(any())
        verify(cardReaderManager, times(2)).retrieveAndCollectPayment(eq("secret"), any())
    }

    @Test
    fun `given the payment intent was canceled, when the tablet retries, then a new payment intent is created`() =
        testBlocking {
            // GIVEN
            stubCollectThatFails(PaymentIntentCanceledException())

            // WHEN
            collectAndDisconnect(aSession(), aCollectRequest("collect-1"), aCollectRequest("collect-2"))

            // THEN
            verify(cardReaderManager, times(2)).createPaymentIntent(any())
        }

    @Test
    fun `given a previous payment, when the tablet asks for a different one, then a new payment intent is created`() =
        testBlocking {
            // GIVEN
            val previous = aCollectRequest("collect-1")
            val differentPayments = listOf(
                previous.copy(orderId = 2L),
                previous.copy(amount = BigDecimal.TEN),
                previous.copy(currency = "CAD"),
                previous.copy(siteUrl = "https://another.store"),
            )
            stubCollectThatFails(TerminalErrorCode.CARD_READ_TIMED_OUT)

            differentPayments.forEach { different ->
                clearInvocations(cardReaderManager)

                // WHEN
                collectAndDisconnect(aSession(), previous, different.copy(requestId = "collect-2"))

                // THEN
                verify(cardReaderManager, times(2)).createPaymentIntent(any())
            }
        }

    private suspend fun CoroutineScope.collectAndDisconnect(
        session: CardReaderRemoteSession,
        vararg requests: CardReaderRemoteMessage.CollectPaymentRequest,
    ) {
        val messages = Channel<CardReaderRemoteMessage>(Channel.UNLIMITED)
        val loop = launch { session.runProtocolLoop(aConnection(messages)) }
        messages.send(aConnectRequest(STORE_LOCATION_ID))
        requests.forEach { messages.send(it) }
        messages.close()
        loop.join()
    }

    private suspend fun stubConnectedReader() {
        val reader: CardReader = mock { on { id } doReturn "reader-serial" }
        whenever(cardReaderManager.discoverReaders(any(), any()))
            .thenReturn(flowOf(CardReaderDiscoveryEvents.ReadersFound(listOf(reader))))
        stubReaderStatus(CardReaderStatus.Connected(reader))
    }

    private fun stubReaderStatus(status: CardReaderStatus) {
        whenever(cardReaderManager.readerStatus).thenReturn(MutableStateFlow(status))
    }

    private suspend fun sentErrorMessage(connection: CardReaderRemoteConnection): CardReaderRemoteMessage.ErrorMessage {
        val sent = argumentCaptor<CardReaderRemoteMessage>()
        verify(connection, atLeastOnce()).send(sent.capture())
        return sent.allValues.filterIsInstance<CardReaderRemoteMessage.ErrorMessage>().single()
    }

    private suspend fun stubCollectThatFails(code: TerminalErrorCode) {
        val exception: TerminalException = mock { on { errorCode } doReturn code }
        stubCollectThatFails(exception)
    }

    private suspend fun stubCollectThatFails(exception: Exception) {
        stubConnectedReader()
        whenever(cardReaderManager.createPaymentIntent(any()))
            .thenReturn(CreatePaymentIntentResult.Success(paymentIntentId = "pi", clientSecret = "secret"))
        whenever(cardReaderManager.retrieveAndCollectPayment(any(), any()))
            .thenReturn(RetrieveAndCollectResult.Failed(exception))
    }

    private suspend fun stubCollectThatWaitsForCard(): CompletableDeferred<Unit> {
        stubConnectedReader()
        val cancelled = CompletableDeferred<Unit>()
        whenever(cardReaderManager.createPaymentIntent(any()))
            .thenReturn(CreatePaymentIntentResult.Success(paymentIntentId = "pi", clientSecret = "secret"))
        whenever(cardReaderManager.retrieveAndCollectPayment(any(), any())).doSuspendableAnswer {
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        return cancelled
    }

    private fun aConnection(messages: Channel<CardReaderRemoteMessage>): CardReaderRemoteConnection = mock {
        on { receive() } doReturn messages.receiveAsFlow()
    }

    private fun aSession(
        tlsServerFactory: CardReaderRemoteSession.TlsServerFactory = mock(),
        nsdFactory: CardReaderRemoteSession.NsdFactory = mock(),
    ) = CardReaderRemoteSession(
        context = mock(),
        cardReaderManager = cardReaderManager,
        logWrapper = logWrapper,
        storeLocationProvider = { STORE_LOCATION_ID },
        tlsServerFactory = tlsServerFactory,
        nsdFactory = nsdFactory,
    )

    private fun aConnectRequest(locationId: String) = ConnectRequest(
        requestId = "connect-1",
        connectionToken = "tok",
        locationId = locationId,
    )

    private fun aCollectRequest(
        requestId: String,
        amount: BigDecimal = BigDecimal.ONE,
    ) = CardReaderRemoteMessage.CollectPaymentRequest(
        requestId = requestId,
        paymentDescription = "desc",
        statementDescriptorRaw = null,
        orderId = 1L,
        amount = amount,
        currency = "USD",
        customerEmail = null,
        isPluginCanSendReceipt = false,
        customerName = null,
        storeName = null,
        siteUrl = null,
        orderKey = null,
        feeAmount = null,
        countryCode = "US",
        cardPresentCaptureMethod = null,
        terminalPaymentPreparation = null,
    )

    private companion object {
        const val STORE_LOCATION_ID = "loc-xyz"
    }
}
