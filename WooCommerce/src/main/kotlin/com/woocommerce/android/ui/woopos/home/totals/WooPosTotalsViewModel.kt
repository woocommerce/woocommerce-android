package com.woocommerce.android.ui.woopos.home.totals

import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.WooException
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.connection.CardReaderStatus.Connected
import com.woocommerce.android.cardreader.connection.ReaderType
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardDetails
import com.woocommerce.android.cardreader.payments.CardPaymentStatus.CardPaymentStatusErrorType
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderFlowParam.PaymentOrRefund
import com.woocommerce.android.ui.payments.cardreader.onboarding.CardReaderType
import com.woocommerce.android.ui.payments.cardreader.payment.PaymentFlowError
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentController
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState
import com.woocommerce.android.ui.payments.cardreader.payment.controller.CardReaderPaymentOrRefundState.CardReaderPaymentState
import com.woocommerce.android.ui.payments.taptopay.TapToPayAvailabilityStatus
import com.woocommerce.android.ui.payments.tracking.PaymentsFlowTracker
import com.woocommerce.android.ui.woopos.cardpayment.WooPosIsCardPaymentEnabledForCountry
import com.woocommerce.android.ui.woopos.cardreader.BuiltInReaderDiscoveryFailedException
import com.woocommerce.android.ui.woopos.cardreader.MissingFineLocationPermissionException
import com.woocommerce.android.ui.woopos.cardreader.WooPosBuiltInReaderConnector
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.cardreader.WooPosIsTapToPayAvailable
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosRemoteReaderPaymentFlow
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent.ToCashPayment
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent.ToEmailReceipt
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent.ToMarkOrderAsPaid
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent.ToScanToPay
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.OnNewTransactionStarted
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.ToastMessageDisplayed
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.WooPosOrderCreatedData
import com.woocommerce.android.ui.woopos.home.WooPosOrderCreatedData.CouponInfo
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventReceiver
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentFailed
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.PaymentInProgress
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsViewState.Totals
import com.woocommerce.android.ui.woopos.localcatalog.WooPosIncrementalSyncReason
import com.woocommerce.android.ui.woopos.localcatalog.WooPosPerformLocalCatalogIncrementalSync
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptButtonState
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptCoordinator
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptEvent
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailureAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.util.WooPosNetworkStatus
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.UiStringParser
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import java.math.BigDecimal
import javax.inject.Inject

@Suppress("LargeClass")
@HiltViewModel
class WooPosTotalsViewModel @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver,
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender,
    private val cardReaderFacade: WooPosCardReaderFacade,
    private val totalsRepository: WooPosTotalsRepository,
    private val priceFormat: WooPosFormatPrice,
    private val networkStatus: WooPosNetworkStatus,
    private val cardReaderPaymentControllerFactory: WooPosCardReaderPaymentControllerFactory,
    private val uiStringParser: UiStringParser,
    private val totalsAnalyticsTracker: WooPosTotalsAnalyticsTracker,
    private val wooPosLogWrapper: WooPosLogWrapper,
    private val performIncrementalSyncUseCase: WooPosPerformLocalCatalogIncrementalSync,
    private val isTapToPayAvailable: WooPosIsTapToPayAvailable,
    private val isCardPaymentEnabledForCountry: WooPosIsCardPaymentEnabledForCountry,
    private val featureFlagRepository: FeatureFlagRepository,
    private val tapToPayAvailabilityStatus: TapToPayAvailabilityStatus,
    private val paymentsFlowTracker: PaymentsFlowTracker,
    private val builtInReaderConnector: WooPosBuiltInReaderConnector,
    private val remoteReaderPaymentFlow: WooPosRemoteReaderPaymentFlow,
    private val effectiveReaderStatusProvider: WooPosEffectiveReaderStatusProvider,
    private val autoLock: WooPosAutoLock,
    private val accessSession: WooPosAccessSession,
    private val selectedSite: SelectedSite,
    printReceiptCoordinatorFactory: WooPosPrintReceiptCoordinator.Factory,
    savedState: SavedStateHandle,
) : ViewModel() {

    private companion object {
        private const val EMPTY_ORDER_ID = -1L
        private const val KEY_STATE = "woo_pos_totals_data_state"
        private const val KEY_IS_TAP_TO_PAY_PAYMENT = "woo_pos_is_tap_to_pay_payment"
        private const val TAP_TO_PAY_SOURCE = "woo_pos_checkout"
        private const val TAP_TO_PAY_CONNECT_SETTLE_TIMEOUT_MS = 30_000L
        private val InitialState = WooPosTotalsViewState.Idle
        private val DISCOUNTED_LINE_TOLERANCE = BigDecimal("0.005")
    }

    private val uiState: MutableStateFlow<WooPosTotalsViewState> =
        savedState.getStateFlow(
            scope = viewModelScope,
            initialValue = InitialState,
            key = "woo_pos_totals_view_state"
        )

    val state: StateFlow<WooPosTotalsViewState> = uiState

    private val _screenEvents = MutableSharedFlow<WooPosTotalsScreenEvent>(extraBufferCapacity = 1)
    val screenEvents: SharedFlow<WooPosTotalsScreenEvent> = _screenEvents.asSharedFlow()

    private var createDraftOrderJob: Job? = null
    private var leaveFailedPaymentJob: Job? = null
    private var newOrder: Order? = null
    private var deletedVariationFromApiError: Long? = null

    private val dataState: MutableStateFlow<TotalsDataState> = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = TotalsDataState(),
        key = KEY_STATE,
    )

    private val printReceiptCoordinator =
        printReceiptCoordinatorFactory.create(viewModelScope, dataState.map { it.orderId })
    val printReceiptButtonState: StateFlow<WooPosPrintReceiptButtonState> = printReceiptCoordinator.buttonState

    // Persisted hook handed to `CardReaderPaymentController` so the SDK-overlay-up state survives
    // process death — the controller flips this when the Stripe overlay opens/closes.
    private var isTTPPaymentInProgress: Boolean by TTPPaymentProgressDelegate(savedState)

    private var cardReaderPaymentController: CardReaderPaymentController? = null
    private var remotePaymentJob: Job? = null
    private var tapToPayConnectJob: Job? = null
    private var paymentAnalyticsJob: Job? = null
    private var activePaymentMode: PaymentMode? = null

    // Capture has started but checkout is still shown while the totals hide. Reacting to the reader here
    // would cancel the capture, losing the result of a charge that may already be done.
    private var isCaptureStarting = false

    // Persisted ViewModel-side flag covering the entire TTP flow (connect → SDK overlay → terminal).
    // Drives the `listenToPaymentState` mode dispatch and silences the reader-status observer.
    private var isTapToPayPayment: Boolean by TTPPaymentProgressDelegate(savedState, KEY_IS_TAP_TO_PAY_PAYMENT)

    // A lock asks the reader to stop a collection that waits for a card. The request is recorded before it is
    // made, because the reader's result can arrive first. Only that Canceled result confirms the stop.
    private var lockCancellation: LockCancellation? = null

    // Country can't change for the lifetime of the VM, so resolve once and reuse.
    private var cardPaymentEnabledForCountry: Boolean? = null

    private suspend fun resolveCardPaymentEnabledForCountry(): Boolean =
        cardPaymentEnabledForCountry ?: isCardPaymentEnabledForCountry().also {
            cardPaymentEnabledForCountry = it
        }

    private fun createCardReaderPaymentController(
        orderId: Long,
        cardReaderType: CardReaderType = CardReaderType.EXTERNAL,
    ) {
        lockCancellation = null
        cardReaderPaymentController = cardReaderPaymentControllerFactory.create(
            orderId = orderId,
            paymentType = PaymentOrRefund.Payment.PaymentType.WOO_POS,
            isTTPPaymentInProgress = ::isTTPPaymentInProgress,
            cardReaderType = cardReaderType,
        )
    }

    init {
        listenUpEvents()
        listenPrintReceiptEvents()
        observeCardReaderStatus()
        observeLock()
        trackTapToPayUnavailableReasonIfNeeded()
        viewModelScope.launch {
            uiState.map {
                it.isPaymentInProgress
            }.distinctUntilChanged().collect { autoLock.onPaymentInProgressChanged(this@WooPosTotalsViewModel, it) }
        }
    }

    private fun observeLock() {
        viewModelScope.launch {
            accessSession.state.map { it.isLocked }.distinctUntilChanged().collectLatest { isLocked ->
                if (!isLocked) {
                    restartPaymentStoppedForLock()
                    return@collectLatest
                }
                cancelWaitingCollectionForLock()
                cardReaderFacade.readerWaitingForInput.collect {
                    // Stripe can report waiting before the collection's command is stored.
                    yield()
                    cancelWaitingCollectionForLock()
                }
            }
        }
    }

    private fun cancelWaitingCollectionForLock() {
        val remotePayment = remotePaymentJob?.takeIf { activePaymentMode == PaymentMode.REMOTE && it.isActive }
        val attempt: Any = when (activePaymentMode) {
            PaymentMode.REMOTE -> remotePayment
            PaymentMode.BLUETOOTH -> cardReaderPaymentController
            null -> null
        } ?: return
        // One request for each collection, however many times the POS locks.
        if (lockCancellation?.attempt === attempt) return
        val cancellation = LockCancellation(
            attempt = attempt,
            orderId = dataState.value.orderId,
            siteId = selectedSite.getOrNull()?.id,
            isTapToPay = isTapToPayPayment,
        )
        lockCancellation = cancellation
        // Runs on its own so an unlock cannot leave a Canceled result waiting for this answer.
        viewModelScope.launch {
            var isRequested = false
            try {
                if (lockCancellation !== cancellation || !accessSession.state.value.isLocked) return@launch
                isRequested = if (remotePayment != null) {
                    remoteReaderPaymentFlow.cancelWaitingForInput()
                } else {
                    cardReaderFacade.cancelPaymentWaitingForInput()
                }
            } finally {
                if (!isRequested && lockCancellation === cancellation) lockCancellation = null
                cancellation.isRequested.complete(isRequested)
            }
        }
    }

    private suspend fun isStoppedForLock(
        controller: CardReaderPaymentController,
        paymentState: CardReaderPaymentOrRefundState,
    ): Boolean = when (paymentState) {
        is CardReaderPaymentState.PaymentFailed ->
            endLockCancellation(controller, isCanceled = paymentState.errorType == PaymentFlowError.Canceled)
        is CardReaderPaymentState.PaymentCapturing,
        is CardReaderPaymentState.PaymentSuccessful -> endLockCancellation(controller, isCanceled = false)
        else -> false
    }

    // Ends the lock's request with the collection's result. Only a Canceled result that this POS asked for
    // counts as the lock's stop. Any other result, or a customer who cancels without that request, is
    // handled as usual.
    private suspend fun endLockCancellation(attempt: Any, isCanceled: Boolean): Boolean {
        val cancellation = lockCancellation?.takeIf { it.attempt === attempt } ?: return false
        val isStopped = isCanceled && cancellation.isRequested.await()
        if (lockCancellation !== cancellation) return false
        if (isStopped) {
            if (cancellation.isTapToPay) returnToCheckoutAfterTapToPayFailed()
            if (lockCancellation === cancellation) {
                cancellation.isStopped = true
                restartPaymentStoppedForLock()
            }
        } else {
            lockCancellation = null
        }
        return isStopped
    }

    private fun restartPaymentStoppedForLock() {
        val stopped = lockCancellation?.takeIf { it.isStopped } ?: return
        if (accessSession.state.value.isLocked) return
        viewModelScope.launch {
            val order = totalsRepository.getOrderById(stopped.orderId) ?: return@launch
            if (!isRestartDue(stopped)) return@launch
            if (stopped.isTapToPay) {
                launchTapToPayConnect(stopped.orderId, restart = stopped)
                return@launch
            }
            val checkout = buildWooPosTotalsViewState(order)
            if (!isRestartDue(stopped)) return@launch
            cancelPaymentAction()
            showCheckoutAndCollectPayment(order, checkout)
        }
    }

    // The stop stays recorded until the restart starts, so a payment method switch, a new sale or a relock
    // while the restart suspends cancels or postpones it.
    private fun isRestartDue(stopped: LockCancellation): Boolean {
        if (lockCancellation !== stopped || accessSession.state.value.isLocked) return false
        if (stopped.orderId == dataState.value.orderId && stopped.siteId == selectedSite.getOrNull()?.id) return true
        lockCancellation = null
        return false
    }

    private fun trackTapToPayUnavailableReasonIfNeeded() {
        if (!isTapToPayAvailable.isFeatureFlagEnabled()) return
        viewModelScope.launch {
            when (val result = tapToPayAvailabilityStatus()) {
                is TapToPayAvailabilityStatus.Result.NotAvailable ->
                    paymentsFlowTracker.trackTapToPayNotAvailableReason(result, TAP_TO_PAY_SOURCE)
                else -> Unit
            }
        }
    }

    private fun observeCardReaderStatus() {
        viewModelScope.launch {
            effectiveReaderStatusProvider.flow
                .combine(dataState) { effective, data -> effective to data }
                .collect { (effective, data) -> handleReaderStatus(effective, data) }
        }
    }

    private suspend fun handleReaderStatus(effective: WooPosEffectiveReaderStatus, data: TotalsDataState) {
        if (isTapToPayPayment) return
        if (isCaptureStarting) return
        val state = uiState.value as? WooPosTotalsViewState.Checkout ?: return
        if (!state.isCardPaymentEnabledForCountry) return
        when (effective) {
            WooPosEffectiveReaderStatus.RemoteConnected -> handleRemoteConnected(state, data)
            WooPosEffectiveReaderStatus.BluetoothConnected -> handleBluetoothConnected(state, data)
            WooPosEffectiveReaderStatus.Connecting,
            WooPosEffectiveReaderStatus.Disconnected -> handleReaderDisconnected(state)
            WooPosEffectiveReaderStatus.Reconnecting -> Unit
        }
    }

    private suspend fun handleRemoteConnected(state: WooPosTotalsViewState.Checkout, data: TotalsDataState) {
        if (state.readerStatus !is WooPosTotalsViewState.ReaderStatus.ReadyForPayment) {
            uiState.value = state.copy(readerStatus = buildPreparingReaderStatusState())
        }
        if (data.orderId != EMPTY_ORDER_ID) collectPaymentRemote()
    }

    private suspend fun handleBluetoothConnected(state: WooPosTotalsViewState.Checkout, data: TotalsDataState) {
        // Built-in (Tap to Pay) reader sessions are user-driven via the TTP CTA.
        // Auto-collecting against a still-connected built-in reader from a previous
        // transaction would block other payment methods on the next checkout.
        val btStatus = cardReaderFacade.readerStatus.value
        if (btStatus is Connected && ReaderType.isBuiltInReaderType(btStatus.cardReader.type)) {
            uiState.value = state.copy(readerStatus = buildTotalsReaderNotConnectedError())
            return
        }
        if (state.readerStatus !is WooPosTotalsViewState.ReaderStatus.ReadyForPayment) {
            uiState.value = state.copy(readerStatus = buildPreparingReaderStatusState())
        }
        if (data.orderId != EMPTY_ORDER_ID) collectPayment()
    }

    private fun handleReaderDisconnected(state: WooPosTotalsViewState.Checkout) {
        uiState.value = state.copy(readerStatus = buildTotalsReaderNotConnectedError())
        cancelPaymentAction()
    }

    private fun buildPreparingReaderStatusState() = WooPosTotalsViewState.ReaderStatus.Preparing(
        title = resourceProvider.getString(R.string.woopos_totals_reader_getting_ready),
        subtitle = resourceProvider.getString(R.string.woopos_totals_reader_checking_order)
    )

    private fun cancelPaymentAction() {
        cardReaderPaymentController?.onBackPressed()
        stopPaymentCollection()
    }

    private fun stopPaymentCollection() {
        lockCancellation = null
        cardReaderPaymentController?.stop()
        if (isTapToPayPayment) {
            isTTPPaymentInProgress = false
        }
        resetTapToPayProgress()
        cancelRemotePaymentAction()
        activePaymentMode = null
        cancelTapToPayConnect()
    }

    private fun cancelTapToPayConnect() {
        val connectJob = tapToPayConnectJob ?: return
        tapToPayConnectJob = null
        connectJob.cancel()
        viewModelScope.launch {
            withTimeoutOrNull(TAP_TO_PAY_CONNECT_SETTLE_TIMEOUT_MS) {
                cardReaderFacade.readerStatus.first { it !is CardReaderStatus.Connecting }
            }
            if (!isTapToPayPayment) builtInReaderConnector.disconnectIfConnected()
        }
    }

    private fun cancelCreateOrderDraftAction() {
        createDraftOrderJob?.cancel()
    }

    @Suppress("CyclomaticComplexMethod")
    fun onUIEvent(event: WooPosTotalsUIEvent) {
        when (event) {
            is WooPosTotalsUIEvent.OnNewTransactionClicked -> viewModelScope.launch {
                childrenToParentEventSender.sendToParent(OnNewTransactionStarted)
                totalsAnalyticsTracker.trackCreateNewOrderTapped()
            }

            is WooPosTotalsUIEvent.RetryOrderCreationClicked -> {
                createOrderDraft(dataState.value.itemClickedDataList)
            }

            WooPosTotalsUIEvent.OnStartReceiptFlowClicked -> handleEmailReceiptClicked()

            WooPosTotalsUIEvent.OnPrintReceiptClicked ->
                printReceiptCoordinator.onPrintReceiptClicked(dataState.value.orderId)

            WooPosTotalsUIEvent.OnCashPaymentClicked -> handleOtherPaymentMethodClicked(OtherPaymentMethod.CASH)

            WooPosTotalsUIEvent.OnTapToPayClicked -> startTapToPayPayment()

            WooPosTotalsUIEvent.OnMarkOrderAsPaidClicked ->
                handleOtherPaymentMethodClicked(OtherPaymentMethod.MARK_ORDER_AS_PAID)

            WooPosTotalsUIEvent.OnScanToPayClicked -> handleOtherPaymentMethodClicked(OtherPaymentMethod.SCAN_TO_PAY)

            is WooPosTotalsUIEvent.OnFineLocationPermissionResult ->
                onFineLocationPermissionResult(event.granted)

            is WooPosTotalsUIEvent.OnAllPaymentMethodsVisibilityChanged ->
                handleAllPaymentMethodsVisibilityChanged(event.isVisible)

            WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedPayment -> handleGoBackToCheckoutClickedWhenPaymentFailed()

            WooPosTotalsUIEvent.RetryFailedTransactionClicked -> handleRetryFailedTransactionClicked()

            WooPosTotalsUIEvent.ConnectReaderClicked -> {
                viewModelScope.launch {
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.ShowCardReaderConnectionDialog)
                }
            }

            WooPosTotalsUIEvent.OnBackClicked -> handleBackPress()

            WooPosTotalsUIEvent.OnScreenResumed -> handleScreenResumed()

            WooPosTotalsUIEvent.GoBackToCheckoutAfterFailedCouponValidation -> handleEditOrderClicked()

            WooPosTotalsUIEvent.OnRemoveCouponsClicked -> handleRemoveCouponsClicked()

            WooPosTotalsUIEvent.GoBackToOrderEditAfterProductNotFound -> handleEditOrderClickedAfterProductNotFound()

            WooPosTotalsUIEvent.OnRemoveProductsClicked -> handleRemoveProductsClicked()
        }
    }

    private fun handleEmailReceiptClicked() {
        printReceiptCoordinator.ignorePendingFailure()
        viewModelScope.launch {
            totalsAnalyticsTracker.trackEmailReceiptTapped()
            childrenToParentEventSender.sendToParent(
                ToEmailReceipt(dataState.value.orderId)
            )
        }
    }

    private fun listenPrintReceiptEvents() {
        viewModelScope.launch {
            printReceiptCoordinator.events.collect { event ->
                when (event) {
                    WooPosPrintReceiptEvent.ShowPrinterSetup ->
                        childrenToParentEventSender.sendToParent(ChildToParentEvent.ShowReceiptPrinterSetupDialog)

                    is WooPosPrintReceiptEvent.PrintFailed -> {
                        if (event.orderId != dataState.value.orderId) return@collect
                        childrenToParentEventSender.sendToParent(
                            ChildToParentEvent.ShowPrintReceiptFailureDialog(event.failure)
                        )
                    }
                }
            }
        }
    }

    private fun handleOtherPaymentMethodClicked(method: OtherPaymentMethod) = viewModelScope.launch {
        val orderId = dataState.value.orderId
        if (orderId == EMPTY_ORDER_ID) {
            wooPosLogWrapper.e("$method tapped before order draft was created")
            return@launch
        }
        // The card reader must not take a card while the order is being paid another way.
        stopPaymentCollection()
        (uiState.value as? WooPosTotalsViewState.Checkout)?.let {
            uiState.value = it.copy(readerStatus = WooPosTotalsViewState.ReaderStatus.Unavailable)
        }
        when (method) {
            OtherPaymentMethod.CASH -> {
                totalsAnalyticsTracker.trackCashPaymentTapped()
                childrenToParentEventSender.sendToParent(ToCashPayment(orderId))
            }
            OtherPaymentMethod.SCAN_TO_PAY -> {
                totalsAnalyticsTracker.trackCheckoutScanToPayPaymentTapped()
                childrenToParentEventSender.sendToParent(ToScanToPay(orderId))
            }
            OtherPaymentMethod.MARK_ORDER_AS_PAID -> {
                totalsAnalyticsTracker.trackCheckoutMarkAsPaidTapped()
                childrenToParentEventSender.sendToParent(ToMarkOrderAsPaid(orderId))
            }
        }
    }

    private fun handleScreenResumed() {
        if (activePaymentMode != null) return
        viewModelScope.launch { handleReaderStatus(effectiveReaderStatusProvider.current(), dataState.value) }
    }

    private fun handleAllPaymentMethodsVisibilityChanged(isVisible: Boolean) {
        val checkout = uiState.value as? WooPosTotalsViewState.Checkout ?: return
        uiState.value = checkout.copy(isAllPaymentMethodsBottomSheetVisible = isVisible)
    }

    private fun startTapToPayPayment() {
        val orderId = dataState.value.orderId
        if (orderId == EMPTY_ORDER_ID) {
            wooPosLogWrapper.e("Tap to Pay tapped before order draft was created")
            return
        }
        viewModelScope.launch { totalsAnalyticsTracker.trackCheckoutTapToPayPaymentTapped() }
        launchTapToPayConnect(orderId)
    }

    private fun launchTapToPayConnect(orderId: Long, restart: LockCancellation? = null) {
        if (cardPaymentEnabledForCountry == false) return
        if (isTapToPayPayment) return
        isTapToPayPayment = true
        setTapToPayInProgress(true)
        viewModelScope.launch { attemptTapToPayConnect(orderId, restart) }
    }

    private suspend fun attemptTapToPayConnect(orderId: Long, restart: LockCancellation?) {
        if (!networkStatus.isConnected()) {
            if (restart != null && lockCancellation === restart) lockCancellation = null
            childrenToParentEventSender.sendToParent(
                ToastMessageDisplayed(resourceProvider.getString(R.string.woopos_no_internet_message))
            )
            resetTapToPayProgress()
            return
        }
        val connection = viewModelScope.async { builtInReaderConnector.connect() }
        tapToPayConnectJob = connection
        val result = connection.await()
        if (tapToPayConnectJob !== connection) return
        tapToPayConnectJob = null
        if (restart != null && result.isSuccess && !isRestartDue(restart)) {
            // Relocked while connecting: no collection starts behind the lock. The next unlock restarts it.
            builtInReaderConnector.disconnectIfConnected()
            resetTapToPayProgress()
            restartPaymentStoppedForLock()
            return
        }
        result.fold(
            onSuccess = {
                activePaymentMode = PaymentMode.BLUETOOTH
                createCardReaderPaymentController(orderId, CardReaderType.BUILT_IN)
                cardReaderPaymentController?.start()
                listenToPaymentState(orderId)
            },
            onFailure = { error ->
                wooPosLogWrapper.e("Tap to Pay connection failed", error)
                if (restart != null && lockCancellation === restart) lockCancellation = null
                resetTapToPayProgress()
                when (error) {
                    is MissingFineLocationPermissionException ->
                        viewModelScope.launch {
                            _screenEvents.emit(WooPosTotalsScreenEvent.RequestFineLocationPermission)
                        }

                    is BuiltInReaderDiscoveryFailedException -> {
                        val reason = error.message?.takeIf { it.isNotBlank() }
                        val toastMessage = if (reason != null) {
                            resourceProvider.getString(
                                R.string.woopos_tap_to_pay_payment_failed_with_reason_message,
                                reason,
                            )
                        } else {
                            resourceProvider.getString(R.string.woopos_tap_to_pay_payment_failed_message)
                        }
                        childrenToParentEventSender.sendToParent(ToastMessageDisplayed(toastMessage))
                    }

                    else -> childrenToParentEventSender.sendToParent(
                        ToastMessageDisplayed(
                            resourceProvider.getString(R.string.woopos_tap_to_pay_payment_failed_message)
                        )
                    )
                }
            }
        )
    }

    private fun resetTapToPayProgress() {
        isTapToPayPayment = false
        setTapToPayInProgress(false)
    }

    private fun setTapToPayInProgress(inProgress: Boolean) {
        setTapToPayProgress(if (inProgress) WooPosTotalsViewState.TapToPayProgress.Preparing else null)
    }

    private fun setTapToPayProgress(progress: WooPosTotalsViewState.TapToPayProgress?) {
        val checkout = uiState.value as? WooPosTotalsViewState.Checkout ?: return
        if (checkout.tapToPayProgress != progress) {
            uiState.value = checkout.copy(tapToPayProgress = progress)
        }
    }

    private fun ensurePaymentInProgressStateForTapToPay() {
        if (uiState.value !is PaymentInProgress) {
            uiState.value = buildPaymentInProgressState()
        }
    }

    private fun onFineLocationPermissionResult(granted: Boolean) {
        if (!granted) {
            viewModelScope.launch {
                childrenToParentEventSender.sendToParent(
                    ToastMessageDisplayed(
                        resourceProvider.getString(R.string.woopos_tap_to_pay_missing_location_permission_message)
                    )
                )
            }
            return
        }
        val orderId = dataState.value.orderId
        if (orderId == EMPTY_ORDER_ID) return
        launchTapToPayConnect(orderId)
    }

    private fun handleGoBackToCheckoutClickedWhenPaymentFailed() {
        if (isPaymentInFlight()) return
        leaveFailedPayment {
            if (isTapToPayFlowActive()) {
                returnToCheckoutAfterTapToPayFailed()
            } else {
                childrenToParentEventSender.sendToParent(ChildToParentEvent.GoBackToCheckoutAfterFailedPayment)
                retryPaymentCollectionFromScratch()
            }
        }
    }

    private fun leaveFailedPayment(leave: suspend () -> Unit) {
        if (leaveFailedPaymentJob?.isActive == true) return
        val paymentStateWhenLeaving = cardReaderPaymentController?.paymentState?.value
        leaveFailedPaymentJob = viewModelScope.launch {
            val unconfirmedPaymentStatus = fetchUnconfirmedPaymentStatus()
            if (cardReaderPaymentController?.paymentState?.value !== paymentStateWhenLeaving) return@launch
            when (unconfirmedPaymentStatus) {
                UnconfirmedPaymentStatus.PAID -> retryBluetoothFailedTransaction()
                UnconfirmedPaymentStatus.NOT_PAID -> leave()
                UnconfirmedPaymentStatus.UNKNOWN -> showPaymentStatusCheckFailedToast()
            }
        }
    }

    private suspend fun showPaymentStatusCheckFailedToast() {
        childrenToParentEventSender.sendToParent(
            ToastMessageDisplayed(resourceProvider.getString(R.string.woopos_payment_status_check_failed_message))
        )
    }

    private suspend fun fetchUnconfirmedPaymentStatus(): UnconfirmedPaymentStatus {
        val failedPayment = cardReaderPaymentController?.paymentState?.value as? CardReaderPaymentState.PaymentFailed
        return when (failedPayment?.errorType == PaymentFlowError.CaptureOutcomeUnknown) {
            true -> fetchServerPaymentStatus()
            false -> UnconfirmedPaymentStatus.NOT_PAID
        }
    }

    private suspend fun fetchServerPaymentStatus(): UnconfirmedPaymentStatus {
        val orderOnServer = totalsRepository.fetchOrderById(dataState.value.orderId)
        return when {
            orderOnServer == null -> UnconfirmedPaymentStatus.UNKNOWN
            orderOnServer.isOrderPaid -> UnconfirmedPaymentStatus.PAID
            else -> UnconfirmedPaymentStatus.NOT_PAID
        }
    }

    private fun isTapToPayFlowActive(): Boolean = isTapToPayPayment || lastFailedPaymentWasTapToPay()

    private fun lastFailedPaymentWasTapToPay(): Boolean =
        cardReaderPaymentController?.paymentState?.value is
        CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment

    private suspend fun returnToCheckoutAfterTapToPayFailed() {
        cardReaderPaymentController?.stop()
        cardReaderPaymentController = null
        isTTPPaymentInProgress = false
        builtInReaderConnector.disconnectIfConnected()
        isTapToPayPayment = false
        childrenToParentEventSender.sendToParent(
            ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout
        )
        val order = totalsRepository.getOrderById(dataState.value.orderId)
        checkNotNull(order)
        uiState.value = buildWooPosTotalsViewState(order)
    }

    private fun handleRetryFailedTransactionClicked() {
        viewModelScope.launch {
            when (activePaymentMode) {
                PaymentMode.REMOTE -> {
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout)
                    retryPaymentCollectionFromScratch()
                }
                PaymentMode.BLUETOOTH -> retryBluetoothFailedTransaction()
                null -> error("Retry failed transaction clicked but no active payment mode")
            }
        }
    }

    private suspend fun retryBluetoothFailedTransaction() {
        when (val paymentState = cardReaderPaymentController?.paymentState?.value) {
            is CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment -> {
                when {
                    paymentState.onRetry != null -> paymentState.onRetry!!()
                    else -> {
                        childrenToParentEventSender.sendToParent(
                            ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout
                        )
                        retryPaymentCollectionFromScratch()
                    }
                }
            }

            is CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment -> {
                val sdkRetry = paymentState.onRetry
                if (sdkRetry != null) {
                    isTapToPayPayment = true
                    sdkRetry.invoke()
                } else {
                    returnToCheckoutAfterTapToPayFailed()
                }
            }

            null,
            is CardReaderPaymentState.LoadingData,
            CardReaderPaymentState.ReFetchingOrder,
            is CardReaderPaymentState.ProcessingPayment,
            is CardReaderPaymentState.PrintingReceipt,
            is CardReaderPaymentState.PaymentCapturing,
            is CardReaderPaymentState.PaymentSuccessful,
            CardReaderPaymentState.SharingReceipt,
            is CardReaderPaymentOrRefundState.CardReaderInteracRefundState ->
                wooPosLogWrapper.e("Retry failed transaction clicked but payment state is not PaymentFailed")
        }
    }

    private fun handleBackPress() {
        viewModelScope.launch {
            when (state.value) {
                is PaymentFailed, is PaymentInProgress -> {
                    if (isPaymentInFlight()) return@launch

                    leaveFailedPayment {
                        if (isTapToPayFlowActive()) {
                            returnToCheckoutAfterTapToPayFailed()
                        } else {
                            childrenToParentEventSender.sendToParent(
                                ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout
                            )
                            retryPaymentCollectionFromScratch()
                        }
                    }
                }

                is WooPosTotalsViewState.PaymentSuccess -> {
                    childrenToParentEventSender.sendToParent(OnNewTransactionStarted)
                }

                else -> {
                    cancelCreateOrderDraftAction()
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.BackFromCheckoutToCartClicked)
                }
            }
        }
    }

    private fun isPaymentInFlight(): Boolean {
        return when (activePaymentMode) {
            PaymentMode.BLUETOOTH -> {
                val paymentState = cardReaderPaymentController?.paymentState?.value
                paymentState is CardReaderPaymentState.ProcessingPayment ||
                    paymentState is CardReaderPaymentState.PaymentCapturing
            }
            PaymentMode.REMOTE -> remotePaymentJob?.isActive == true
            null -> false
        }
    }

    private fun handleEditOrderClicked() {
        viewModelScope.launch {
            childrenToParentEventSender.sendToParent(ChildToParentEvent.BackFromCheckoutToCartClicked)
        }
    }

    private fun handleEditOrderClickedAfterProductNotFound() {
        viewModelScope.launch {
            totalsAnalyticsTracker.trackCheckoutOutdatedItemDetectedEditOrderTapped()
            childrenToParentEventSender.sendToParent(ChildToParentEvent.BackFromCheckoutToCartClicked)
        }
    }

    private fun handleRemoveCouponsClicked() {
        viewModelScope.launch {
            childrenToParentEventSender.sendToParent(ChildToParentEvent.RemoveCouponsClicked)
        }
    }

    private fun handleRemoveProductsClicked() {
        viewModelScope.launch {
            totalsAnalyticsTracker.trackCheckoutOutdatedItemDetectedRemoveTapped()
            val itemIdsToRemove: List<Long> = deletedVariationFromApiError?.let { missingVariation ->
                listOf(missingVariation)
            } ?: getProductsIdsMissingFromOrder(requireNotNull(newOrder))

            childrenToParentEventSender.sendToParent(
                ChildToParentEvent.RemoveProductsClicked(itemIdsToRemove)
            )
            deletedVariationFromApiError = null
        }
    }

    private suspend fun retryPaymentCollectionFromScratch() {
        cancelPaymentAction()
        val order = totalsRepository.getOrderById(dataState.value.orderId)
        checkNotNull(order)
        showCheckoutAndCollectPayment(order, buildWooPosTotalsViewState(order))
    }

    private fun showCheckoutAndCollectPayment(order: Order, checkout: WooPosTotalsViewState.Checkout) {
        uiState.value = checkout
        if (effectiveReaderStatusProvider.current() == WooPosEffectiveReaderStatus.RemoteConnected) {
            collectPaymentRemote(orderOverride = order)
        } else {
            collectPayment()
        }
    }

    private fun collectPayment() {
        if (cardPaymentEnabledForCountry == false) return
        if (!networkStatus.isConnected()) {
            viewModelScope.launch {
                childrenToParentEventSender.sendToParent(
                    ToastMessageDisplayed(
                        message = resourceProvider.getString(R.string.woopos_no_internet_message)
                    )
                )
            }
        } else {
            val orderId = dataState.value.orderId
            check(orderId != EMPTY_ORDER_ID)
            val readerStatus = cardReaderFacade.readerStatus.value
            if (
                readerStatus is Connected &&
                !ReaderType.isBuiltInReaderType(readerStatus.cardReader.type) &&
                dataState.value.orderTotal?.compareTo(BigDecimal.ZERO) == 1
            ) {
                val state = uiState.value
                check(state is WooPosTotalsViewState.Checkout)
                check(uiState.value is WooPosTotalsViewState.Checkout)
                activePaymentMode = PaymentMode.BLUETOOTH
                createCardReaderPaymentController(orderId)
                cardReaderPaymentController?.start()
                listenToPaymentState(orderId)
            }
        }
    }

    private fun collectPaymentRemote(orderOverride: Order? = null) {
        if (cardPaymentEnabledForCountry == false || remotePaymentJob?.isActive == true) return
        if (!networkStatus.isConnected()) {
            viewModelScope.launch {
                childrenToParentEventSender.sendToParent(
                    ToastMessageDisplayed(
                        message = resourceProvider.getString(R.string.woopos_no_internet_message)
                    )
                )
            }
            return
        }
        val orderId = dataState.value.orderId
        if (orderId == EMPTY_ORDER_ID) return
        if (dataState.value.orderTotal?.compareTo(BigDecimal.ZERO) != 1) return

        lockCancellation = null
        activePaymentMode = PaymentMode.REMOTE
        remotePaymentJob = viewModelScope.launch {
            val order = orderOverride ?: totalsRepository.getOrderById(orderId) ?: run {
                wooPosLogWrapper.e("Remote payment: order $orderId not found")
                return@launch
            }
            val state = uiState.value
            if (state is WooPosTotalsViewState.Checkout) {
                uiState.value = state.copy(
                    readerStatus = WooPosTotalsViewState.ReaderStatus.ReadyForPayment(
                        title = resourceProvider.getString(
                            R.string.woopos_totals_reader_ready_for_payment_title
                        ),
                        subtitle = resourceProvider.getString(
                            R.string.woopos_totals_reader_ready_for_payment_subtitle
                        ),
                    )
                )
                childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentCollecting)
            }
            val payment = coroutineContext.job
            val result = remoteReaderPaymentFlow.collect(
                order = order,
                onCaptureStarting = {
                    endLockCancellation(payment, isCanceled = false)
                    handleCapturingPaymentState()
                },
            )
            when (result) {
                WooPosRemoteReaderPaymentFlow.Result.Completed -> {
                    endLockCancellation(payment, isCanceled = false)
                    notifyOrderPaidByCard(orderId, cardDetails = null)
                }
                is WooPosRemoteReaderPaymentFlow.Result.Failed -> {
                    val isCanceled = result.errorType == CardPaymentStatusErrorType.Canceled
                    if (endLockCancellation(payment, isCanceled)) return@launch
                    showRemotePaymentFailed(result.message)
                }
            }
        }
    }

    private suspend fun showRemotePaymentFailed(message: String) {
        uiState.value = PaymentFailed(
            title = resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title),
            subtitle = message,
            retryPaymentButtonLabel = resourceProvider.getString(R.string.woo_pos_payment_failed_try_again),
            isReturnToCheckoutButtonVisible = true,
        )
        childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentFailed)
    }

    private fun cancelRemotePaymentAction() {
        if (remotePaymentJob?.isActive == true) {
            totalsAnalyticsTracker.clearPaymentConfirmation()
        }
        remotePaymentJob?.cancel()
        remotePaymentJob = null
    }

    private fun listenUpEvents() {
        viewModelScope.launch {
            parentToChildrenEventReceiver.events.collect { event ->
                when (event) {
                    is ParentToChildrenEvent.CheckoutClicked -> {
                        onCartDataReceived(event.itemClickedDataList)
                        totalsAnalyticsTracker.incrementCheckoutButtonTaps()
                    }

                    is ParentToChildrenEvent.BackFromCheckoutToCartClicked -> {
                        cancelPaymentAction()
                        cancelCreateOrderDraftAction()
                        uiState.value = InitialState
                    }

                    is ParentToChildrenEvent.OrderSuccessfullyPaid -> {
                        if (event.paymentMethod == PaymentMethod.CASH) {
                            // Cancel payment intent if order is marked completed by cash
                            cancelPaymentAction()
                        }
                        showSuccessfulPaymentState(event.paymentMethod)
                        performIncrementalSyncUseCase.execute(WooPosIncrementalSyncReason.AFTER_SUCCESSFUL_PAYMENT)
                    }

                    is ParentToChildrenEvent.CouponsRemoved -> {
                        onCartDataReceived(event.cartDataList)
                    }

                    is ParentToChildrenEvent.ProductsRemoved -> {
                        if (event.cartDataList.isNotEmpty()) {
                            onCartDataReceived(event.cartDataList)
                        } else {
                            childrenToParentEventSender.sendToParent(
                                ChildToParentEvent.BackFromCheckoutToCartClicked
                            )
                        }
                    }

                    ParentToChildrenEvent.ReceiptPrinterConnected ->
                        printReceiptCoordinator.onPrinterConnected(dataState.value.orderId)

                    is ParentToChildrenEvent.PrintReceiptFailureActionSelected -> when (event.action) {
                        WooPosPrintReceiptFailureAction.Retry ->
                            printReceiptCoordinator.onPrintRetryClicked(dataState.value.orderId)

                        WooPosPrintReceiptFailureAction.EmailReceipt -> handleEmailReceiptClicked()
                    }

                    is ParentToChildrenEvent.SearchEvent.RecentSearchSelected,
                    is ParentToChildrenEvent.ItemClickedInItemsList,
                    is ParentToChildrenEvent.SearchEvent.ChangedQuery,
                    ParentToChildrenEvent.SearchEvent.Finished,
                    is ParentToChildrenEvent.OrderCreated,
                    ParentToChildrenEvent.SearchEvent.Started,
                    ParentToChildrenEvent.RemoveCouponsClicked,
                    ParentToChildrenEvent.RefreshProductList,
                    ParentToChildrenEvent.CouponsValidationFailed,
                    is ParentToChildrenEvent.BarcodeEvent,
                    is ParentToChildrenEvent.RemoveProductsClicked,
                    is ParentToChildrenEvent.MissingVariationEvent,
                    is ParentToChildrenEvent.SettingsEvent,
                    is ParentToChildrenEvent.CustomAmountSubmitted -> Unit
                }
            }
        }
    }

    private fun onCartDataReceived(newCartData: List<WooPosItemsViewModel.ItemClickedData>) {
        lockCancellation = null
        deletedVariationFromApiError = null
        dataState.value = dataState.value.copy(itemClickedDataList = newCartData)
        createOrderDraft(dataState.value.itemClickedDataList)
    }

    private fun listenToPaymentState(orderId: Long) {
        val controller = cardReaderPaymentController
        viewModelScope.launch {
            controller?.paymentState?.collect { paymentState ->
                if (controller !== cardReaderPaymentController) return@collect
                if (isStoppedForLock(controller, paymentState)) return@collect
                if (controller !== cardReaderPaymentController) return@collect
                if (isTapToPayPayment) {
                    handleTapToPayPaymentState(paymentState, orderId)
                } else {
                    handleExternalReaderPaymentState(paymentState, orderId)
                }
            }
        }
        paymentAnalyticsJob?.cancel()
        paymentAnalyticsJob = viewModelScope.launch {
            launch { totalsAnalyticsTracker.trackPaymentStates(cardReaderPaymentController?.paymentState) }
            totalsAnalyticsTracker.trackReaderReadyForCardInput(cardReaderPaymentController?.readerReadyForCardInput)
        }
    }

    private suspend fun notifyOrderPaidByCard(orderId: Long, cardDetails: CardDetails?) {
        printReceiptCoordinator.onOrderPaidByCard(orderId, cardDetails)
        childrenToParentEventSender.sendToParent(ChildToParentEvent.OrderSuccessfullyPaid(PaymentMethod.CARD))
    }

    private suspend fun handleTapToPayPaymentState(paymentState: CardReaderPaymentOrRefundState, orderId: Long) {
        when (paymentState) {
            is CardReaderPaymentState.LoadingData ->
                setTapToPayProgress(WooPosTotalsViewState.TapToPayProgress.SdkActive)

            is CardReaderPaymentState.PaymentCapturing -> ensurePaymentInProgressStateForTapToPay()

            is CardReaderPaymentState.PaymentSuccessful -> {
                isTTPPaymentInProgress = false
                resetTapToPayProgress()
                viewModelScope.launch { builtInReaderConnector.disconnectIfConnected() }
                notifyOrderPaidByCard(orderId, paymentState.cardDetails)
            }

            is CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment -> {
                wooPosLogWrapper.e("Tap to Pay payment failed: ${paymentState.errorType}")
                isTTPPaymentInProgress = false
                if (paymentState.errorType == PaymentFlowError.Canceled) {
                    returnToCheckoutAfterTapToPayFailed()
                } else {
                    resetTapToPayProgress()
                    uiState.value = buildBuiltInPaymentFailedState(paymentState)
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentFailed)
                }
            }

            is CardReaderPaymentState.ProcessingPayment,
            is CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment,
            CardReaderPaymentState.ReFetchingOrder -> Unit

            is CardReaderPaymentOrRefundState.CardReaderInteracRefundState,
            is CardReaderPaymentState.PrintingReceipt,
            CardReaderPaymentState.SharingReceipt ->
                throw IllegalArgumentException(
                    "Payment state: ${paymentState::class.simpleName} not compatible with POS"
                )
        }
    }

    private suspend fun handleExternalReaderPaymentState(
        paymentState: CardReaderPaymentOrRefundState,
        orderId: Long,
    ) {
        when (paymentState) {
            is CardReaderPaymentState.ProcessingPayment -> handleProcessingPaymentState(paymentState)

            is CardReaderPaymentState.LoadingData -> handleReaderLoadingPaymentState()

            is CardReaderPaymentState.PaymentCapturing -> handleCapturingPaymentState()

            is CardReaderPaymentState.PaymentSuccessful ->
                notifyOrderPaidByCard(orderId, paymentState.cardDetails)

            is CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment -> {
                uiState.value = buildPaymentFailedState(paymentState)
                childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentFailed)
            }

            is CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment,
            CardReaderPaymentState.ReFetchingOrder -> Unit

            is CardReaderPaymentOrRefundState.CardReaderInteracRefundState,
            is CardReaderPaymentState.PrintingReceipt,
            CardReaderPaymentState.SharingReceipt ->
                throw IllegalArgumentException(
                    "Payment state: ${paymentState::class.simpleName} not compatible with POS"
                )
        }
    }

    private suspend fun handleCapturingPaymentState() {
        val state = uiState.value
        if (state is WooPosTotalsViewState.Checkout) {
            isCaptureStarting = true
            try {
                uiState.value = state.copy(totals = Totals.Hidden)
                @Suppress("MagicNumber")
                delay(384)
            } finally {
                isCaptureStarting = false
            }
        }
        uiState.value = buildPaymentInProgressState()
        childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentInProgress)
        childrenToParentEventSender.sendToParent(
            NavigationEvent.ReturnHomeFromCashWhenCardPaymentStarted
        )
    }

    private suspend fun handleProcessingPaymentState(paymentState: CardReaderPaymentState.ProcessingPayment) {
        val totalsState = uiState.value
        if (totalsState is WooPosTotalsViewState.Checkout) {
            uiState.value = totalsState.copy(
                readerStatus = WooPosTotalsViewState.ReaderStatus.ReadyForPayment(
                    title = resourceProvider.getString(R.string.woopos_totals_reader_ready_for_payment_title),
                    subtitle = resourceProvider.getString(
                        paymentState.cardReaderHint ?: R.string.woopos_totals_reader_ready_for_payment_subtitle
                    )
                )
            )
        } else {
            val order = totalsRepository.getOrderById(dataState.value.orderId)
            checkNotNull(order)
            uiState.value = buildWooPosTotalsViewState(order)
            childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentCollecting)
        }
    }

    private suspend fun handleReaderLoadingPaymentState() {
        val totalsState = uiState.value
        if (totalsState is WooPosTotalsViewState.Checkout) {
            uiState.value = totalsState.copy(
                readerStatus = WooPosTotalsViewState.ReaderStatus.Preparing(
                    title = resourceProvider.getString(R.string.woopos_totals_reader_getting_ready),
                    subtitle = resourceProvider.getString(R.string.woopos_totals_reader_preparing_reader_for_payment)
                )
            )
        } else {
            val order = totalsRepository.getOrderById(dataState.value.orderId)
            checkNotNull(order)
            uiState.value = buildWooPosTotalsViewState(order)
            childrenToParentEventSender.sendToParent(ChildToParentEvent.PaymentCollecting)
        }
    }

    private fun buildPaymentFailedState(
        state: CardReaderPaymentState.PaymentFailed.ExternalReaderFailedPayment
    ): PaymentFailed = buildPaymentFailedState(state.errorType, isRetryAvailable = state.onRetry != null)

    private fun buildBuiltInPaymentFailedState(
        state: CardReaderPaymentState.PaymentFailed.BuiltInReaderFailedPayment
    ): PaymentFailed = buildPaymentFailedState(state.errorType, isRetryAvailable = state.onRetry != null)

    private fun buildPaymentFailedState(errorType: PaymentFlowError, isRetryAvailable: Boolean): PaymentFailed {
        val isOutcomeUnknown = errorType == PaymentFlowError.CaptureOutcomeUnknown
        val retryButtonLabel = when {
            !isRetryAvailable -> resourceProvider.getString(R.string.woo_pos_payment_failed_try_another_payment_method)
            isOutcomeUnknown -> resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_check_status)
            else -> resourceProvider.getString(R.string.woo_pos_payment_failed_try_again)
        }
        val title = if (isOutcomeUnknown) {
            resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_title)
        } else {
            resourceProvider.getString(R.string.woopos_success_totals_payment_failed_title)
        }
        val subtitle = if (isOutcomeUnknown) {
            resourceProvider.getString(R.string.woopos_totals_payment_not_confirmed_message)
        } else {
            uiStringParser.asString(errorType.message)
        }
        return PaymentFailed(
            title = title,
            subtitle = subtitle,
            retryPaymentButtonLabel = retryButtonLabel,
            isReturnToCheckoutButtonVisible = isRetryAvailable
        )
    }

    private fun buildPaymentInProgressState(): PaymentInProgress {
        return PaymentInProgress(
            title = resourceProvider.getString(
                R.string.woopos_success_totals_payment_processing_title
            ),
            subtitle = resourceProvider.getString(R.string.woopos_success_totals_payment_processing_subtitle)
        )
    }

    override fun onCleared() {
        autoLock.onPaymentInProgressChanged(this, false)
        if (isTapToPayFlowActive()) builtInReaderConnector.disconnectInBackground()
        cardReaderPaymentController?.stop()
        cancelRemotePaymentAction()
    }

    private fun createOrderDraft(itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData>) {
        createDraftOrderJob?.cancel()
        val timingGeneration = totalsAnalyticsTracker.startCheckoutTiming()
        createDraftOrderJob = viewModelScope.launch {
            uiState.value = WooPosTotalsViewState.Loading

            totalsRepository.createOrderFromCartItems(itemClickedDataList = itemClickedDataList)
                .fold(
                    onSuccess = { order ->
                        totalsAnalyticsTracker.orderSyncCompleted(timingGeneration)
                        handleCreatedOrder(order)
                    },
                    onFailure = { error ->
                        onCreateOrderDraftFails(error)
                    }
                )
            createDraftOrderJob = null
        }
    }

    private suspend fun onCreateOrderDraftFails(exception: Throwable) {
        wooPosLogWrapper.e("Order creation failed - $exception")
        val wooError = (exception as? WooException)?.error

        when {
            wooError != null && wooError.type == WooErrorType.INVALID_COUPON -> {
                uiState.value = WooPosTotalsViewState.InvalidCouponError(
                    message = resourceProvider.getString(R.string.woopos_totals_invalid_coupon_error),
                    reason = wooError.message ?: ""
                )
                childrenToParentEventSender.sendToParent(ChildToParentEvent.CouponsValidationFailed)
            }
            wooError != null && wooError.type == WooErrorType.INVALID_VARIATION_ID -> {
                /**
                 * When a variation gets deleted, the server might react in three ways.
                 * 1. Returns an error with `variation_id` in the error data, indicating which variation is invalid.
                 * 2. Returns an error without error data - versions of Woo before the variation_id was added.
                 * 3. Doesn't return an error but the variation is missing from the order - happens on all versions of
                 * Woo and depends on timing of cache. The server knows roughly for 24 hours that a variation was
                 * deleted, but after this period it can't differentiate between deleted variation and variation
                 * that never existed, so it returns a successfully created order but the variation is ignored (this
                 * is consistent behavior with permanently deleted products).
                 */
                if (wooError.errorData?.has("variation_id") == true) {
                    wooError.errorData?.optLong("variation_id", 0L)?.takeIf { it > 0L }?.let {
                        deletedVariationFromApiError = it
                        childrenToParentEventSender.sendToParent(ChildToParentEvent.MissingVariationEvent(it))
                    }
                }

                totalsAnalyticsTracker.trackCheckoutOutdatedItemDetectedScreenShown()
                uiState.value = WooPosTotalsViewState.ProductNotFoundError(
                    message = resourceProvider.getString(R.string.woopos_totals_product_not_found_error),
                    reason = resourceProvider.getString(R.string.woopos_totals_product_not_found_reason),
                    isRemoveProductSupported = deletedVariationFromApiError != null
                )
            }
            wooError != null && wooError.type == WooErrorType.INVALID_PRODUCT_ID -> {
                totalsAnalyticsTracker.trackCheckoutOutdatedItemDetectedScreenShown()
                uiState.value = WooPosTotalsViewState.ProductNotFoundError(
                    message = resourceProvider.getString(R.string.woopos_totals_product_not_found_error),
                    reason = resourceProvider.getString(R.string.woopos_totals_product_not_found_reason),
                    isRemoveProductSupported = false
                )
            }
            else -> {
                uiState.value = WooPosTotalsViewState.Error(
                    resourceProvider.getString(R.string.woopos_totals_order_creation_error)
                )
            }
        }
        totalsAnalyticsTracker.trackOrderCreationFailed(exception)
    }

    private suspend fun handleCreatedOrder(order: Order) {
        totalsAnalyticsTracker.trackOrderCreationSuccess()
        notifyCartAboutOrderCreation(order)
        val notFoundProductIds = getProductsIdsMissingFromOrder(order)

        if (notFoundProductIds.isNotEmpty()) {
            newOrder = order
            uiState.value = WooPosTotalsViewState.ProductNotFoundError(
                message = resourceProvider.getString(R.string.woopos_totals_product_not_found_error),
                reason = resourceProvider.getString(R.string.woopos_totals_product_not_found_reason),
                isRemoveProductSupported = true,
            )
            totalsAnalyticsTracker.trackCheckoutOutdatedItemDetectedScreenShown()
            return
        }
        readyToCollectPayment(order)
    }

    private suspend fun readyToCollectPayment(order: Order) {
        dataState.value = dataState.value.copy(
            orderId = order.id,
            orderTotal = order.total
        )
        uiState.value = buildWooPosTotalsViewState(order)
        if (effectiveReaderStatusProvider.current() == WooPosEffectiveReaderStatus.RemoteConnected) {
            collectPaymentRemote(orderOverride = order)
        } else {
            collectPayment()
        }
    }

    private fun getProductsIdsMissingFromOrder(order: Order): List<Long> {
        val productsInCart = dataState.value.itemClickedDataList
            .filterIsInstance<WooPosItemsViewModel.ItemClickedData.Product>()

        val orderProductIds: Set<Long> = order.items
            .map { it.productId }
            .toSet()

        val orderVariationIds: Set<Long> = order.items
            .mapNotNull { it.variationId.takeIf { id -> id > 0 } }
            .toSet()

        return productsInCart.filter { product ->
            when (product) {
                is WooPosItemsViewModel.ItemClickedData.Product.Simple ->
                    product.id !in orderProductIds
                is WooPosItemsViewModel.ItemClickedData.Product.Variation ->
                    product.id !in orderVariationIds
            }
        }.map { it.id }
    }

    private fun notifyCartAboutOrderCreation(order: Order) {
        viewModelScope.launch {
            val updatedCoupons = mapCouponLines(order)
            childrenToParentEventSender.sendToParent(
                ChildToParentEvent.OrderCreated(
                    WooPosOrderCreatedData(
                        updatedProducts = mapItemLines(order),
                        updatedCoupons = updatedCoupons,
                        wholeCartCouponDiscountApplied = isWholeCartCouponDiscountApplied(updatedCoupons),
                    )
                )
            )
        }
    }

    // Coupons never discount fee lines (custom amounts), so the cart warns about it — but only
    // for whole-cart coupons ("x% off" / "$x off cart"), where a merchant could expect the
    // custom amount to be included, and only once the order response shows the coupon actually
    // produced a discount.
    private suspend fun isWholeCartCouponDiscountApplied(updatedCoupons: List<CouponInfo>): Boolean {
        val discountingCoupons = updatedCoupons.filter { it.discountAmount > BigDecimal.ZERO }
        if (discountingCoupons.isEmpty()) return false
        val appliedCouponIds = dataState.value.itemClickedDataList
            .filterIsInstance<WooPosItemsViewModel.ItemClickedData.Coupon>()
            .map { it.id }
        if (appliedCouponIds.isEmpty()) return false
        return totalsRepository.getCouponsByIds(appliedCouponIds)
            .filter { coupon -> discountingCoupons.any { it.code.equals(coupon.code, ignoreCase = true) } }
            .any { it.appliesToWholeCart() }
    }

    private fun Coupon.appliesToWholeCart(): Boolean =
        (type is Coupon.Type.Percent || type is Coupon.Type.FixedCart) &&
            productIds.isEmpty() &&
            categoryIds.isEmpty()

    private fun mapItemLines(order: Order) = order.items.map {
        val basePrice = if (order.pricesIncludeTax) {
            it.subtotal + it.subtotalTax
        } else {
            it.subtotal
        }
        // `discount` is the ex-tax `subtotal - total` delta from the order response, so it
        // reflects any discount source (coupon or plugin). The half-cent tolerance absorbs
        // server-side rounding.
        val discounted = it.discount > DISCOUNTED_LINE_TOLERANCE
        when {
            it.variationId == 0L -> {
                WooPosOrderCreatedData.ProductInfo.Simple(
                    id = it.productId,
                    name = it.name,
                    finalPrice = it.price,
                    basePrice = basePrice,
                    quantity = it.quantity,
                    discounted = discounted
                )
            }

            else -> {
                WooPosOrderCreatedData.ProductInfo.Variation(
                    id = it.productId,
                    name = it.name,
                    finalPrice = it.price,
                    quantity = it.quantity,
                    basePrice = basePrice,
                    variationId = it.variationId,
                    discounted = discounted
                )
            }
        }
    }

    private fun mapCouponLines(order: Order) = order.couponLines
        .mapNotNull { coupon ->
            coupon.takeIf { it.id != null && !it.discount.isNullOrEmpty() }?.let {
                try {
                    CouponInfo(
                        id = requireNotNull(it.id),
                        code = it.code,
                        discountAmount = BigDecimal(it.discount)
                    )
                } catch (e: NumberFormatException) {
                    wooPosLogWrapper.e(
                        "Parsing coupon failed, discount: ${it.discount}, code: ${it.code}, id: ${it.id}, $e"
                    )
                    null
                }
            } ?: null.also {
                wooPosLogWrapper.e(
                    "Coupon info is null or empty: ${coupon.code}, coupon id: ${coupon.id}"
                )
            }
        }

    private fun showSuccessfulPaymentState(paymentMethod: PaymentMethod) {
        viewModelScope.launch {
            val dataState = dataState.value
            checkNotNull(dataState.orderTotal)
            val template = when (paymentMethod) {
                PaymentMethod.CARD -> R.string.woopos_totals_success_payment_card
                PaymentMethod.CASH -> R.string.woopos_totals_success_payment_cash
                PaymentMethod.SCAN_TO_PAY -> R.string.woopos_totals_success_payment_qr
                PaymentMethod.EXTERNAL -> R.string.woopos_totals_success_payment_external
            }
            val orderTotalText = resourceProvider.getString(
                template,
                priceFormat(dataState.orderTotal)
            )
            uiState.value = WooPosTotalsViewState.PaymentSuccess(
                orderTotalText = orderTotalText
            )
        }
    }

    private suspend fun buildWooPosTotalsViewState(order: Order): WooPosTotalsViewState.Checkout {
        val discountAmount = order.discountTotal
        val subtotalAmount = order.productsTotal
        val customAmountsTotal = order.feesTotal
        val taxAmount = order.totalTax
        val totalAmount = order.total
        val cardEnabled = resolveCardPaymentEnabledForCountry()
        val readerStatus = when {
            !cardEnabled -> WooPosTotalsViewState.ReaderStatus.Unavailable
            totalAmount.compareTo(BigDecimal.ZERO) == 0 -> WooPosTotalsViewState.ReaderStatus.Unavailable
            else -> when (effectiveReaderStatusProvider.current()) {
                WooPosEffectiveReaderStatus.RemoteConnected,
                WooPosEffectiveReaderStatus.BluetoothConnected -> buildPreparingReaderStatusState()
                WooPosEffectiveReaderStatus.Connecting,
                WooPosEffectiveReaderStatus.Reconnecting,
                WooPosEffectiveReaderStatus.Disconnected -> buildTotalsReaderNotConnectedError()
            }
        }
        return WooPosTotalsViewState.Checkout(
            totals = Totals.Visible(
                orderDiscountText = if (discountAmount > BigDecimal.ZERO) {
                    "-${priceFormat(discountAmount)}"
                } else {
                    null
                },
                orderSubtotalText = priceFormat(subtotalAmount),
                orderCustomAmountsText = if (customAmountsTotal > BigDecimal.ZERO) {
                    priceFormat(customAmountsTotal)
                } else {
                    null
                },
                orderTaxText = priceFormat(taxAmount),
                orderTotalText = priceFormat(totalAmount),
            ),
            readerStatus = readerStatus,
            isCardPaymentEnabledForCountry = cardEnabled,
            isTapToPayAvailable = cardEnabled && isTapToPayAvailable(),
            isScanToPayEnabled = featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_SCAN_TO_PAY),
            isMarkOrderAsPaidEnabled = featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_MARK_ORDER_AS_PAID),
        )
    }

    private fun buildTotalsReaderNotConnectedError(): WooPosTotalsViewState.ReaderStatus.Disconnected =
        WooPosTotalsViewState.ReaderStatus.Disconnected(
            title = resourceProvider.getString(R.string.woopos_success_totals_error_reader_not_connected_title),
            subtitle = resourceProvider.getString(R.string.woopos_success_totals_error_reader_not_connected_subtitle),
            actionButtonLabel = resourceProvider.getString(
                R.string.woopos_success_totals_error_reader_not_connected_cta_button_label
            ),
        )

    @Parcelize
    private data class TotalsDataState(
        val orderId: Long = EMPTY_ORDER_ID,
        val orderTotal: BigDecimal? = null,
        val itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData> = emptyList()
    ) : Parcelable

    private enum class PaymentMode {
        BLUETOOTH,
        REMOTE,
    }

    private class LockCancellation(
        val attempt: Any,
        val orderId: Long,
        val siteId: Int?,
        val isTapToPay: Boolean,
    ) {
        val isRequested = CompletableDeferred<Boolean>()
        var isStopped = false
    }

    private enum class OtherPaymentMethod {
        CASH,
        SCAN_TO_PAY,
        MARK_ORDER_AS_PAID,
    }

    private enum class UnconfirmedPaymentStatus {
        PAID,
        NOT_PAID,
        UNKNOWN,
    }
}
