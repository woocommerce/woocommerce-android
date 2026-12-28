package com.woocommerce.android.ui.woopos.cardreader.remote

import android.os.Parcelable
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.CardReaderStore
import com.woocommerce.android.cardreader.CardReaderStore.CapturePaymentResponse
import com.woocommerce.android.cardreader.describeWithCauses
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardPaymentStatusErrorType
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.PaymentMethodType
import com.woocommerce.android.cardreader.payments.PaymentInfo
import com.woocommerce.android.cardreader.payments.StatementDescriptor
import com.woocommerce.android.cardreader.remote.CardReaderRemoteConnectionLostException
import com.woocommerce.android.cardreader.remote.CardReaderRemoteError
import com.woocommerce.android.cardreader.remote.CollectPaymentOutcome
import com.woocommerce.android.di.PointOfSaleMode
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderHelper
import com.woocommerce.android.ui.payments.cardreader.payment.TerminalPaymentIntentConfig
import com.woocommerce.android.ui.payments.cardreader.payment.TerminalPaymentPreparationResolver
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptHelper
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.CardReaderTransport
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.TAP_TO_PAY_READER_MODEL
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.delay
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.store.WooCommerceStore
import javax.inject.Inject

class WooPosRemoteReaderPaymentFlow @Inject constructor(
    private val cardReaderStore: CardReaderStore,
    private val remoteReaderSession: WooPosRemoteReaderSession,
    private val selectedSite: SelectedSite,
    private val cardReaderPaymentOrderHelper: CardReaderPaymentOrderHelper,
    private val paymentReceiptHelper: PaymentReceiptHelper,
    private val wooStore: WooCommerceStore,
    private val orderRepository: OrderDetailRepository,
    private val resourceProvider: ResourceProvider,
    private val logger: WooPosLogWrapper,
    private val errorMapper: WooPosRemoteReaderErrorMapper,
    private val trackingInfoKeeper: CardReaderTrackingInfoKeeper,
    @PointOfSaleMode private val paymentsFlowTracker: PaymentsFlowTracker,
    private val appPrefs: AppPrefs = AppPrefs,
) {
    private val terminalPaymentPreparationResolver = TerminalPaymentPreparationResolver(appPrefs)

    suspend fun collect(order: Order, onCaptureStarting: suspend () -> Unit = {}): Result {
        trackingInfoKeeper.setCurrency(order.currency)
        trackingInfoKeeper.setPaymentMethodType(PaymentMethodType.UNKNOWN.stringRepresentation)
        trackingInfoKeeper.setCardReaderModel(TAP_TO_PAY_READER_MODEL)
        trackingInfoKeeper.setTransport(CardReaderTransport.WIFI_LAN.value)
        return collectInternal(order, onCaptureStarting).also { track(order, it) }
    }

    suspend fun confirmPayment(order: Order, payment: UnconfirmedPayment): Result {
        val result = when (val captureResult = capture(order.id, payment)) {
            Result.Completed -> captureResult
            is Result.Unconfirmed -> checkOrder(order.id, unpaid = captureResult, unreachable = captureResult)
            is Result.Failed -> checkOrder(
                orderId = order.id,
                unpaid = captureResult,
                unreachable = Result.Unconfirmed(payment, captureResult.errorDescription),
            )
        }
        track(order, result)
        return result
    }

    private suspend fun checkOrder(orderId: Long, unpaid: Result, unreachable: Result): Result {
        val order = orderRepository.fetchOrderById(orderId)
        return when {
            order == null -> unreachable
            order.isOrderPaid -> Result.Completed
            else -> unpaid
        }
    }

    private suspend fun track(order: Order, result: Result) {
        when (result) {
            Result.Completed -> paymentsFlowTracker.trackPaymentSucceeded(order)
            is Result.Failed -> paymentsFlowTracker.trackPaymentFailed(
                errorMessage = result.errorDescription,
                errorType = result.errorType,
                stripeErrorCode = result.stripeErrorCode,
            )
            is Result.Unconfirmed -> paymentsFlowTracker.trackPaymentFailed(result.errorDescription)
        }
    }

    private suspend fun collectInternal(order: Order, onCaptureStarting: suspend () -> Unit): Result {
        if (isSimulatedReaderConnected()) {
            return simulatePayment(onCaptureStarting)
        }

        val site = selectedSite.get()
        val countryCode = wooStore.getStoreCountryCode(site) ?: run {
            logger.e("Remote payment aborted: store country code unavailable")
            return Result.Failed(genericFailureMessage(), "store_country_code_unavailable")
        }

        val paymentInfo = PaymentInfo(
            paymentDescription = cardReaderPaymentOrderHelper.getPaymentDescription(order),
            statementDescriptor = StatementDescriptor(
                appPrefs.getCardReaderStatementDescriptor(
                    localSiteId = site.id,
                    remoteSiteId = site.siteId,
                    selfHostedSiteId = site.selfHostedSiteId,
                )
            ),
            orderId = order.id,
            amount = order.total,
            currency = order.currency,
            orderKey = order.orderKey,
            customerEmail = order.billingAddress.email.ifEmpty { null },
            isPluginCanSendReceipt = paymentReceiptHelper.isPluginCanSendReceipt(site),
            customerName = "${order.billingAddress.firstName} ${order.billingAddress.lastName}"
                .trim()
                .ifBlank { null },
            storeName = site.name.ifEmpty { null },
            siteUrl = site.url.ifEmpty { null },
            countryCode = countryCode,
            feeAmount = TerminalPaymentIntentConfig.calculateApplicationFeeInCents(
                countryCode = countryCode,
                orderTotal = order.total,
                currencyCode = order.currency,
            ),
            channel = PaymentInfo.PaymentChannel.Pos,
            cardPresentCaptureMethod = TerminalPaymentIntentConfig.cardPresentCaptureMethod(countryCode),
            terminalPaymentPreparation = terminalPaymentPreparationResolver.resolve(
                countryCode = countryCode,
                site = site,
            ),
        )

        return collectRemotePayment(order.id, paymentInfo, onCaptureStarting)
    }

    private suspend fun collectRemotePayment(
        orderId: Long,
        paymentInfo: PaymentInfo,
        onCaptureStarting: suspend () -> Unit,
    ): Result {
        return when (val outcome = remoteReaderSession.sendCollectPayment(paymentInfo)) {
            is CollectPaymentOutcome.Success -> {
                if (outcome.status == "requires_capture" || outcome.status == "succeeded") {
                    paymentsFlowTracker.onPaymentCapturing()
                }
                trackingInfoKeeper.setPaymentMethodType(
                    (outcome.paymentMethodType ?: PaymentMethodType.UNKNOWN).stringRepresentation
                )
                onCaptureStarting()
                capture(
                    orderId = orderId,
                    payment = UnconfirmedPayment(
                        paymentIntentId = outcome.paymentIntentId,
                        charge = when (outcome.status) {
                            "succeeded" -> UnconfirmedPayment.Charge.CHARGED
                            else -> UnconfirmedPayment.Charge.AUTHORIZED
                        },
                    )
                )
            }
            is CollectPaymentOutcome.Rejected -> {
                logger.e(
                    "Remote payment rejected: ${outcome.error.code} " +
                        "(stripe: ${outcome.stripeErrorCode}) - ${outcome.description}"
                )
                Result.Failed(
                    message = errorMapper.toUserMessage(
                        error = outcome.error,
                        fallback = R.string.woopos_remote_payment_failed_generic,
                    ),
                    errorDescription = "remote_rejected: ${outcome.error.code} - ${outcome.description}",
                    errorType = outcome.error.toPaymentErrorType(),
                    stripeErrorCode = outcome.stripeErrorCode,
                )
            }
            CollectPaymentOutcome.TimedOut -> {
                logger.e("Remote payment timed out waiting for phone reader")
                Result.Failed(
                    message = genericFailureMessage(),
                    errorDescription = "remote_timed_out: phone reader did not reply in time",
                )
            }
            is CollectPaymentOutcome.Failed -> {
                logger.e("Remote payment failed - ${outcome.cause.message}", outcome.cause)
                Result.Failed(
                    message = mapFailureToUserMessage(outcome.cause),
                    errorDescription = "remote_failed: ${outcome.cause.describeWithCauses()}",
                )
            }
        }
    }

    private fun CardReaderRemoteError.toPaymentErrorType(): CardPaymentStatusErrorType = when (this) {
        CardReaderRemoteError.Canceled -> CardPaymentStatusErrorType.Canceled
        CardReaderRemoteError.CardReadTimedOut -> CardPaymentStatusErrorType.CardReadTimeOut
        CardReaderRemoteError.PhoneNotEligible,
        CardReaderRemoteError.NfcDisabled,
        CardReaderRemoteError.InsecureEnvironment,
        CardReaderRemoteError.TokenInvalid,
        CardReaderRemoteError.ConnectFailed,
        CardReaderRemoteError.CollectFailed,
        CardReaderRemoteError.CreateIntentFailed,
        CardReaderRemoteError.UnexpectedReply,
        is CardReaderRemoteError.Unknown -> CardPaymentStatusErrorType.Generic
    }

    private fun mapFailureToUserMessage(cause: Throwable): String =
        when (cause) {
            is CardReaderRemoteConnectionLostException ->
                resourceProvider.getString(R.string.woopos_remote_payment_failed_connection_lost)
            else -> genericFailureMessage()
        }

    private fun isSimulatedReaderConnected(): Boolean =
        (remoteReaderSession.state.value as? WooPosRemoteReaderSession.State.Connected)?.reader?.isSimulated == true

    private fun genericFailureMessage(): String =
        resourceProvider.getString(R.string.woopos_remote_payment_failed_generic)

    private suspend fun capture(orderId: Long, payment: UnconfirmedPayment): Result =
        when (val response = cardReaderStore.capturePaymentIntent(orderId, payment.paymentIntentId)) {
            is CapturePaymentResponse.Successful -> Result.Completed
            is CapturePaymentResponse.Error.MissingOrder,
            is CapturePaymentResponse.Error.CaptureError -> when (payment.charge) {
                UnconfirmedPayment.Charge.CHARGED -> unconfirmed(payment, response)
                UnconfirmedPayment.Charge.AUTHORIZED -> Result.Failed(
                    message = response.message,
                    errorDescription = response.describe(),
                )
            }
            is CapturePaymentResponse.Error.GenericError,
            is CapturePaymentResponse.Error.ServerError,
            is CapturePaymentResponse.Error.NetworkError,
            is CapturePaymentResponse.Error.GatewayError -> unconfirmed(payment, response)
        }

    private fun unconfirmed(payment: UnconfirmedPayment, error: CapturePaymentResponse.Error): Result.Unconfirmed {
        val errorDescription = error.describe()
        logger.e("Remote payment not confirmed: $errorDescription")
        return Result.Unconfirmed(payment, errorDescription)
    }

    private fun CapturePaymentResponse.Error.describe(): String =
        "capture_failed: ${this::class.java.simpleName} - $message"

    private suspend fun simulatePayment(onCaptureStarting: suspend () -> Unit): Result {
        trackingInfoKeeper.setPaymentMethodType(PaymentMethodType.CARD_PRESENT.stringRepresentation)
        onCaptureStarting()
        delay(SIMULATED_PAYMENT_DELAY_MS)
        return Result.Completed
    }

    sealed class Result {
        data object Completed : Result()

        data class Failed(
            val message: String,
            val errorDescription: String = message,
            val errorType: CardPaymentStatusErrorType = CardPaymentStatusErrorType.Generic,
            val stripeErrorCode: String? = null,
        ) : Result()

        data class Unconfirmed(
            val payment: UnconfirmedPayment,
            val errorDescription: String,
        ) : Result()
    }

    @Parcelize
    data class UnconfirmedPayment(
        val paymentIntentId: String,
        val charge: Charge,
    ) : Parcelable {
        enum class Charge {
            AUTHORIZED,
            CHARGED,
        }
    }

    private companion object {
        const val SIMULATED_PAYMENT_DELAY_MS = 1_500L
    }
}
