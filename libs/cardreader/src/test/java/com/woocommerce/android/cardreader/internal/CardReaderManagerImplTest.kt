package com.woocommerce.android.cardreader.internal

import android.app.Application
import com.stripe.stripeterminal.external.models.DeviceType
import com.stripe.stripeterminal.external.models.DiscoveryConfiguration
import com.stripe.stripeterminal.external.models.ReaderSupportResult
import com.stripe.stripeterminal.external.models.TerminalErrorCode
import com.stripe.stripeterminal.external.models.TerminalException
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.CardReaderTypesToDiscover
import com.woocommerce.android.cardreader.connection.CompositeConnectionTokenProvider
import com.woocommerce.android.cardreader.connection.ReaderType
import com.woocommerce.android.cardreader.connection.TapToPaySupportResult
import com.woocommerce.android.cardreader.internal.connection.ConnectionManager
import com.woocommerce.android.cardreader.internal.connection.TerminalListenerImpl
import com.woocommerce.android.cardreader.internal.firmware.SoftwareUpdateManager
import com.woocommerce.android.cardreader.internal.payments.InteracRefundManager
import com.woocommerce.android.cardreader.internal.payments.PaymentManager
import com.woocommerce.android.cardreader.internal.wrappers.TerminalApplicationDelegateWrapper
import com.woocommerce.android.cardreader.internal.wrappers.TerminalWrapper
import com.woocommerce.android.cardreader.payments.CardPaymentStatus
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.cardreader.payments.RefundConfig
import com.woocommerce.android.cardreader.payments.RefundParams
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalStateException
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal

@Suppress("DoNotMockDataClass")
@ExperimentalCoroutinesApi
class CardReaderManagerImplTest : CardReaderBaseUnitTest() {
    private lateinit var cardReaderManager: CardReaderManagerImpl
    private val terminalApplicationDelegateWrapper: TerminalApplicationDelegateWrapper = mock()
    private val terminalWrapper: TerminalWrapper = mock {
        on { getLifecycleObserver() }.thenReturn(terminalApplicationDelegateWrapper)
    }
    private val tokenProvider: CompositeConnectionTokenProvider = mock()
    private val application: Application = mock()
    private val logWrapper: LogWrapper = mock()
    private val paymentManager: PaymentManager = mock()
    private val interacRefundManager: InteracRefundManager = mock()
    private val connectionManager: ConnectionManager = mock()
    private val softwareUpdateManager: SoftwareUpdateManager = mock()
    private val terminalListener: TerminalListenerImpl = mock {
        on { readerStatus }.thenReturn(MutableStateFlow(CardReaderStatus.NotConnected()))
        on { cardCollectedEvents }.thenReturn(MutableSharedFlow())
    }

    private val supportedReaders =
        CardReaderTypesToDiscover.SpecificReaders.ExternalReaders(
            listOf(ReaderType.ExternalReader.Chipper2X, ReaderType.ExternalReader.StripeM2)
        )

    private val locationId = "locationId"

    private val useInterac = false
    private val useEftpos = false

    @Before
    fun setUp() {
        cardReaderManager = CardReaderManagerImpl(
            application,
            terminalWrapper,
            tokenProvider,
            logWrapper,
            paymentManager,
            interacRefundManager,
            connectionManager,
            softwareUpdateManager,
            terminalListener,
        )
    }

    @Test
    fun `given terminal not initialized, when isTapToPaySupportedOnDevice, then TerminalNotInitialized returned`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        val result = cardReaderManager.isTapToPaySupportedOnDevice(false)

        assertThat(result).isEqualTo(TapToPaySupportResult.TerminalNotInitialized)
        verify(terminalWrapper, never()).supportsReadersOfType(any(), any())
    }

    @Test
    fun `given Stripe reports supported, when isTapToPaySupportedOnDevice, then Supported returned`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(true)
        whenever(terminalWrapper.supportsReadersOfType(any(), any()))
            .thenReturn(ReaderSupportResult.Supported)

        val result = cardReaderManager.isTapToPaySupportedOnDevice(false)

        assertThat(result).isEqualTo(TapToPaySupportResult.Supported)
    }

    @Test
    fun `given Stripe reports not supported, when isTapToPaySupportedOnDevice, then NotSupported returned`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(true)
        whenever(terminalWrapper.supportsReadersOfType(any(), any()))
            .thenReturn(
                ReaderSupportResult.NotSupported(
                    TerminalException(TerminalErrorCode.TAP_TO_PAY_UNSUPPORTED_DEVICE, "no TEE")
                )
            )

        val result = cardReaderManager.isTapToPaySupportedOnDevice(false)

        assertThat(result).isInstanceOf(TapToPaySupportResult.NotSupported::class.java)
        assertThat((result as TapToPaySupportResult.NotSupported).reason).isEqualTo("no TEE")
    }

    @Test
    fun `given simulated mode, when isTapToPaySupportedOnDevice, then ttp discovery config requests simulated`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(true)
        whenever(terminalWrapper.supportsReadersOfType(any(), any()))
            .thenReturn(ReaderSupportResult.Supported)

        cardReaderManager.isTapToPaySupportedOnDevice(true)

        val configCaptor = argumentCaptor<DiscoveryConfiguration>()
        verify(terminalWrapper).supportsReadersOfType(eq(DeviceType.TAP_TO_PAY_DEVICE), configCaptor.capture())
        assertThat(configCaptor.firstValue).isInstanceOf(
            DiscoveryConfiguration.TapToPayDiscoveryConfiguration::class.java
        )
        assertThat((configCaptor.firstValue as DiscoveryConfiguration.TapToPayDiscoveryConfiguration).isSimulated)
            .isTrue
    }

    @Test
    fun `given application delegate, when manager gets initialized, then delegate calls on create`() {
        cardReaderManager.initialize(useInterac, useEftpos, false)

        verify(terminalApplicationDelegateWrapper).onCreate(application)
    }

    @Test
    fun `when terminal is initialized, then isInitialized returns true`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(true)

        assertThat(cardReaderManager.initialized).isTrue()
    }

    @Test
    fun `when terminal is not initialized, then isInitialized returns false`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        assertThat(cardReaderManager.initialized).isFalse()
    }

    @Test
    fun `given terminal not initialized, when init() invoked, then Terminal init() invoked`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        cardReaderManager.initialize(useInterac, useEftpos, false)

        verify(terminalWrapper).initTerminal(any(), any(), any(), any())
    }

    @Test
    fun `given terminal initialized, when init() invoked, then Terminal init() not invoked`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(true)

        cardReaderManager.initialize(useInterac, useEftpos, false)

        verify(terminalWrapper, never()).initTerminal(any(), any(), any(), any())
    }

    @Test(expected = IllegalStateException::class)
    fun `given terminal not initialized, when reader discovery started, then exception is thrown`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        cardReaderManager.discoverReaders(true, supportedReaders)
    }

    @Test(expected = IllegalStateException::class)
    fun `given terminal not initialized, when connecting to reader started, then exception is thrown`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(false)

            cardReaderManager.startConnectionToReader(mock(), locationId)
        }

    @Test
    fun `given terminal not initialized when disconnect from reader, then exception is thrown`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        assertThatIllegalStateException().isThrownBy {
            testBlocking {
                cardReaderManager.disconnectReader()
            }
        }
    }

    @Test
    fun `given terminal initialized and no connected reader when disconnect from reader then return false`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)
            whenever(terminalWrapper.getConnectedReader()).thenReturn(null)

            assertThat(cardReaderManager.disconnectReader()).isFalse()
        }

    @Test
    fun `given terminal initialized and connected reader and success when disconnect from reader then return true`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)
            whenever(terminalWrapper.getConnectedReader()).thenReturn(mock())
            whenever(connectionManager.disconnectReader()).thenReturn(true)

            assertThat(cardReaderManager.disconnectReader()).isTrue()
        }

    @Test
    fun `given terminal initialized and connected reader and fail when disconnect from reader then return false`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)
            whenever(terminalWrapper.getConnectedReader()).thenReturn(mock())
            whenever(connectionManager.disconnectReader()).thenReturn(false)

            assertThat(cardReaderManager.disconnectReader()).isFalse()
        }

    @Test(expected = IllegalStateException::class)
    fun `given terminal not initialized, when installing software update, then exception is thrown`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(false)

            cardReaderManager.startAsyncSoftwareUpdate()
        }

    @Test
    fun `given terminal is initialized, when installing software update, updateSoftware is called`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)

            cardReaderManager.startAsyncSoftwareUpdate()

            verify(softwareUpdateManager).startAsyncSoftwareUpdate()
        }

    @Test
    fun `when cancel ongoing update, then update manager called`() {
        cardReaderManager.cancelOngoingFirmwareUpdate()

        verify(softwareUpdateManager).cancelOngoingFirmwareUpdate()
    }

    @Test
    fun `when collect payment is initiated, then reset bluetooth card reader messages`() =
        testBlocking {
            cardReaderManager.collectPayment(mock())

            verify(connectionManager).resetBluetoothCardReaderDisplayMessage()
        }

    @Test
    fun `given reader asks for card input, when collecting payment, then WaitingForInput is emitted between statuses`() =
        testBlocking {
            // GIVEN
            val inputRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            whenever(connectionManager.readerInputRequests).thenReturn(inputRequests)
            whenever(paymentManager.acceptPayment(any())).thenReturn(
                flow {
                    emit(CardPaymentStatus.ProcessingPayment)
                    inputRequests.emit(Unit)
                    // Lets the forwarded input request reach the collector before the payment moves on
                    delay(1)
                    emit(CardPaymentStatus.PaymentCompleted("receiptUrl"))
                }
            )

            // WHEN
            val statuses = cardReaderManager.collectPayment(mock()).toList()

            // THEN
            assertThat(statuses).containsExactly(
                CardPaymentStatus.ProcessingPayment,
                CardPaymentStatus.WaitingForInput,
                CardPaymentStatus.PaymentCompleted("receiptUrl"),
            )
        }

    @Test
    fun `given reader asked for input before the payment started, when collecting payment, then WaitingForInput is not emitted`() =
        testBlocking {
            // GIVEN
            val inputRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            inputRequests.tryEmit(Unit)
            whenever(connectionManager.readerInputRequests).thenReturn(inputRequests)
            whenever(paymentManager.acceptPayment(any())).thenReturn(
                flow {
                    emit(CardPaymentStatus.ProcessingPayment)
                    emit(CardPaymentStatus.PaymentCompleted("receiptUrl"))
                }
            )

            // WHEN
            val statuses = cardReaderManager.collectPayment(mock()).toList()

            // THEN
            assertThat(statuses).containsExactly(
                CardPaymentStatus.ProcessingPayment,
                CardPaymentStatus.PaymentCompleted("receiptUrl"),
            )
        }

    @Test
    fun `given reader asks for card input, when retrying payment, then WaitingForInput is emitted`() =
        testBlocking {
            // GIVEN
            val inputRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            whenever(connectionManager.readerInputRequests).thenReturn(inputRequests)
            whenever(paymentManager.retryPayment(any(), any())).thenReturn(
                flow {
                    emit(CardPaymentStatus.ProcessingPayment)
                    inputRequests.emit(Unit)
                    // Lets the forwarded input request reach the collector before the payment moves on
                    delay(1)
                    emit(CardPaymentStatus.PaymentCompleted("receiptUrl"))
                }
            )

            // WHEN
            val statuses = cardReaderManager.retryCollectPayment(1L, mock()).toList()

            // THEN
            assertThat(statuses).contains(CardPaymentStatus.WaitingForInput)
            assertThat(statuses.last()).isEqualTo(CardPaymentStatus.PaymentCompleted("receiptUrl"))
        }

    @Test
    fun `given Stripe reports the card more than once, when collecting payment, then CardCollected is emitted once`() =
        testBlocking {
            // GIVEN
            givenStripeReportsCollectedCardTwice()

            // WHEN
            val statuses = cardReaderManager.collectPayment(
                paymentInfo(PaymentInfo.TerminalPaymentPreparation.NONE)
            ).toList()

            // THEN
            assertThat(statuses).containsExactly(
                CardPaymentStatus.ProcessingPayment,
                CardPaymentStatus.CardCollected,
                CardPaymentStatus.CapturingPayment,
            )
        }

    @Test
    fun `given Stripe reports the card more than once, when retrying payment, then CardCollected is emitted once`() =
        testBlocking {
            // GIVEN
            givenStripeReportsCollectedCardTwice()

            // WHEN
            val statuses = cardReaderManager.retryCollectPayment(1L, mock()).toList()

            // THEN
            assertThat(statuses).containsExactly(
                CardPaymentStatus.ProcessingPayment,
                CardPaymentStatus.CardCollected,
                CardPaymentStatus.CapturingPayment,
            )
        }

    @Test
    fun `given terminal payment preparation, when Stripe reports the card, then CardCollected is not emitted again`() =
        testBlocking {
            listOf(
                PaymentInfo.TerminalPaymentPreparation.CANADA_INTERAC,
                PaymentInfo.TerminalPaymentPreparation.AUSTRALIA_CARD_PRESENT,
            ).forEach { preparation ->
                // GIVEN
                givenStripeReportsCollectedCardTwice()

                // WHEN
                val statuses = cardReaderManager.collectPayment(paymentInfo(preparation)).toList()

                // THEN
                assertThat(statuses).describedAs(preparation.name).containsExactly(
                    CardPaymentStatus.ProcessingPayment,
                    CardPaymentStatus.CapturingPayment,
                )
            }
        }

    private fun paymentInfo(preparation: PaymentInfo.TerminalPaymentPreparation): PaymentInfo = mock {
        on { terminalPaymentPreparation }.thenReturn(preparation)
    }

    private fun givenStripeReportsCollectedCardTwice() {
        val cardCollectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val payment = flow {
            emit(CardPaymentStatus.ProcessingPayment)
            repeat(2) {
                cardCollectedEvents.emit(Unit)
                // Lets the forwarded event reach the collector before the payment moves on
                delay(1)
            }
            emit(CardPaymentStatus.CapturingPayment)
        }
        whenever(connectionManager.readerInputRequests).thenReturn(MutableSharedFlow())
        whenever(terminalListener.cardCollectedEvents).thenReturn(cardCollectedEvents)
        whenever(paymentManager.acceptPayment(any())).thenReturn(payment)
        whenever(paymentManager.retryPayment(any(), any())).thenReturn(payment)
    }

    // Interac Refund tests

    @Test
    fun `given terminal not initialized when interac refund, then exception is thrown`() {
        whenever(terminalWrapper.isInitialized()).thenReturn(false)

        assertThatIllegalStateException().isThrownBy {
            testBlocking {
                cardReaderManager.refundInteracPayment(mock(), mock())
            }
        }
    }

    @Test
    fun `when refund interac payment is initiated, then reset bluetooth card reader messages`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)
            cardReaderManager.refundInteracPayment(mock(), mock())

            verify(connectionManager).resetBluetoothCardReaderDisplayMessage()
        }

    @Test
    fun `when refund interac payment is initiated, then refund interac payment is called with correct params`() =
        testBlocking {
            whenever(terminalWrapper.isInitialized()).thenReturn(true)
            val refundParams = RefundParams(
                chargeId = "chargeId",
                amount = BigDecimal.TEN,
                currency = "USD"
            )
            val refundConfig = RefundConfig(enableCustomerCancellation = true)
            val captorParam = argumentCaptor<RefundParams>()
            val captorConfig = argumentCaptor<RefundConfig>()

            cardReaderManager.refundInteracPayment(refundParams, refundConfig)

            verify(interacRefundManager).refundInteracPayment(captorParam.capture(), captorConfig.capture())
            assertThat(captorParam.firstValue).isEqualTo(refundParams)
        }
}
