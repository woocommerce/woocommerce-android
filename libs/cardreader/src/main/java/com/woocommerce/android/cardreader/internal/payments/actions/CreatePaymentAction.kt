package com.woocommerce.android.cardreader.internal.payments.actions

import com.stripe.stripeterminal.external.models.CaptureMethod
import com.stripe.stripeterminal.external.models.CardPresentParameters
import com.stripe.stripeterminal.external.models.PaymentIntent
import com.stripe.stripeterminal.external.models.PaymentIntentParameters
import com.stripe.stripeterminal.external.models.PaymentMethodOptionsParameters
import com.stripe.stripeterminal.external.models.TerminalErrorCode
import com.stripe.stripeterminal.external.models.TerminalException
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.config.CardReaderConfigFactory
import com.woocommerce.android.cardreader.config.CardReaderConfigForSupportedCountry
import com.woocommerce.android.cardreader.internal.LOG_TAG
import com.woocommerce.android.cardreader.internal.payments.MetaDataKeys
import com.woocommerce.android.cardreader.internal.payments.PaymentUtils
import com.woocommerce.android.cardreader.internal.payments.actions.CreatePaymentAction.CreatePaymentStatus.Failure
import com.woocommerce.android.cardreader.internal.payments.actions.CreatePaymentAction.CreatePaymentStatus.Success
import com.woocommerce.android.cardreader.internal.wrappers.PaymentIntentParametersFactory
import com.woocommerce.android.cardreader.internal.wrappers.TerminalWrapper
import com.woocommerce.android.cardreader.payments.PaymentInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import com.stripe.stripeterminal.external.models.CardPresentCaptureMethod as StripeCardPresentCaptureMethod

internal class CreatePaymentAction(
    private val paymentIntentParametersFactory: PaymentIntentParametersFactory,
    private val terminal: TerminalWrapper,
    private val logWrapper: LogWrapper,
    private val cardReaderConfigFactory: CardReaderConfigFactory,
    private val paymentUtils: PaymentUtils,
    private val sdkCallScope: CoroutineScope,
) {
    private val sdkCreateMutex = Mutex()

    sealed class CreatePaymentStatus {
        data class Success(val paymentIntent: PaymentIntent) : CreatePaymentStatus()
        data class Failure(val exception: TerminalException) : CreatePaymentStatus()
    }

    suspend fun createPaymentIntent(paymentInfo: PaymentInfo): CreatePaymentStatus {
        return try {
            val paymentIntent = createPaymentIntentWithTimeout(createParams(paymentInfo))
            logWrapper.d(LOG_TAG, "Creating payment intent succeeded")
            Success(paymentIntent)
        } catch (e: TerminalException) {
            logWrapper.d(LOG_TAG, "Creating payment intent failed")
            Failure(e)
        }
    }

    // The SDK call can't be cancelled and the SDK runs one operation at a time. The lock is held until the SDK call
    // really ends, so retries don't pile up in the SDK queue behind a call that already timed out.
    private suspend fun createPaymentIntentWithTimeout(params: PaymentIntentParameters): PaymentIntent {
        val sdkCall = sdkCallScope.async { sdkCreateMutex.withLock { terminal.createPaymentIntent(params) } }
        return try {
            withTimeoutOrNull(CREATE_PAYMENT_TIMEOUT_MS) { sdkCall.await() }
                ?: throw TerminalException(TerminalErrorCode.REQUEST_TIMED_OUT, "Creating payment intent timed out")
        } finally {
            sdkCall.cancel()
        }
    }

    private fun createParams(paymentInfo: PaymentInfo): PaymentIntentParameters {
        val amountInSmallestCurrencyUnit = paymentUtils.convertToSmallestCurrencyUnit(
            paymentInfo.amount,
            paymentInfo.currency,
        )
        val cardReaderConfig = cardReaderConfigFactory.getCardReaderConfigFor(paymentInfo.countryCode)
            as CardReaderConfigForSupportedCountry
        val builder = paymentIntentParametersFactory.createBuilder(
            cardReaderConfig.paymentMethodTypes
        ).setDescription(paymentInfo.paymentDescription)
            .setAmount(amountInSmallestCurrencyUnit)
            .setCurrency(paymentInfo.currency)
            .setMetadata(createMetaData(paymentInfo))
            .setCaptureMethod(CaptureMethod.Manual)
        with(paymentInfo) {
            customerEmail?.takeIf { it.isNotEmpty() }?.let {
                if (!isPluginCanSendReceipt) builder.setReceiptEmail(it)
            }
            feeAmount?.let { builder.setApplicationFeeAmount(it) }
            cardPresentCaptureMethod?.let { builder.setPaymentMethodOptionsParameters(createPaymentMethodOptions(it)) }
            statementDescriptor.value?.takeIf { it.isNotEmpty() }?.let { builder.setStatementDescriptor(it) }
        }
        return builder.build()
    }

    private fun createPaymentMethodOptions(
        captureMethod: PaymentInfo.CardPresentCaptureMethod
    ): PaymentMethodOptionsParameters {
        val stripeCaptureMethod = when (captureMethod) {
            PaymentInfo.CardPresentCaptureMethod.MANUAL_PREFERRED -> StripeCardPresentCaptureMethod.ManualPreferred
        }
        val cardPresentParameters = CardPresentParameters.Builder()
            .setCaptureMethod(stripeCaptureMethod)
            .build()
        return PaymentMethodOptionsParameters.Builder()
            .setCardPresentParameters(cardPresentParameters)
            .build()
    }

    private fun createMetaData(paymentInfo: PaymentInfo): Map<String, String> {
        val map = mutableMapOf<String, String>()
        paymentInfo.storeName.takeUnless { it.isNullOrBlank() }
            ?.let { map[MetaDataKeys.STORE.key] = it }

        paymentInfo.customerName.takeUnless { it.isNullOrBlank() }
            ?.let { map[MetaDataKeys.CUSTOMER_NAME.key] = it }

        paymentInfo.customerEmail.takeUnless { it.isNullOrBlank() }
            ?.let { map[MetaDataKeys.CUSTOMER_EMAIL.key] = it }

        paymentInfo.siteUrl.takeUnless { it.isNullOrBlank() }
            ?.let { map[MetaDataKeys.SITE_URL.key] = it }

        paymentInfo.orderKey.takeUnless { it.isNullOrBlank() }
            ?.let { map[MetaDataKeys.ORDER_KEY.key] = it }

        val connectedReader = terminal.getConnectedReader()
        if (connectedReader != null) {
            val readerId = connectedReader.id
            if (readerId == null) {
                logWrapper.e(LOG_TAG, "collecting payment with reader without serial number")
            } else {
                map[MetaDataKeys.READER_ID.key] = readerId
            }

            map[MetaDataKeys.READER_MODEL.key] = connectedReader.type
        } else {
            logWrapper.e(LOG_TAG, "collecting payment with connected reader which is null")
        }

        map[MetaDataKeys.ORDER_ID.key] = paymentInfo.orderId.toString()
        map[MetaDataKeys.PLATFORM.key] = PLATFORM

        // TODO cardreader Needs to be fixed when we add support for recurring payments
        map[MetaDataKeys.PAYMENT_TYPE.key] = MetaDataKeys.PaymentTypes.SINGLE.key

        paymentInfo.channel?.let {
            map[MetaDataKeys.CHANNEL.key] = it.value
        }

        return map
    }

    companion object {
        private const val PLATFORM = "android"
        private const val CREATE_PAYMENT_TIMEOUT_MS = 30_000L
    }
}
