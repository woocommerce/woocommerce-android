package com.woocommerce.android.cardreader.internal

import android.app.Application
import com.stripe.stripeterminal.external.models.DeviceType
import com.stripe.stripeterminal.external.models.DiscoveryConfiguration
import com.stripe.stripeterminal.external.models.ReaderSupportResult
import com.stripe.stripeterminal.log.LogLevel
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderDiscoveryEvents
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.CardReaderTypesToDiscover
import com.woocommerce.android.cardreader.connection.CompositeConnectionTokenProvider
import com.woocommerce.android.cardreader.connection.TapToPaySupportResult
import com.woocommerce.android.cardreader.internal.connection.ConnectionManager
import com.woocommerce.android.cardreader.internal.connection.TerminalListenerImpl
import com.woocommerce.android.cardreader.internal.firmware.SoftwareUpdateManager
import com.woocommerce.android.cardreader.internal.payments.InteracRefundManager
import com.woocommerce.android.cardreader.internal.payments.PaymentManager
import com.woocommerce.android.cardreader.internal.wrappers.TerminalWrapper
import com.woocommerce.android.cardreader.payments.CardInteracRefundStatus
import com.woocommerce.android.cardreader.payments.CardPaymentStatus
import com.woocommerce.android.cardreader.payments.CreatePaymentIntentResult
import com.woocommerce.android.cardreader.payments.PaymentData
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.cardreader.payments.RefundConfig
import com.woocommerce.android.cardreader.payments.RefundParams
import com.woocommerce.android.cardreader.payments.RetrieveAndCollectResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch

/**
 * Implementation of CardReaderManager using StripeTerminalSDK.
 */
@Suppress("LongParameterList")
internal class CardReaderManagerImpl(
    private var application: Application,
    private val terminal: TerminalWrapper,
    private val tokenProvider: CompositeConnectionTokenProvider,
    private val logWrapper: LogWrapper,
    private val paymentManager: PaymentManager,
    private val interacRefundManager: InteracRefundManager,
    private val connectionManager: ConnectionManager,
    private val softwareUpdateManager: SoftwareUpdateManager,
    private val terminalListener: TerminalListenerImpl,
) : CardReaderManager {
    companion object {
        private const val TAG = "CardReaderManager"
    }

    override val initialized: Boolean
        get() {
            return terminal.isInitialized()
        }

    override val readerStatus = terminalListener.readerStatus

    override val softwareUpdateStatus = connectionManager.softwareUpdateStatus

    override val softwareUpdateAvailability = connectionManager.softwareUpdateAvailability

    override val batteryStatus = connectionManager.batteryStatus

    override val displayBluetoothCardReaderMessages = connectionManager.displayBluetoothCardReaderMessages

    override val connectionTokenProvider: CompositeConnectionTokenProvider = tokenProvider

    override fun initialize(
        useInterac: Boolean,
        useEftpos: Boolean,
        isDebug: Boolean
    ) {
        if (!terminal.isInitialized()) {
            terminal.getLifecycleObserver().onCreate(application)

            val logLevel = if (isDebug) LogLevel.VERBOSE else LogLevel.ERROR

            initStripeTerminal(logLevel)

            terminal.setupSimulator(useInterac, useEftpos)
        } else {
            logWrapper.w(TAG, "CardReaderManager is already initialized")
        }
    }

    override fun reinitializeSimulatedTerminal(
        useInterac: Boolean,
        useEftpos: Boolean,
    ) {
        terminal.setupSimulator(useInterac, useEftpos)
    }

    override fun discoverReaders(
        isSimulated: Boolean,
        cardReaderTypesToDiscover: CardReaderTypesToDiscover,
    ): Flow<CardReaderDiscoveryEvents> {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        return connectionManager.discoverReaders(isSimulated, cardReaderTypesToDiscover)
    }

    override fun setupTapToPayUx(config: CardReaderManager.TapToPayUxConfig) {
        connectionManager.setupTapToPayUx(config)
    }

    override fun isTapToPaySupportedOnDevice(isSimulated: Boolean): TapToPaySupportResult {
        if (!terminal.isInitialized()) return TapToPaySupportResult.TerminalNotInitialized
        val result = terminal.supportsReadersOfType(
            DeviceType.TAP_TO_PAY_DEVICE,
            DiscoveryConfiguration.TapToPayDiscoveryConfiguration(isSimulated),
        )
        return when (result) {
            is ReaderSupportResult.Supported -> TapToPaySupportResult.Supported
            is ReaderSupportResult.NotSupported ->
                TapToPaySupportResult.NotSupported(result.error.message.orEmpty())
        }
    }

    override suspend fun startConnectionToReader(cardReader: CardReader, locationId: String) {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        connectionManager.startConnectionToReader(cardReader, locationId)
    }

    override suspend fun disconnectReader(): Boolean {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        if (terminal.getConnectedReader() == null) {
            // Don't clobber Reconnecting — that's a legit transient state where Stripe's
            // auto-reconnect is in flight and connectedReader is null by design.
            if (terminalListener.readerStatus.value is CardReaderStatus.Connected) {
                terminalListener.updateReaderStatus(CardReaderStatus.NotConnected())
            }
            return false
        }
        return connectionManager.disconnectReader()
    }

    override fun cancelReconnection() {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        connectionManager.cancelReconnection()
    }

    override suspend fun collectPayment(paymentInfo: PaymentInfo): Flow<CardPaymentStatus> {
        resetBluetoothDisplayMessage()
        // WooPayments stores in Canada and Australia may need to prepare Interac and eftpos payments on the server,
        // so PaymentManager collects every card there in a separate step and reports it itself.
        val collectsCardSeparately =
            paymentInfo.terminalPaymentPreparation != PaymentInfo.TerminalPaymentPreparation.NONE
        val cardCollectedEvents = if (collectsCardSeparately) emptyFlow() else terminalListener.cardCollectedEvents
        return paymentManager.acceptPayment(paymentInfo).withReaderEvents(cardCollectedEvents)
    }

    override suspend fun createPaymentIntent(paymentInfo: PaymentInfo): CreatePaymentIntentResult {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        return paymentManager.createPaymentIntentOnly(paymentInfo)
    }

    override suspend fun retrieveAndCollectPayment(
        clientSecret: String,
        paymentInfo: PaymentInfo
    ): RetrieveAndCollectResult {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        resetBluetoothDisplayMessage()
        return paymentManager.retrieveAndCollectPayment(clientSecret, paymentInfo)
    }

    override suspend fun refundInteracPayment(
        refundParams: RefundParams,
        refundConfig: RefundConfig
    ): Flow<CardInteracRefundStatus> {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        resetBluetoothDisplayMessage()
        return interacRefundManager.refundInteracPayment(refundParams, refundConfig)
    }

    private fun resetBluetoothDisplayMessage() {
        connectionManager.resetBluetoothCardReaderDisplayMessage()
    }

    override suspend fun retryCollectPayment(orderId: Long, paymentData: PaymentData): Flow<CardPaymentStatus> =
        paymentManager.retryPayment(orderId, paymentData).withReaderEvents(terminalListener.cardCollectedEvents)

    private fun Flow<CardPaymentStatus>.withReaderEvents(
        cardCollectedEvents: Flow<Unit>
    ): Flow<CardPaymentStatus> = channelFlow {
        val inputRequests = launch(start = CoroutineStart.UNDISPATCHED) {
            connectionManager.readerInputRequests.collect { send(CardPaymentStatus.WaitingForInput) }
        }
        val cardCollected = launch(start = CoroutineStart.UNDISPATCHED) {
            cardCollectedEvents.take(1).collect { send(CardPaymentStatus.CardCollected) }
        }
        this@withReaderEvents.collect { send(it) }
        inputRequests.cancel()
        cardCollected.cancel()
    }.buffer(Channel.RENDEZVOUS)

    override fun cancelPayment(paymentData: PaymentData) = paymentManager.cancelPayment(paymentData)

    private fun initStripeTerminal(logLevel: LogLevel) {
        terminal.initTerminal(application, logLevel, tokenProvider, terminalListener)
    }

    override suspend fun startAsyncSoftwareUpdate() {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        softwareUpdateManager.startAsyncSoftwareUpdate()
    }

    override suspend fun clearCachedCredentials() {
        if (!terminal.isInitialized()) error("Terminal not initialized")
        terminal.clearCachedCredentials()
    }

    override fun cancelOngoingFirmwareUpdate() {
        softwareUpdateManager.cancelOngoingFirmwareUpdate()
    }
}
