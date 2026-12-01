package com.woocommerce.android.ui.woopos.home.totals

import com.automattic.android.tracks.crashlogging.CrashLogging
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.cardreader.CardReaderManager
import com.woocommerce.android.di.PointOfSaleMode
import com.woocommerce.android.notifications.push.NewOrderNotificationSuppressionCache
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderOnboardingChecker
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderType
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderInteracRefundErrorMapper
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderInteracRefundableChecker
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentCollectibilityChecker
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentErrorMapper
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentOrderHelper
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentController
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentStateProvider
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderTrackCanceledFlowAction
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptHelper
import com.woocommerce.android.ui.payments.receipt.PaymentReceiptShare
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.products.RefreshProductsSignal
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.CurrencyFormatter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import javax.inject.Inject
import kotlin.reflect.KMutableProperty0

class WooPosCardReaderPaymentControllerFactory @Inject constructor(
    private val cardReaderManager: CardReaderManager,
    private val orderRepository: OrderDetailRepository,
    private val selectedSite: SelectedSite,
    private val appPrefs: AppPrefs = AppPrefs,
    private val paymentCollectibilityChecker: CardReaderPaymentCollectibilityChecker,
    private val interacRefundableChecker: CardReaderInteracRefundableChecker,
    @PointOfSaleMode private val tracker: PaymentsFlowTracker,
    @PointOfSaleMode private val trackCancelledFlow: CardReaderTrackCanceledFlowAction,
    private val currencyFormatter: CurrencyFormatter,
    private val errorMapper: CardReaderPaymentErrorMapper,
    private val interacRefundErrorMapper: CardReaderInteracRefundErrorMapper,
    private val wooStore: WooCommerceStore,
    private val dispatchers: CoroutineDispatchers,
    private val cardReaderTrackingInfoKeeper: CardReaderTrackingInfoKeeper,
    private val paymentStateProvider: CardReaderPaymentStateProvider,
    private val cardReaderPaymentOrderHelper: CardReaderPaymentOrderHelper,
    private val paymentReceiptHelper: PaymentReceiptHelper,
    private val cardReaderOnboardingChecker: CardReaderOnboardingChecker,
    private val paymentReceiptShare: PaymentReceiptShare,
    private val refreshProductsSignal: RefreshProductsSignal,
    private val newOrderNotificationSuppressionCache: NewOrderNotificationSuppressionCache,
    private val crashLogging: CrashLogging,
    private val accessSession: WooPosAccessSession,
) {
    val handlesSessionLock: Boolean
        get() = accessSession.state.value !is WooPosAccessSessionState.Unprotected

    fun create(
        orderId: Long,
        paymentType: PaymentType,
        isTTPPaymentInProgress: KMutableProperty0<Boolean>,
        cardReaderType: CardReaderType = CardReaderType.EXTERNAL,
    ): CardReaderPaymentController = CardReaderPaymentController(
        cardReaderManager = cardReaderManager,
        orderRepository = orderRepository,
        selectedSite = selectedSite,
        appPrefs = appPrefs,
        paymentCollectibilityChecker = paymentCollectibilityChecker,
        interacRefundableChecker = interacRefundableChecker,
        tracker = tracker,
        trackCancelledFlow = trackCancelledFlow,
        currencyFormatter = currencyFormatter,
        errorMapper = errorMapper,
        interacRefundErrorMapper = interacRefundErrorMapper,
        wooStore = wooStore,
        dispatchers = dispatchers,
        cardReaderTrackingInfoKeeper = cardReaderTrackingInfoKeeper,
        paymentStateProvider = paymentStateProvider,
        cardReaderPaymentOrderHelper = cardReaderPaymentOrderHelper,
        paymentReceiptHelper = paymentReceiptHelper,
        cardReaderOnboardingChecker = cardReaderOnboardingChecker,
        paymentReceiptShare = paymentReceiptShare,
        newOrderNotificationSuppressionCache = newOrderNotificationSuppressionCache,
        paymentOrRefund = PaymentOrRefund.Payment(
            orderId = orderId,
            paymentType = paymentType
        ),
        cardReaderType = cardReaderType,
        isTTPPaymentInProgress = isTTPPaymentInProgress,
        refreshProductsSignal = refreshProductsSignal,
        crashLogging = crashLogging,
        lockState = accessSession.state.map { it.isLocked }.distinctUntilChanged(),
    )

    fun createRefund(
        orderId: Long,
        refundAmount: BigDecimal,
        isTTPPaymentInProgress: KMutableProperty0<Boolean>,
    ): CardReaderPaymentController = CardReaderPaymentController(
        cardReaderManager = cardReaderManager,
        orderRepository = orderRepository,
        selectedSite = selectedSite,
        appPrefs = appPrefs,
        paymentCollectibilityChecker = paymentCollectibilityChecker,
        interacRefundableChecker = interacRefundableChecker,
        tracker = tracker,
        trackCancelledFlow = trackCancelledFlow,
        currencyFormatter = currencyFormatter,
        errorMapper = errorMapper,
        interacRefundErrorMapper = interacRefundErrorMapper,
        wooStore = wooStore,
        dispatchers = dispatchers,
        cardReaderTrackingInfoKeeper = cardReaderTrackingInfoKeeper,
        paymentStateProvider = paymentStateProvider,
        cardReaderPaymentOrderHelper = cardReaderPaymentOrderHelper,
        paymentReceiptHelper = paymentReceiptHelper,
        cardReaderOnboardingChecker = cardReaderOnboardingChecker,
        paymentReceiptShare = paymentReceiptShare,
        newOrderNotificationSuppressionCache = newOrderNotificationSuppressionCache,
        paymentOrRefund = PaymentOrRefund.Refund(
            orderId = orderId,
            refundAmount = refundAmount
        ),
        cardReaderType = CardReaderType.EXTERNAL,
        isTTPPaymentInProgress = isTTPPaymentInProgress,
        refreshProductsSignal = refreshProductsSignal,
        crashLogging = crashLogging,
        allowCancelledStatus = false,
    )
}
