package com.woocommerce.android.cardreader.internal.wrappers

import android.app.Application
import androidx.annotation.RequiresPermission
import com.stripe.stripeterminal.Terminal
import com.stripe.stripeterminal.external.callable.Callback
import com.stripe.stripeterminal.external.callable.Cancelable
import com.stripe.stripeterminal.external.callable.ConnectionTokenProvider
import com.stripe.stripeterminal.external.callable.PaymentIntentCallback
import com.stripe.stripeterminal.external.callable.TerminalListener
import com.stripe.stripeterminal.external.models.CollectPaymentIntentConfiguration
import com.stripe.stripeterminal.external.models.CollectRefundConfiguration
import com.stripe.stripeterminal.external.models.ConfirmPaymentIntentConfiguration
import com.stripe.stripeterminal.external.models.ConnectionConfiguration
import com.stripe.stripeterminal.external.models.DeviceType
import com.stripe.stripeterminal.external.models.DiscoveryConfiguration
import com.stripe.stripeterminal.external.models.LocaleConfig
import com.stripe.stripeterminal.external.models.PaymentIntent
import com.stripe.stripeterminal.external.models.PaymentIntentParameters
import com.stripe.stripeterminal.external.models.PaymentStatus
import com.stripe.stripeterminal.external.models.ProcessRefundParameters
import com.stripe.stripeterminal.external.models.Reader
import com.stripe.stripeterminal.external.models.ReaderSupportResult
import com.stripe.stripeterminal.external.models.Refund
import com.stripe.stripeterminal.external.models.SimulatedCard
import com.stripe.stripeterminal.external.models.SimulatedCardType
import com.stripe.stripeterminal.external.models.SimulatorConfiguration
import com.stripe.stripeterminal.external.models.TapToPayUxConfiguration
import com.stripe.stripeterminal.external.models.TapToPayUxConfiguration.Color
import com.stripe.stripeterminal.external.models.TerminalException
import com.stripe.stripeterminal.ktx.cancelPaymentIntent
import com.stripe.stripeterminal.ktx.confirmPaymentIntent
import com.stripe.stripeterminal.ktx.connectReader
import com.stripe.stripeterminal.ktx.createPaymentIntent
import com.stripe.stripeterminal.ktx.disconnectReader
import com.stripe.stripeterminal.ktx.discoverReaders
import com.stripe.stripeterminal.ktx.processRefund
import com.stripe.stripeterminal.log.LogLevel
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderImpl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Injectable wrapper for Stripe's Terminal object.
 */
internal class TerminalWrapper(
    private val terminal: () -> Terminal = Terminal::getInstance,
) {
    @Volatile private var collection: Cancelable? = null

    fun isInitialized() = Terminal.isInitialized()
    fun getLifecycleObserver() = TerminalApplicationDelegateWrapper()
    fun initTerminal(
        application: Application,
        logLevel: LogLevel,
        tokenProvider: ConnectionTokenProvider,
        listener: TerminalListener
    ) = Terminal.init(
        application,
        logLevel,
        tokenProvider,
        listener,
        null,
        LocaleConfig.CardLanguagePreferenceIfAvailable
    )

    @RequiresPermission(
        anyOf = [
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION"
        ],
    )
    fun discoverReaders(config: DiscoveryConfiguration): Flow<List<Reader>> =
        Terminal.getInstance().discoverReaders(config)

    suspend fun connectToReader(
        reader: Reader,
        configuration: ConnectionConfiguration
    ): Reader = Terminal.getInstance().connectReader(reader, configuration)

    suspend fun connectToMobile(
        reader: Reader,
        configuration: ConnectionConfiguration.TapToPayConnectionConfiguration
    ): Reader = Terminal.getInstance().connectReader(reader, configuration)

    suspend fun disconnectReader() = Terminal.getInstance().disconnectReader()

    fun clearCachedCredentials() {
        Terminal.getInstance().clearCachedCredentials()
    }

    suspend fun createPaymentIntent(params: PaymentIntentParameters): PaymentIntent =
        Terminal.getInstance().createPaymentIntent(params, null)

    suspend fun retrievePaymentIntent(clientSecret: String): PaymentIntent =
        suspendCancellableCoroutine { cont ->
            Terminal.getInstance().retrievePaymentIntent(
                clientSecret,
                object : PaymentIntentCallback {
                    override fun onSuccess(paymentIntent: PaymentIntent) {
                        cont.resume(paymentIntent)
                    }

                    override fun onFailure(e: TerminalException) {
                        cont.resumeWithException(e)
                    }
                }
            )
        }

    suspend fun processPaymentIntent(paymentIntent: PaymentIntent): PaymentIntent = collect { callback ->
        terminal().processPaymentIntent(
            paymentIntent,
            CollectPaymentIntentConfiguration.Builder().build(),
            ConfirmPaymentIntentConfiguration.Builder().build(),
            callback,
        )
    }

    suspend fun collectPaymentMethod(paymentIntent: PaymentIntent): PaymentIntent = collect { callback ->
        terminal().collectPaymentMethod(
            paymentIntent,
            callback,
            CollectPaymentIntentConfiguration.Builder()
                .updatePaymentIntent(true)
                .build(),
        )
    }

    // Stripe's coroutine extensions hide the command. It is kept so a waiting collection can be asked to
    // stop while this call still receives the result. Cancelling the coroutine behaves as the extensions do:
    // it cancels the command and rethrows a failed cancellation.
    private suspend fun collect(start: (PaymentIntentCallback) -> Cancelable): PaymentIntent {
        var command: Cancelable? = null
        try {
            return suspendCancellableCoroutine { continuation ->
                val isResumed = AtomicBoolean(false)
                val started = start(object : PaymentIntentCallback {
                    override fun onSuccess(paymentIntent: PaymentIntent) {
                        if (isResumed.compareAndSet(false, true)) continuation.resume(paymentIntent)
                    }

                    override fun onFailure(e: TerminalException) {
                        if (isResumed.compareAndSet(false, true)) continuation.resumeWithException(e)
                    }
                })
                command = started
                collection = started
                continuation.invokeOnCancellation { started.cancelUnlessCompleted { throw it } }
            }
        } finally {
            if (collection === command) collection = null
        }
    }

    /**
     * Asks the reader to stop a collection that still waits for a card. Returns whether the request was made.
     * The collection reports the outcome itself: a cancelled error, or its result when the reader refuses.
     */
    fun cancelPaymentWaitingForInput(): Boolean {
        val command = collection?.takeUnless { it.isCompleted } ?: return false
        if (terminal().paymentStatus != PaymentStatus.WAITING_FOR_INPUT) return false
        return command.cancelUnlessCompleted { /* The collection continues and reports its own result. */ }
    }

    private fun Cancelable.cancelUnlessCompleted(onFailure: (TerminalException) -> Unit): Boolean {
        if (isCompleted) return false
        cancel(object : Callback {
            override fun onSuccess() = Unit
            override fun onFailure(e: TerminalException) = onFailure(e)
        })
        return true
    }

    suspend fun confirmPaymentIntent(paymentIntent: PaymentIntent): PaymentIntent =
        Terminal.getInstance().confirmPaymentIntent(
            paymentIntent,
            ConfirmPaymentIntentConfiguration.Builder().build()
        )

    suspend fun cancelPayment(paymentIntent: PaymentIntent): PaymentIntent =
        Terminal.getInstance().cancelPaymentIntent(paymentIntent)

    suspend fun processRefund(
        refundParameters: ProcessRefundParameters,
        refundConfiguration: CollectRefundConfiguration
    ): Refund = Terminal.getInstance().processRefund(refundParameters, refundConfiguration)

    fun installSoftwareUpdate() = Terminal.getInstance().installAvailableUpdate()

    fun getConnectedReader(): CardReader? = Terminal.getInstance().connectedReader?.let { CardReaderImpl(it) }

    fun setupSimulator(
        useInterac: Boolean,
        useEftpos: Boolean,
    ) {
        Terminal.getInstance().simulatorConfiguration = SimulatorConfiguration(
            simulatedCard = SimulatedCard(
                when {
                    useEftpos -> SimulatedCardType.EFTPOS_AU_DEBIT
                    useInterac -> SimulatedCardType.INTERAC
                    else -> SimulatedCardType.VISA
                }
            )
        )
    }

    fun supportsReadersOfType(
        deviceType: DeviceType,
        discoveryConfiguration: DiscoveryConfiguration,
    ): ReaderSupportResult = Terminal.getInstance().supportsReadersOfType(deviceType, discoveryConfiguration)

    fun setupTapToPayUx(config: CardReaderManager.TapToPayUxConfig) {
        val uxConfig = TapToPayUxConfiguration.Builder()
            .tapZone(TapToPayUxConfiguration.TapZone.Default)
            .colorScheme(
                TapToPayUxConfiguration.ColorScheme.Builder()
                    .primary(Color.Resource(config.primaryColor))
                    .success(Color.Resource(config.successColor))
                    .error(Color.Resource(config.errorColor))
                    .build()
            )
            .theme(
                if (config.isDarkMode) {
                    TapToPayUxConfiguration.Theme.DARK
                } else {
                    TapToPayUxConfiguration.Theme.LIGHT
                }
            )
            .build()

        Terminal.getInstance().setTapToPayUxConfiguration(uxConfig)
    }
}
