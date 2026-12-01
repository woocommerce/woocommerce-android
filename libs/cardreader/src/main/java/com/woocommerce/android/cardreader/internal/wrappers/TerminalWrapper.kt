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
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReader
import com.woocommerce.android.cardreader.connection.CardReaderImpl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Injectable wrapper for Stripe's Terminal object.
 */
internal class TerminalWrapper(
    private val logWrapper: LogWrapper,
    private val terminal: () -> Terminal = Terminal::getInstance,
) {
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
        terminal().discoverReaders(config)

    suspend fun connectToReader(
        reader: Reader,
        configuration: ConnectionConfiguration
    ): Reader = terminal().connectReader(reader, configuration)

    suspend fun connectToMobile(
        reader: Reader,
        configuration: ConnectionConfiguration.TapToPayConnectionConfiguration
    ): Reader = terminal().connectReader(reader, configuration)

    suspend fun disconnectReader() = terminal().disconnectReader()

    fun clearCachedCredentials() {
        terminal().clearCachedCredentials()
    }

    suspend fun createPaymentIntent(params: PaymentIntentParameters): PaymentIntent =
        terminal().createPaymentIntent(params, null)

    suspend fun retrievePaymentIntent(clientSecret: String): PaymentIntent =
        suspendCancellableCoroutine { cont ->
            terminal().retrievePaymentIntent(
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

    @Volatile private var collection: Cancelable? = null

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
            CollectPaymentIntentConfiguration.Builder().updatePaymentIntent(true).build(),
        )
    }

    private suspend fun collect(start: (PaymentIntentCallback) -> Cancelable): PaymentIntent {
        var command: Cancelable? = null
        try {
            return suspendCancellableCoroutine { continuation ->
                command = start(object : PaymentIntentCallback {
                    override fun onSuccess(paymentIntent: PaymentIntent) {
                        continuation.resume(paymentIntent)
                    }

                    override fun onFailure(e: TerminalException) {
                        continuation.resumeWithException(e)
                    }
                })
                collection = command
                val activeCommand = command
                continuation.invokeOnCancellation {
                    activeCommand.takeUnless { it.isCompleted }?.cancel(object : Callback {
                        override fun onSuccess() = Unit
                        override fun onFailure(e: TerminalException) {
                            logWrapper.e("CardReader", "Failed to cancel the collection: ${e.errorCode}")
                        }
                    })
                }
            }
        } finally {
            if (collection === command) collection = null
        }
    }

    suspend fun cancelPaymentWaitingForInput(): Boolean {
        val command = collection ?: return false
        if (command.isCompleted || terminal().paymentStatus != PaymentStatus.WAITING_FOR_INPUT) return false
        return suspendCancellableCoroutine { continuation ->
            command.cancel(object : Callback {
                override fun onSuccess() {
                    continuation.resume(true)
                }

                override fun onFailure(e: TerminalException) {
                    continuation.resume(false)
                }
            })
        }
    }

    suspend fun confirmPaymentIntent(paymentIntent: PaymentIntent): PaymentIntent =
        terminal().confirmPaymentIntent(
            paymentIntent,
            ConfirmPaymentIntentConfiguration.Builder().build()
        )

    suspend fun cancelPayment(paymentIntent: PaymentIntent): PaymentIntent =
        terminal().cancelPaymentIntent(paymentIntent)

    suspend fun processRefund(
        refundParameters: ProcessRefundParameters,
        refundConfiguration: CollectRefundConfiguration
    ): Refund = terminal().processRefund(refundParameters, refundConfiguration)

    fun installSoftwareUpdate() = terminal().installAvailableUpdate()

    fun getConnectedReader(): CardReader? = terminal().connectedReader?.let { CardReaderImpl(it) }

    fun setupSimulator(
        useInterac: Boolean,
        useEftpos: Boolean,
    ) {
        terminal().simulatorConfiguration = SimulatorConfiguration(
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
    ): ReaderSupportResult = terminal().supportsReadersOfType(deviceType, discoveryConfiguration)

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

        terminal().setTapToPayUxConfiguration(uxConfig)
    }
}
