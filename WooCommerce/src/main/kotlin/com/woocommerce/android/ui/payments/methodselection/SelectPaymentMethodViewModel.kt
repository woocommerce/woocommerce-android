package com.woocommerce.android.ui.payments.methodselection

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_CARD_READER_TYPE_BUILT_IN
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_CARD_READER_TYPE_EXTERNAL
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_SIMPLE_PAYMENTS_COLLECT_CARD
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_SIMPLE_PAYMENTS_COLLECT_CASH
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_SIMPLE_PAYMENTS_COLLECT_LINK
import com.woocommerce.android.cardreader.internal.payments.PaymentUtils
import com.woocommerce.android.extensions.CASH_ON_DELIVERY_PAYMENT_TYPE
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderMapper
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.notifications.push.NewOrderNotificationSuppressionCache
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tracker.OrderDurationRecorder
import com.woocommerce.android.ui.payments.cardreader.LearnMoreUrlProvider
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.CardReadersHub
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.ORDER
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.ORDER_CREATION
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.SIMPLE
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.TRY_TAP_TO_PAY
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Payment.PaymentType.WOO_POS
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund.Refund
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderType.BUILT_IN
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderType.EXTERNAL
import com.woocommerce.android.ui.payments.cardreader.payment.CardReaderPaymentCollectibilityChecker
import com.woocommerce.android.ui.payments.cardreader.payment.OrderSubscriptionChecker
import com.woocommerce.android.ui.payments.methodselection.SelectPaymentMethodViewState.Loading
import com.woocommerce.android.ui.payments.methodselection.SelectPaymentMethodViewState.Success
import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus.Result.NotAvailable
import com.woocommerce.android.ui.payments.tracking.CardReaderTrackingInfoKeeper
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.products.RefreshProductsSignal
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.WCOrderStatusModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.CoreOrderStatus
import org.wordpress.android.fluxc.store.WCGatewayStore
import org.wordpress.android.fluxc.store.WCOrderStore
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import javax.inject.Inject

@HiltViewModel
class SelectPaymentMethodViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val selectedSite: SelectedSite,
    private val orderStore: WCOrderStore,
    private val gatewayStore: WCGatewayStore,
    private val dispatchers: CoroutineDispatchers,
    private val networkStatus: NetworkStatus,
    private val currencyFormatter: CurrencyFormatter,
    private val wooCommerceStore: WooCommerceStore,
    private val orderMapper: OrderMapper,
    private val cardPaymentCollectibilityChecker: CardReaderPaymentCollectibilityChecker,
    private val orderSubscriptionChecker: OrderSubscriptionChecker,
    private val learnMoreUrlProvider: LearnMoreUrlProvider,
    private val paymentsFlowTracker: PaymentsFlowTracker,
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus,
    private val cardReaderTrackingInfoKeeper: CardReaderTrackingInfoKeeper,
    private val paymentsUtils: PaymentUtils,
    private val logOrderCurrencyMismatchWithSiteSettings: SelectPaymentMethodCurrencyMissMatchLog,
    private val refreshProductsSignal: RefreshProductsSignal,
    private val newOrderNotificationSuppressionCache: NewOrderNotificationSuppressionCache
) : ScopedViewModel(savedState) {
    private val navArgs: SelectPaymentMethodFragmentArgs by savedState.navArgs()

    private val _viewState = MutableLiveData<SelectPaymentMethodViewState>(Loading)
    val viewStateData: LiveData<SelectPaymentMethodViewState> = _viewState

    private val _order = MutableStateFlow<Order?>(null)
    private val order = _order.filterNotNull()
    private val cardReaderPaymentFlowParam
        get() = navArgs.cardReaderFlowParam as Payment

    // Saved because the merchant can leave the app to share the payment link.
    private val isAnyMethodSelected = savedState.getMutableStateFlow(KEY_IS_ANY_METHOD_SELECTED, false)

    init {
        checkStatus()
    }

    private fun checkStatus() {
        when (val param = navArgs.cardReaderFlowParam) {
            is CardReadersHub -> triggerEvent(NavigateToCardReaderHubFlow(param))
            is PaymentOrRefund -> {
                when (param) {
                    is Payment -> {
                        launch {
                            cardReaderTrackingInfoKeeper.setCountry(
                                wooCommerceStore.getStoreCountryCode(selectedSite.get())
                            )

                            orderStore.getOrderByIdAndSite(param.orderId, selectedSite.get())!!.let {
                                orderMapper.toAppModel(it)
                            }.also { order ->
                                _order.value = order
                                cardReaderTrackingInfoKeeper.setCurrency(order.currency)

                                logOrderCurrencyMismatchWithSiteSettings(
                                    storeCurrency = getSiteCurrencyCode(),
                                    orderCurrency = order.currency
                                )
                            }

                            when (param.paymentType) {
                                SIMPLE, ORDER, ORDER_CREATION, TRY_TAP_TO_PAY -> showPaymentState()
                                WOO_POS -> error("Unsupported card reader flow param: $param")
                            }
                        }
                    }

                    is Refund -> triggerEvent(NavigateToCardReaderRefundFlow(param, EXTERNAL))
                }
            }
            CardReaderFlowParam.WooPosConnection -> {
                error("WooPosConnection should not be used with SelectPaymentMethodViewModel")
            }
        }
    }

    fun handleIsOrderPaid(paid: Boolean) {
        if (paid) {
            onCashPaymentConfirmed()
        }
    }

    private suspend fun showPaymentState() {
        val order = order.first()
        val isTapToPayAvailableOnDevice = isTapToPayAvailable()
        val isLocallyCollectable = cardPaymentCollectibilityChecker.isCollectable(order)

        // Show the card reader / Tap to Pay rows disabled while we confirm eligibility over the network.
        emitPaymentState(
            isPaymentCollectableWithCardReader = isLocallyCollectable,
            isTapToPayAvailableOnDevice = isTapToPayAvailableOnDevice,
            areCardReaderRowsLoading = isLocallyCollectable,
        )
        if (isLocallyCollectable) {
            emitPaymentState(
                isPaymentCollectableWithCardReader = isFreeOfSubscriptions(order),
                isTapToPayAvailableOnDevice = isTapToPayAvailableOnDevice,
                areCardReaderRowsLoading = false,
            )
        }
    }

    // A genuine subscription order silently hides the card reader rows, while a lookup failure hides
    // them and surfaces an error so the merchant knows the check couldn't complete.
    private suspend fun isFreeOfSubscriptions(order: Order): Boolean {
        return when (orderSubscriptionChecker.getSubscriptionStatus(order)) {
            OrderSubscriptionChecker.SubscriptionStatus.NONE -> true
            OrderSubscriptionChecker.SubscriptionStatus.PRESENT -> false
            OrderSubscriptionChecker.SubscriptionStatus.UNKNOWN -> {
                triggerEvent(MultiLiveEvent.Event.ShowSnackbar(R.string.card_reader_payment_subscription_check_failed))
                false
            }
        }
    }

    private suspend fun emitPaymentState(
        isPaymentCollectableWithCardReader: Boolean,
        isTapToPayAvailableOnDevice: Boolean,
        areCardReaderRowsLoading: Boolean,
    ) {
        val isTapToPayTestingInProgress = cardReaderPaymentFlowParam.paymentType == TRY_TAP_TO_PAY &&
            isPaymentCollectableWithCardReader &&
            isTapToPayAvailableOnDevice
        _viewState.value = buildSuccessState(
            order = order.first(),
            isPaymentCollectableWithCardReader = isPaymentCollectableWithCardReader,
            isTapToPayAvailableOnDevice = isTapToPayAvailableOnDevice,
            isTapToPayTestingInProgress = isTapToPayTestingInProgress,
            areCardReaderRowsLoading = areCardReaderRowsLoading,
        )
    }

    private suspend fun buildSuccessState(
        order: Order,
        isPaymentCollectableWithCardReader: Boolean,
        isTapToPayAvailableOnDevice: Boolean,
        isTapToPayTestingInProgress: Boolean,
        areCardReaderRowsLoading: Boolean,
    ): Success {
        val rows = buildRows(
            order,
            isPaymentCollectableWithCardReader,
            isTapToPayAvailableOnDevice,
            isTapToPayTestingInProgress,
            areCardReaderRowsLoading,
        )
        return Success(
            orderTotal = formatOrderTotal(order.total),
            rows = rows,
            learnMoreIpp = Success.LearnMoreIpp(
                label = UiStringRes(
                    R.string.card_reader_connect_learn_more,
                    containsHtml = true
                ),
                onClick = ::onLearnMoreIppClicked
            )
        )
    }

    private fun buildRows(
        order: Order,
        isPaymentCollectableWithCardReader: Boolean,
        isTapToPayAvailableOnDevice: Boolean,
        isTapToPayTestingInProgress: Boolean,
        areCardReaderRowsLoading: Boolean,
    ): MutableList<Success.Row> {
        val rows = mutableListOf<Success.Row>().apply {
            add(
                Success.Row.Single(
                    label = R.string.cash,
                    icon = R.drawable.ic_gridicons_money_on_surface,
                    isEnabled = !isTapToPayTestingInProgress,
                    onClick = ::onCashPaymentClicked
                )
            )
            if (isPaymentCollectableWithCardReader) {
                if (isTapToPayAvailableOnDevice) {
                    add(
                        Success.Row.Double(
                            label = R.string.card_reader_type_selection_tap_to_pay,
                            description = R.string.card_reader_type_selection_tap_to_pay_description,
                            icon = R.drawable.ic_baseline_contactless,
                            isEnabled = !areCardReaderRowsLoading,
                            onClick = ::onTapToPayClicked
                        )
                    )
                }
                add(
                    Success.Row.Double(
                        label = R.string.card_reader_type_selection_bluetooth_reader,
                        description = R.string.card_reader_type_selection_bluetooth_reader_description,
                        icon = R.drawable.ic_gridicons_credit_card,
                        isEnabled = !isTapToPayTestingInProgress && !areCardReaderRowsLoading,
                        onClick = ::onBtReaderClicked
                    )
                )
            }
            if (order.paymentUrl.isNotNullOrEmpty()) {
                add(
                    Success.Row.Single(
                        label = R.string.simple_payments_share_payment_link,
                        icon = R.drawable.ic_gridicons_link_on_surface,
                        isEnabled = !isTapToPayTestingInProgress,
                        onClick = ::onSharePaymentUrlClicked
                    )
                )
                add(
                    Success.Row.Single(
                        label = R.string.card_reader_type_selection_scan_to_pay,
                        icon = R.drawable.ic_baseline_qr_code_scanner,
                        isEnabled = !isTapToPayTestingInProgress,
                        onClick = ::onScanToPayClicked
                    )
                )
            }
        }
        return rows
    }

    private suspend fun isTapToPayAvailable(): Boolean {
        val result = tapToPayAvailabilityStatus()
        return if (result is NotAvailable) {
            paymentsFlowTracker.trackTapToPayNotAvailableReason(result, SOURCE)
            false
        } else {
            true
        }
    }

    fun onCashPaymentClicked() {
        handleCashPaymentClick()
    }

    private fun handleCashPaymentClick() {
        isAnyMethodSelected.value = true
        launch {
            trackPaymentMethodSelection(VALUE_SIMPLE_PAYMENTS_COLLECT_CASH)
            triggerEvent(NavigateToChangeDueCalculatorScreen(order.first()))
        }
    }

    /**
     * User has confirmed the cash payment, so mark it as completed
     */
    private fun onCashPaymentConfirmed() {
        if (networkStatus.isConnected()) {
            launch {
                trackPaymentMethodCompletion(VALUE_SIMPLE_PAYMENTS_COLLECT_CASH)

                markAsCompletedAndUpdatePaymentMethod()
            }
        } else {
            triggerEvent(MultiLiveEvent.Event.ShowSnackbar(R.string.offline_error))
        }
    }

    private suspend fun markAsCompletedAndUpdatePaymentMethod() {
        val codGateway = gatewayStore.getGateway(selectedSite.get(), CASH_ON_DELIVERY_PAYMENT_TYPE)
        updateOrderStatusAndPaymentMethod(
            Order.Status.Completed.value,
            CASH_ON_DELIVERY_PAYMENT_TYPE,
            codGateway?.title ?: "Pay in Person",
        ).handleOrderUpdateResultBeforeExit(notifyStockChange = true)
    }

    fun onSharePaymentUrlClicked() {
        isAnyMethodSelected.value = true
        launch {
            trackPaymentMethodSelection(VALUE_SIMPLE_PAYMENTS_COLLECT_LINK)
            triggerEvent(SharePaymentUrl(selectedSite.get().name, order.first().paymentUrl))
        }
    }

    fun onSharePaymentUrlCompleted() {
        launch {
            trackPaymentMethodCompletion(VALUE_SIMPLE_PAYMENTS_COLLECT_LINK)
            updateOrderStatus(Order.Status.Pending.value).handleOrderUpdateResultBeforeExit()
        }
    }

    fun onBtReaderClicked() {
        val payment = selectCardPayment()
        launch {
            OrderDurationRecorder.recordCardPaymentStarted()
            trackPaymentMethodSelection(VALUE_SIMPLE_PAYMENTS_COLLECT_CARD, VALUE_CARD_READER_TYPE_EXTERNAL)
            triggerEvent(NavigateToCardReaderPaymentFlow(payment, EXTERNAL))
        }
    }

    fun onTapToPayClicked() {
        val payment = selectCardPayment()
        launch {
            trackPaymentMethodSelection(VALUE_SIMPLE_PAYMENTS_COLLECT_CARD, VALUE_CARD_READER_TYPE_BUILT_IN)
            triggerEvent(NavigateToCardReaderPaymentFlow(payment, BUILT_IN))
        }
    }

    fun onConnectToReaderResultReceived(connected: Boolean) {
        if (!connected) {
            paymentsFlowTracker.trackPaymentsFlowFailed(
                source = AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_SOURCE_PAYMENT_METHOD,
                flow = cardReaderPaymentFlowParam.toAnalyticsFlowName(),
            )
        }
    }

    fun onCardReaderPaymentCompleted() {
        launch {
            // this function is called even when the payment fails - in other words, it tells us
            // the card reader flow completed but not necessarily successfully -, so we check the
            // status of the order to determine whether payment succeeded
            val status = orderStore.getOrderByIdAndSite(cardReaderPaymentFlowParam.orderId, selectedSite.get())?.status
            if (status == CoreOrderStatus.COMPLETED.value) {
                trackPaymentMethodCompletion(VALUE_SIMPLE_PAYMENTS_COLLECT_CARD)
                delay(DELAY_MS)
                exitFlow()
            } else {
                paymentsFlowTracker.trackPaymentsFlowFailed(
                    source = AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_SOURCE_PAYMENT_METHOD,
                    flow = cardReaderPaymentFlowParam.toAnalyticsFlowName(),
                )
            }
        }
    }

    fun onScanToPayClicked() {
        isAnyMethodSelected.value = true
        launch {
            trackPaymentMethodSelection(AnalyticsTracker.VALUE_SCAN_TO_PAY_PAYMENT_FLOW)
            updateOrderStatus(Order.Status.Pending.value).collect { result ->
                _viewState.value = Loading
                when (result) {
                    is WCOrderStore.UpdateOrderResult.RemoteUpdateResult -> {
                        if (result.event.isError) {
                            handleUpdateOrderStatusError()
                        } else {
                            triggerEvent(SharePaymentUrlViaQr(order.first().paymentUrl))
                        }
                        showPaymentState()
                    }

                    is WCOrderStore.UpdateOrderResult.OptimisticUpdateResult -> {
                        // we need to make sure that remote call has been successful
                        // otherwise the order is not collectable
                    }
                }
            }
        }
    }

    fun onBackPressed() {
        // Simple payments flow is not canceled if we going back from this fragment
        if (cardReaderPaymentFlowParam.paymentType == ORDER) {
            paymentsFlowTracker.trackPaymentsFlowCanceled(flow = AnalyticsTracker.VALUE_ORDER_PAYMENTS_FLOW)
        }
    }

    fun onScanToPayCompleted() {
        launch {
            trackPaymentMethodCompletion(AnalyticsTracker.VALUE_SCAN_TO_PAY_PAYMENT_FLOW)
            delay(DELAY_MS)
            exitFlow()
        }
    }

    private fun selectCardPayment(): Payment {
        val isFirstMethod = !isAnyMethodSelected.getAndUpdate { true }
        return cardReaderPaymentFlowParam.run { if (isFirstMethod) this else copy(orderReceivedAt = null) }
    }

    private suspend fun trackPaymentMethodSelection(paymentMethodType: String, cardReaderType: String? = null) {
        paymentsFlowTracker.trackPaymentsFlowCollect(
            flow = cardReaderPaymentFlowParam.toAnalyticsFlowName(),
            paymentMethod = paymentMethodType,
            orderId = order.first().id,
            cardReaderType = cardReaderType,
            timeElapsed = OrderDurationRecorder.millisecondsSinceOrderAddNew().getOrNull(),
        )
    }

    private suspend fun trackPaymentMethodCompletion(paymentMethodType: String) {
        paymentsFlowTracker.trackPaymentsFlowCompleted(
            flow = cardReaderPaymentFlowParam.toAnalyticsFlowName(),
            paymentMethod = paymentMethodType,
            orderId = order.first().id,
            amount = formatOrderTotal(order.first().total),
            amountNormalized = paymentsUtils.convertToSmallestCurrencyUnit(
                order.first().total,
                order.first().currency,
            ),
        )
    }

    private suspend fun updateOrderStatus(statusKey: String): Flow<WCOrderStore.UpdateOrderResult> =
        updateOrderStatusAndPaymentMethod(statusKey = statusKey, paymentMethod = null, paymentMethodTitle = null)

    private suspend fun updateOrderStatusAndPaymentMethod(
        statusKey: String,
        paymentMethod: String?,
        paymentMethodTitle: String?
    ): Flow<WCOrderStore.UpdateOrderResult> {
        val statusModel = getStatusModel(statusKey)
        val previousStatusKey =
            orderStore.getOrderByIdAndSite(cardReaderPaymentFlowParam.orderId, selectedSite.get())?.status

        return if (paymentMethod == null && paymentMethodTitle == null) {
            orderStore.updateOrderStatus(
                cardReaderPaymentFlowParam.orderId,
                selectedSite.get(),
                statusModel,
            )
        } else {
            orderStore.updateOrderStatusAndPaymentDetails(
                cardReaderPaymentFlowParam.orderId,
                selectedSite.get(),
                statusModel,
                paymentMethod,
                paymentMethodTitle
            )
        }.onEach { result ->
            if (result is WCOrderStore.UpdateOrderResult.RemoteUpdateResult && !result.event.isError) {
                newOrderNotificationSuppressionCache.onOrderStatusChanged(
                    siteId = selectedSite.get().siteId,
                    orderId = cardReaderPaymentFlowParam.orderId,
                    previousStatusKey = previousStatusKey,
                    newStatusKey = statusKey
                )
            }
        }
    }

    private suspend fun getStatusModel(statusKey: String) = withContext(dispatchers.io) {
        orderStore.getOrderStatusForSiteAndKey(selectedSite.get(), statusKey)
            ?: WCOrderStatusModel(statusKey = statusKey, label = statusKey)
    }

    private suspend fun Flow<WCOrderStore.UpdateOrderResult>.handleOrderUpdateResultBeforeExit(
        notifyStockChange: Boolean = false
    ) {
        // exitFlow() on the optimistic result cancels the ViewModel scope, keep collecting so the
        // remote result is still observed. FluxC finishes the request itself in NonCancellable.
        withContext(NonCancellable) {
            collect { result ->
                when (result) {
                    is WCOrderStore.UpdateOrderResult.OptimisticUpdateResult -> exitFlow()
                    is WCOrderStore.UpdateOrderResult.RemoteUpdateResult -> {
                        if (result.event.isError) {
                            handleUpdateOrderStatusError()
                        } else if (notifyStockChange) {
                            // Emit only after the server confirms so the products' fetch sees the reduced stock.
                            refreshProductsSignal.notifyProductsChanged(order.first().getProductIds())
                        }
                    }
                }
            }
        }
    }

    private fun handleUpdateOrderStatusError() {
        triggerEvent(MultiLiveEvent.Event.ShowSnackbar(R.string.order_error_update_general))
        paymentsFlowTracker.trackPaymentsFlowFailed(
            source = AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_SOURCE_PAYMENT_METHOD,
            flow = cardReaderPaymentFlowParam.toAnalyticsFlowName(),
        )
    }

    private suspend fun exitFlow() {
        triggerEvent(
            when (cardReaderPaymentFlowParam.paymentType) {
                SIMPLE -> NavigateBackToHub(CardReadersHub())
                TRY_TAP_TO_PAY -> NavigateToTapToPaySummary(order.first())
                ORDER, ORDER_CREATION -> NavigateBackToOrderList(order.first())
                WOO_POS -> error("Woo POS is expected to use CardReaderPaymentController directly")
            }
        )
    }

    private fun Payment.toAnalyticsFlowName() =
        when (paymentType) {
            SIMPLE -> AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_FLOW
            ORDER -> AnalyticsTracker.VALUE_ORDER_PAYMENTS_FLOW
            TRY_TAP_TO_PAY -> AnalyticsTracker.VALUE_TTP_TRY_PAYMENT_FLOW
            ORDER_CREATION -> AnalyticsTracker.VALUE_ORDER_CREATION_PAYMENTS_FLOW
            WOO_POS -> AnalyticsTracker.VALUE_WOO_POS_PAYMENTS_FLOW
        }

    private fun onLearnMoreIppClicked() {
        paymentsFlowTracker.trackIPPLearnMoreClicked(SOURCE)
        triggerEvent(
            OpenGenericWebView(
                learnMoreUrlProvider.provideLearnMoreUrlFor(
                    LearnMoreUrlProvider.LearnMoreUrlType.IN_PERSON_PAYMENTS
                )
            )
        )
    }

    private suspend fun formatOrderTotal(total: BigDecimal): String {
        val currencyCode = getSiteCurrencyCode()
        return currencyFormatter.formatCurrency(total, currencyCode)
    }

    private suspend fun getSiteCurrencyCode() =
        withContext(dispatchers.io) {
            wooCommerceStore.getSiteSettings(selectedSite.get())?.currencyCode ?: ""
        }

    companion object {
        private const val DELAY_MS = 1L
        private const val KEY_IS_ANY_METHOD_SELECTED = "is_any_method_selected"
        const val UTM_CAMPAIGN = "feature_announcement_card"
        const val UTM_SOURCE = "payment_method"
        const val UTM_CONTENT = "upsell_card_readers"
        private const val SOURCE = "payment_methods"
    }
}
