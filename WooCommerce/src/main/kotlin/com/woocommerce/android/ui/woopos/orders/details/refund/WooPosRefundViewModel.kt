package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.cardreader.connection.CardReaderStatus.Connected
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Refund
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.payments.refunds.RefundCalculationFlow
import com.woocommerce.android.ui.payments.refunds.ResolveRefundFlow
import com.woocommerce.android.ui.payments.refunds.ServerRefundAvailabilityCache
import com.woocommerce.android.ui.woopos.cardreader.WooPosCardReaderFacade
import com.woocommerce.android.ui.woopos.common.data.WooPosRetrieveOrderRefunds
import com.woocommerce.android.ui.woopos.orders.WooPosGetPaymentMethod
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersCoordinator
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersDataSource
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.RefundFlow
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.RefundPreconditionReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.PriceUtils
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.viewmodel.ResourceProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.refunds.WCRefundPreview
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.RoundingMode

@Suppress("LongParameterList", "LargeClass")
@HiltViewModel(assistedFactory = WooPosRefundViewModel.Factory::class)
class WooPosRefundViewModel @AssistedInject constructor(
    @Assisted private val orderId: Long,
    private val ordersDataSource: WooPosOrdersDataSource,
    private val retrieveOrderRefunds: WooPosRetrieveOrderRefunds,
    private val getRefundableItems: WooPosGetRefundableItems,
    private val getRefundItemImageUrls: WooPosGetRefundItemImageUrls,
    private val groupRefundItems: WooPosGroupRefundItems,
    private val buildRefundLineItems: WooPosBuildRefundLineItems,
    private val refundPreview: WooPosRefundPreview,
    private val resolveRefundFlow: ResolveRefundFlow,
    private val serverRefundAvailabilityCache: ServerRefundAvailabilityCache,
    private val calculateRefundSubtotal: WooPosCalculateRefundSubtotal,
    private val calculateRefundTax: WooPosCalculateRefundTax,
    private val resourceProvider: ResourceProvider,
    private val currencyFormatter: CurrencyFormatter,
    private val selectedSite: SelectedSite,
    private val wooCommerceStore: WooCommerceStore,
    private val getPaymentMethod: WooPosGetPaymentMethod,
    private val buildRefundContent: WooPosBuildRefundContent,
    private val mapRefundFailure: WooPosMapRefundFailure,
    private val refundSubmissionProcessor: WooPosRefundSubmissionProcessor,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val cardReaderFacade: WooPosCardReaderFacade,
    private val coordinator: WooPosOrdersCoordinator,
    private val accessSession: WooPosAccessSession,
    private val unrecordedRefunds: WooPosUnrecordedRefunds,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(orderId: Long): WooPosRefundViewModel
    }

    private val _state = MutableStateFlow<WooPosRefundState>(WooPosRefundState.Loading)
    val state: StateFlow<WooPosRefundState> = _state.asStateFlow()

    private val approval = WooPosRefundApproval(orderId, coordinator, accessSession)
    private var currentOrder: Order? = null
    private var loadingJob: Job? = null
    private var cachedNumberOfDecimalPoints: Int? = null
    private var cachedTaxRoundAtSubtotal: Boolean? = null
    private var contentStateBeforeRefund: WooPosRefundState.Content? = null
    private var refundJob: Job? = null
    private var previewJob: Job? = null
    private var pendingReaderConnectionRefund: PendingReaderConnectionRefund? = null
    private var flowPhase: FlowPhase = FlowPhase.Opening

    init {
        observeReaderConnectionForPendingRefund()
    }

    override fun onCleared() {
        approval.close()
    }

    private suspend fun fetchSiteSettings(): Result<Int> =
        wooCommerceStore.fetchCurrencyDecimals(selectedSite.get()).onSuccess { cachedNumberOfDecimalPoints = it }

    private suspend fun fetchTaxRoundAtSubtotal(): Result<Boolean> =
        wooCommerceStore.fetchTaxRoundAtSubtotal(selectedSite.get()).onSuccess { cachedTaxRoundAtSubtotal = it }

    private suspend fun fetchOrderAndRefunds(): Result<Pair<Order, List<Refund>>> {
        val orderResult = ordersDataSource.refreshOrderById(orderId)
        if (orderResult.isFailure) {
            return Result.failure(Exception("Failed to refresh order"))
        }

        val order = orderResult.getOrThrow()
        currentOrder = order

        val refundsResult = retrieveOrderRefunds(order, forceRefresh = true)
        if (refundsResult.isFailure) {
            WooLog.d(WooLog.T.POS, "Failed to fetch refunds for order ${order.id}")
            return Result.failure(Exception("Failed to fetch refunds"))
        }

        val refunds = refundsResult.getOrThrow()
        return Result.success(order to refunds)
    }

    private fun loadRefundableItems() {
        if (_state.value.isResultToKeep()) return
        coordinator.blockedRefundOrders[orderId]?.let {
            _state.value = mapRefundFailure(WooPosRefundSubmissionState.Failure(message = it, canRetry = false))
            return
        }
        loadContent(isFlowStart = flowPhase == FlowPhase.Opening)
    }

    private fun refreshRefundableItems() {
        val content = (_state.value as? WooPosRefundState.Content) ?: contentStateBeforeRefund
        flowPhase = FlowPhase.Open(refundReason = content?.refundReason.orEmpty())
        cancelPreview()
        cancelRefundSubmission()
        loadContent(isFlowStart = false)
    }

    private fun loadContent(isFlowStart: Boolean) {
        loadingJob?.cancel()
        loadingJob = viewModelScope.launch {
            _state.value = WooPosRefundState.Loading

            // Store settings (currency decimals, tax rounding mode) are only needed to calculate
            // refund totals locally for the legacy fallback. When server refunds are available the
            // server returns the totals via the preview/create endpoints, so we defer fetching these
            // settings until we actually fall back to local calculation
            // (see [ensureLocalCalculationSettings]).
            val (order, refunds) = fetchOrderAndRefunds().getOrElse {
                _state.value = loadingError()
                return@launch
            }

            val refundableItems = getRefundableItems(order, refunds)
            val unrecordedRefund = unrecordedRefunds.get(orderId)

            if (refundableItems.isEmpty() && unrecordedRefund == null) {
                _state.value = WooPosRefundState.NoRefundableItems
                return@launch
            }

            val paymentMethod = getPaymentMethod(order).getOrElse {
                WooLog.e(WooLog.T.POS, "${it.message}")
                _state.value = loadingError()
                return@launch
            }

            if (unrecordedRefund != null) {
                showUnrecordedRefund(unrecordedRefund, order, paymentMethod)
                return@launch
            }

            showRefundableItems(
                order = order,
                refundableItems = refundableItems,
                itemImageUrls = getRefundItemImageUrls(refundableItems),
                paymentMethod = paymentMethod,
                isFlowStart = isFlowStart,
            )
        }
    }

    /**
     * The last thing the cashier saw is that the store wasn't updated. If it was updated since, say so instead of
     * offering the items, because they could refund the same item again.
     */
    private suspend fun showUnrecordedRefund(refund: WooPosUnrecordedRefund, order: Order, paymentMethod: String) {
        val content = buildRefundContent(
            order = order,
            refundableItems = emptyList(),
            itemImageUrls = emptyMap(),
            paymentMethod = paymentMethod,
        ).copy(
            total = refund.amount,
            formattedTotal = PriceUtils.formatCurrency(refund.amount, order.currency, currencyFormatter),
        )
        contentStateBeforeRefund = content
        if (refund.isRecordedOn(order)) {
            finishRecordedRefund(content, refund.toStoreUpdateRequest(order))
        } else {
            _state.value = mapRefundFailure.storeNotUpdated()
        }
    }

    private suspend fun finishRecordedRefund(
        contentState: WooPosRefundState.Content,
        request: WooPosRefundSubmissionRequest,
    ) {
        unrecordedRefunds.remove(orderId)
        handleRefundSubmissionSuccess(contentState, request)
    }

    private fun loadingError() = WooPosRefundState.Error(
        title = R.string.woopos_refund_loading_error_title,
        message = resourceProvider.getString(R.string.error_generic),
        errorType = WooPosRefundState.Error.ErrorType.Loading,
    )

    private fun showRefundableItems(
        order: Order,
        refundableItems: List<WooPosRefundableItem>,
        itemImageUrls: Map<Long, String>,
        paymentMethod: String,
        isFlowStart: Boolean,
    ) {
        val refundReason = (flowPhase as? FlowPhase.Open)?.refundReason.orEmpty()
        _state.value = buildRefundContent(
            order = order,
            refundableItems = refundableItems,
            itemImageUrls = itemImageUrls,
            paymentMethod = paymentMethod,
            selectAllItems = isFlowStart,
        ).copy(refundReason = refundReason)

        flowPhase = FlowPhase.Open(refundReason = refundReason)
        if (isFlowStart) {
            viewModelScope.launch {
                analyticsTracker.track(WooPosAnalyticsEvent.Event.RefundFlowStarted)
            }
        }
    }

    /**
     * Fetches the store settings required for local refund calculation (currency decimals and tax
     * rounding mode) unless already cached. Only the local-calculation flow needs these.
     */
    private suspend fun ensureLocalCalculationSettings(): Boolean {
        if (cachedNumberOfDecimalPoints == null && fetchSiteSettings().isFailure) return false
        if (cachedTaxRoundAtSubtotal == null && fetchTaxRoundAtSubtotal().isFailure) return false
        return true
    }

    private fun WooPosRefundState.Content.withLocalTotals(
        order: Order,
        selectedItems: List<WooPosRefundableItem>,
        numberOfDecimalPoints: Int,
        taxRoundAtSubtotal: Boolean,
    ): WooPosRefundState.Content {
        val subtotal = calculateRefundSubtotal(selectedItems, numberOfDecimalPoints)
        val taxes = calculateRefundTax(selectedItems, order, numberOfDecimalPoints, taxRoundAtSubtotal)
        val total = (subtotal + taxes).setScale(numberOfDecimalPoints, RoundingMode.HALF_UP)
        return copy(
            subtotal = subtotal,
            taxes = taxes,
            total = total,
            formattedSubtotal = PriceUtils.formatCurrency(subtotal, currency, currencyFormatter),
            formattedTaxes = PriceUtils.formatCurrency(taxes, currency, currencyFormatter),
            formattedTotal = PriceUtils.formatCurrency(total, currency, currencyFormatter),
        )
    }

    internal fun canSubmitRefund(): Boolean = approval.canSubmit()

    internal suspend fun awaitRetirement() = approval.awaitRetirement()

    fun onDismissRequest(): Boolean {
        if (accessSession.state.value.isLocked) return false
        val content = _state.value as? WooPosRefundState.Content ?: return true
        val isRunning = approval.isSubmitted && refundJob?.isActive == true
        if (isRunning && !accessSession.allows(WooPosCapability.ISSUE_REFUNDS) && !canSubmitRefund()) return false
        return !content.step.isNonCancelable()
    }

    fun onUIEvent(event: WooPosRefundUIEvent) {
        if (flowPhase == FlowPhase.Dismissed) return
        when (event) {
            WooPosRefundUIEvent.RefundFlowOpened -> if (!approval.isSubmitted) loadRefundableItems()
            WooPosRefundUIEvent.RefundFlowDismissed -> handleRefundFlowDismissed()
            WooPosRefundUIEvent.RetryLoadRefundableItems -> loadRefundableItems()
            WooPosRefundUIEvent.RefreshRefundableItems -> refreshRefundableItems()
            WooPosRefundUIEvent.RetryCreateRefund -> (_state.value as? WooPosRefundState.Error)
                ?.takeIf { it.recovery == WooPosRefundState.Recovery.Retry }
                ?.let(::retryRefund)
            else -> {
                if (!canSubmitRefund()) return
                val currentState = (_state.value as? WooPosRefundState.Content)?.takeIf { it.accepts(event) } ?: return
                handleContentStateEvent(event, currentState)
            }
        }
    }

    private fun handleRefundFlowDismissed() {
        val currentState = _state.value
        if (currentState is WooPosRefundState.Content &&
            !currentState.step.isNonCancelable()
        ) {
            val refundStep = currentState.step.analyticsName()

            viewModelScope.launch {
                analyticsTracker.track(
                    WooPosAnalyticsEvent.Event.RefundFlowAborted(refundStep = refundStep)
                )
            }
        }

        flowPhase = FlowPhase.Dismissed
        cancelRefundSubmission()
        cancelPreview()
        loadingJob?.cancel()
        approval.close()
    }

    private fun handleContentStateEvent(event: WooPosRefundUIEvent, currentState: WooPosRefundState.Content) {
        when (event) {
            is WooPosRefundUIEvent.ItemSelectionToggled -> handleItemSelection(currentState, event.uniqueId)
            WooPosRefundUIEvent.SelectAllToggled -> handleSelectAllToggled(currentState)
            WooPosRefundUIEvent.RetryPreview -> continueToReview(currentState)
            WooPosRefundUIEvent.ContinueToReviewClicked -> continueToReview(currentState)
            WooPosRefundUIEvent.BackToSelectItemsClicked ->
                _state.value = currentState.copy(step = WooPosRefundState.Content.RefundStep.SelectItems)
            is WooPosRefundUIEvent.OnRefundReasonChanged ->
                _state.value = currentState.copy(refundReason = event.reason)
            WooPosRefundUIEvent.ContinueToConfirmRefundClicked ->
                _state.value = currentState.copy(step = WooPosRefundState.Content.RefundStep.ConfirmRefund)
            WooPosRefundUIEvent.ConfirmationDismissed -> dismissConfirmation(currentState)
            WooPosRefundUIEvent.BackFromReaderClicked -> returnFromReader(currentState)
            WooPosRefundUIEvent.ConnectReaderClicked -> resumePendingRefundIfReaderConnected()
            WooPosRefundUIEvent.OnRefundConfirmed -> {
                if (currentState.step != WooPosRefundState.Content.RefundStep.ConfirmRefund) return
                trackConfirmRefundTapped(currentState)
                processRefund(currentState)
            }
            WooPosRefundUIEvent.RefundFlowDismissed,
            WooPosRefundUIEvent.RefundFlowOpened,
            WooPosRefundUIEvent.RetryLoadRefundableItems,
            WooPosRefundUIEvent.RefreshRefundableItems,
            WooPosRefundUIEvent.RetryCreateRefund -> Unit
        }
    }

    private fun dismissConfirmation(currentState: WooPosRefundState.Content) {
        if (currentState.step != WooPosRefundState.Content.RefundStep.ConfirmRefund) return
        _state.value = currentState.copy(step = WooPosRefundState.Content.RefundStep.ReviewRefund)
    }

    private fun returnFromReader(currentState: WooPosRefundState.Content) {
        if (!onDismissRequest()) return
        cancelRefundSubmission()
        _state.value = currentState.copy(step = WooPosRefundState.Content.RefundStep.ReviewRefund)
    }

    private fun cancelPreview() {
        previewJob?.cancel()
        previewJob = null
    }

    private fun trackConfirmRefundTapped(currentState: WooPosRefundState.Content) {
        val allItemIds = currentState.refundableItems.map { it.uniqueId }.toSet()
        val refundType = if (currentState.selectedItemIds.containsAll(allItemIds)) "full" else "partial"
        val hasReason = currentState.refundReason.isNotBlank()

        viewModelScope.launch {
            analyticsTracker.track(
                WooPosAnalyticsEvent.Event.RefundConfirmTapped(
                    refundType = refundType,
                    hasReason = hasReason
                )
            )
        }
    }

    private fun handleItemSelection(currentState: WooPosRefundState.Content, uniqueId: String) {
        val newSelectedIds = if (uniqueId in currentState.selectedItemIds) {
            currentState.selectedItemIds - uniqueId
        } else {
            currentState.selectedItemIds + uniqueId
        }
        recalculateRefundState(currentState, newSelectedIds)
    }

    private fun handleSelectAllToggled(currentState: WooPosRefundState.Content) {
        val allItemIds = currentState.refundableItems.map { it.uniqueId }.toSet()
        val isDeselecting = currentState.selectedItemIds.containsAll(allItemIds)
        val newSelectedIds = if (isDeselecting) {
            emptySet()
        } else {
            allItemIds
        }
        trackSelectAllToggled(isDeselecting)
        recalculateRefundState(currentState, newSelectedIds)
    }

    private fun trackSelectAllToggled(isDeselecting: Boolean) {
        viewModelScope.launch {
            analyticsTracker.track(
                WooPosAnalyticsEvent.Event.RefundSelectAllTapped(
                    action = if (isDeselecting) "deselected" else "selected"
                )
            )
        }
    }

    private fun recalculateRefundState(currentState: WooPosRefundState.Content, newSelectedIds: Set<String>) {
        // Toggling selection only updates which items are selected — totals are not shown on the
        // selection step and are resolved on "Continue", so no calculation happens here.
        // A preview in flight for the previous selection is now stale: cancel it and clear the
        // loading/failed flags, otherwise its result is dropped by the stale-selection guard and
        // the Continue button would stay stuck in the loading state.
        cancelPreview()
        val allItemIds = currentState.refundableItems.map { it.uniqueId }.toSet()
        _state.value = currentState.copy(
            selectedItemIds = newSelectedIds,
            allItemsSelected = newSelectedIds.containsAll(allItemIds),
            itemsCount = currentState.refundableItems.count { it.uniqueId in newSelectedIds },
            isPreviewLoading = false,
            previewFailure = null,
        )
    }

    /**
     * Triggered when the user commits their selection by tapping "Continue". On a server-eligible
     * store this fetches the server-calculated totals and, on success, advances to the review step
     * showing those authoritative totals. [WooPosRefundPreview] owns the eligibility decision and
     * reports `FallbackToLocal` for a local-flow store (flag off, WooCommerce too old, or server
     * refunds known unavailable), which resolves the totals on-device instead. On a preview error
     * the user stays on the selection step with a retry affordance.
     */
    private fun continueToReview(currentState: WooPosRefundState.Content) {
        if (currentState.selectedItemIds.isEmpty()) return
        previewJob?.cancel()

        val selectedItems = currentState.refundableItems.filter { it.uniqueId in currentState.selectedItemIds }

        _state.value = currentState.copy(
            isPreviewLoading = true,
            previewFailure = null,
        )

        previewJob = viewModelScope.launch {
            val lineItems = buildRefundLineItems.forPreview(selectedItems)
            when (val result = refundPreview(currentState.orderId, lineItems)) {
                is WooPosRefundPreview.Result.ServerCalculated ->
                    setContentIfMatchingSelection(currentState.selectedItemIds) {
                        it.applyServerPreview(result.preview)
                            .copy(step = WooPosRefundState.Content.RefundStep.ReviewRefund)
                    }

                WooPosRefundPreview.Result.FallbackToLocal ->
                    advanceToReviewWithLocalTotals(currentState, selectedItems)

                WooPosRefundPreview.Result.NetworkError -> handlePreviewError(
                    currentState,
                    apiError = null,
                    message = resourceProvider.getString(R.string.woopos_refund_preview_offline_error),
                )

                is WooPosRefundPreview.Result.Error -> handlePreviewError(currentState, result.apiError)
            }
        }
    }

    private fun handlePreviewError(
        currentState: WooPosRefundState.Content,
        apiError: WooPosRefundApiError?,
        message: String? = apiError?.messageRes?.let(resourceProvider::getString),
    ) {
        if (apiError == WooPosRefundApiError.OrderNotRefundable) {
            if (_state.value is WooPosRefundState.Content) {
                _state.value = WooPosRefundState.NoRefundableItems
            }
            return
        }

        setContentIfMatchingSelection(currentState.selectedItemIds) {
            it.copy(
                isPreviewLoading = false,
                previewFailure = WooPosRefundState.Content.PreviewFailure(
                    message = message,
                    recovery = apiError?.recovery ?: WooPosRefundState.Recovery.Retry,
                ),
            )
        }
    }

    /**
     * Resolves refund totals locally (the legacy flow), fetching the required store settings on
     * demand, then advances to the review step. Surfaces a preview failure if the settings can't
     * be fetched.
     */
    private suspend fun advanceToReviewWithLocalTotals(
        currentState: WooPosRefundState.Content,
        selectedItems: List<WooPosRefundableItem>,
    ) {
        val order = currentOrder
        if (order == null || !ensureLocalCalculationSettings()) {
            setContentIfMatchingSelection(currentState.selectedItemIds) {
                it.copy(
                    isPreviewLoading = false,
                    previewFailure = WooPosRefundState.Content.PreviewFailure(
                        message = null,
                        recovery = WooPosRefundState.Recovery.Retry,
                    ),
                )
            }
            return
        }
        val numberOfDecimalPoints = checkNotNull(cachedNumberOfDecimalPoints)
        val taxRoundAtSubtotal = checkNotNull(cachedTaxRoundAtSubtotal)
        setContentIfMatchingSelection(currentState.selectedItemIds) {
            it.withLocalTotals(order, selectedItems, numberOfDecimalPoints, taxRoundAtSubtotal)
                .copy(
                    step = WooPosRefundState.Content.RefundStep.ReviewRefund,
                    isPreviewLoading = false,
                    previewFailure = null,
                )
        }
    }

    /**
     * Applies [transform] to the current Content state only if the selection still matches — guards
     * against a stale preview result landing after the user changed the selection.
     */
    private fun setContentIfMatchingSelection(
        expectedSelection: Set<String>,
        transform: (WooPosRefundState.Content) -> WooPosRefundState.Content,
    ) {
        val current = _state.value as? WooPosRefundState.Content ?: return
        if (current.selectedItemIds != expectedSelection) return
        _state.value = transform(current)
    }

    private fun WooPosRefundState.Content.applyServerPreview(
        preview: WCRefundPreview
    ): WooPosRefundState.Content {
        return copy(
            subtotal = preview.subtotal,
            taxes = preview.tax,
            total = preview.total,
            formattedSubtotal = PriceUtils.formatCurrency(preview.subtotal, currency, currencyFormatter),
            formattedTaxes = PriceUtils.formatCurrency(preview.tax, currency, currencyFormatter),
            formattedTotal = PriceUtils.formatCurrency(preview.total, currency, currencyFormatter),
            isPreviewLoading = false,
            previewFailure = null,
        )
    }

    private fun retryRefund(error: WooPosRefundState.Error) = when (error.errorType) {
        WooPosRefundState.Error.ErrorType.Loading -> Unit
        WooPosRefundState.Error.ErrorType.Processing -> processRefund(error)
        WooPosRefundState.Error.ErrorType.StoreNotUpdated -> retryStoreUpdate(error)
    }

    /** The card is already refunded, so this must never go through [processRefund], which opens the reader. */
    private fun retryStoreUpdate(error: WooPosRefundState.Error) {
        viewModelScope.launch {
            refundJob?.join()
            val contentState = contentStateBeforeRefund ?: return@launch
            if (_state.value !== error || flowPhase == FlowPhase.Dismissed || !canSubmitRefund()) return@launch
            _state.value = contentState.copy(step = WooPosRefundState.Content.RefundStep.NotifyingStore)

            val refund = unrecordedRefunds.get(orderId)
            val order = ordersDataSource.refreshOrderById(orderId).getOrNull()
            if (refund == null || order == null) {
                _state.value = error
                return@launch
            }

            val request = refund.toStoreUpdateRequest(order)
            when {
                refund.isRecordedOn(order) -> finishRecordedRefund(contentState, request)
                canSubmitRefund() -> {
                    analyticsTracker.track(WooPosAnalyticsEvent.Event.RefundProcessingStarted(refundFlowFor(request)))
                    submitRefund(contentState, request)
                }
                else -> _state.value = error
            }
        }
    }

    private fun processRefund(state: WooPosRefundState) {
        viewModelScope.launch {
            val currentContent = state as? WooPosRefundState.Content
            val contentState = currentContent ?: contentStateBeforeRefund ?: return@launch
            if (state is WooPosRefundState.Error) refundJob?.join()
            if (_state.value !== state || flowPhase == FlowPhase.Dismissed) return@launch
            if (!canSubmitRefund() || refundJob?.isActive == true || currentContent?.step?.isNonCancelable() == true) {
                return@launch
            }

            cancelPreview()
            contentStateBeforeRefund = contentState
            _state.value = contentState.copy(step = WooPosRefundState.Content.RefundStep.Processing)

            val serverComputed = isServerComputedRefundConfirmed()
            val refundFlow = if (serverComputed) RefundFlow.SERVER_COMPUTED else RefundFlow.LOCAL
            analyticsTracker.track(WooPosAnalyticsEvent.Event.RefundProcessingStarted(refundFlow))

            val order = currentOrder ?: run {
                WooLog.e(WooLog.T.POS, "WooPosRefund: currentOrder is null during processRefund")
                failBeforeSubmission(refundFlow, RefundPreconditionReason.ORDER_UNAVAILABLE)
                return@launch
            }

            val selectedItems = contentState.refundableItems.filter { it.uniqueId in contentState.selectedItemIds }
            val request = buildSubmissionRequest(order, contentState, selectedItems, serverComputed) ?: run {
                failBeforeSubmission(refundFlow, RefundPreconditionReason.CURRENCY_SETTINGS_UNAVAILABLE)
                return@launch
            }

            submitRefund(contentState = contentState, request = request)
        }
    }

    /**
     * Builds the submission request. On the server-computed path the server computes monetary
     * values, so we send only the line items — no client-calculated amount and no local item
     * grouping (which would require the store's currency settings). Otherwise the classic v3
     * request is built from the locally-grouped items, reusing the currency decimals already
     * fetched for the local calculation.
     *
     * [serverComputed] comes from [isServerComputedRefundConfirmed], read once by the caller so the
     * branch taken here and the flow reported to analytics cannot disagree. It requires the
     * availability cache to be `true` — set only by a successful preview — on top of
     * [resolveRefundFlow]: on stores without `compute_totals` support the unknown param is
     * silently dropped and a quantity-only body would create a ghost zero-amount refund with
     * restock, so eligibility alone is never enough to send a computed create.
     *
     * Returns null only when the store's currency settings cannot be read; the caller reports that
     * as [RefundPreconditionReason.CURRENCY_SETTINGS_UNAVAILABLE].
     */
    private suspend fun buildSubmissionRequest(
        order: Order,
        contentState: WooPosRefundState.Content,
        selectedItems: List<WooPosRefundableItem>,
        serverComputed: Boolean,
    ): WooPosRefundSubmissionRequest? {
        if (serverComputed) {
            return WooPosRefundSubmissionRequest(
                order = order,
                refundAmount = contentState.total,
                refundReason = contentState.refundReason,
                refundItems = emptyList(),
                serverLineItems = buildRefundLineItems.forComputedCreate(selectedItems),
            )
        }

        val numberOfDecimalPoints = cachedNumberOfDecimalPoints
            ?: wooCommerceStore.getSiteSettings(selectedSite.get())?.currencyDecimalNumber
            ?: run {
                WooLog.e(WooLog.T.POS, "WooPosRefund: failed to read currencyDecimalNumber for local refund")
                return null
            }
        return WooPosRefundSubmissionRequest(
            order = order,
            refundAmount = contentState.total,
            refundReason = contentState.refundReason,
            refundItems = groupRefundItems(selectedItems, order, numberOfDecimalPoints),
        )
    }

    private fun isServerComputedRefundConfirmed(): Boolean {
        val flow = resolveRefundFlow()
        return flow is RefundCalculationFlow.ServerComputed &&
            serverRefundAvailabilityCache.isAvailable(
                localSiteId = selectedSite.get().localId().value,
                wooVersion = flow.wooVersion,
            ) == true
    }

    private fun refundFlowFor(request: WooPosRefundSubmissionRequest): RefundFlow =
        if (request.serverLineItems != null) RefundFlow.SERVER_COMPUTED else RefundFlow.LOCAL

    /** Ends a refund that stopped after `refund_processing_started` but before submission. */
    private suspend fun failBeforeSubmission(refundFlow: RefundFlow, reason: RefundPreconditionReason) {
        analyticsTracker.track(
            WooPosAnalyticsEvent.Event.RefundProcessingPreconditionFailed(refundFlow, reason)
        )
        _state.value = WooPosRefundState.Error(
            title = R.string.woopos_refund_creating_error_title,
            message = resourceProvider.getString(R.string.error_generic),
            errorType = WooPosRefundState.Error.ErrorType.Processing
        )
    }

    private fun submitRefund(
        contentState: WooPosRefundState.Content,
        request: WooPosRefundSubmissionRequest,
    ) {
        if (!canSubmitRefund()) return
        coordinator.submittedRefundOrderId.value = orderId
        refundJob?.cancel()
        refundJob = viewModelScope.launch {
            refundSubmissionProcessor.submit(request).collect { submissionState ->
                handleRefundSubmissionState(
                    contentState = contentState,
                    request = request,
                    submissionState = submissionState,
                )
            }
        }
    }

    private suspend fun handleRefundSubmissionState(
        contentState: WooPosRefundState.Content,
        request: WooPosRefundSubmissionRequest,
        submissionState: WooPosRefundSubmissionState,
    ) {
        val step = when (submissionState) {
            WooPosRefundSubmissionState.Processing -> WooPosRefundState.Content.RefundStep.Processing
            WooPosRefundSubmissionState.PreparingReader -> WooPosRefundState.Content.RefundStep.PreparingReader
            WooPosRefundSubmissionState.ReaderConnectionRequired ->
                return handleReaderConnectionRequired(contentState, request)
            is WooPosRefundSubmissionState.WaitingForCard -> WooPosRefundState.Content.RefundStep.ReadyForRefund(
                cardReaderHint = submissionState.cardReaderHint,
                isDismissBlocked = submissionState.isDismissBlocked,
            )
            WooPosRefundSubmissionState.ProcessingReaderRefund -> WooPosRefundState.Content.RefundStep.ProcessingRefund
            WooPosRefundSubmissionState.NotifyingStore -> WooPosRefundState.Content.RefundStep.NotifyingStore
            WooPosRefundSubmissionState.Success -> return handleRefundSubmissionSuccess(contentState, request)
            is WooPosRefundSubmissionState.Failure ->
                return handleRefundSubmissionFailure(submissionState, refundFlowFor(request))
        }
        _state.value = contentState.copy(step = step)
    }

    private fun handleReaderConnectionRequired(
        contentState: WooPosRefundState.Content,
        request: WooPosRefundSubmissionRequest,
    ) {
        coordinator.submittedRefundOrderId.value = null
        if (!canSubmitRefund()) return
        pendingReaderConnectionRefund = PendingReaderConnectionRefund(
            contentState = contentState,
            request = request,
        )
        _state.value = contentState.copy(step = WooPosRefundState.Content.RefundStep.ReaderDisconnected)
        resumePendingRefundIfReaderConnected()
    }

    private suspend fun handleRefundSubmissionSuccess(
        contentState: WooPosRefundState.Content,
        request: WooPosRefundSubmissionRequest,
    ) {
        analyticsTracker.track(WooPosAnalyticsEvent.Event.RefundProcessingSuccess(refundFlowFor(request)))
        val receiptSentMessage = request.order.billingAddress.email
            .takeIf { it.isNotBlank() }
            ?.let { email ->
                resourceProvider.getString(R.string.woopos_receipt_sent_to_customer, email)
            }
        _state.value = WooPosRefundState.RefundSuccess(
            orderId = contentState.orderId,
            orderNumber = contentState.orderNumber,
            refundedAmount = contentState.formattedTotal,
            paymentMethod = contentState.paymentMethod,
            receiptSentMessage = receiptSentMessage
        )
    }

    private suspend fun handleRefundSubmissionFailure(
        submissionState: WooPosRefundSubmissionState.Failure,
        refundFlow: RefundFlow,
    ) {
        val error = mapRefundFailure(submissionState)
        if (error is WooPosRefundState.Error && submissionState.outcomeUnconfirmed) {
            coordinator.blockedRefundOrders[orderId] = error.message
        }
        _state.value = error
        analyticsTracker.track(
            WooPosAnalyticsEvent.Event.RefundProcessingFailed(
                refundFlow = refundFlow,
                apiErrorCode = submissionState.apiErrorCode,
            )
        )
    }

    private fun cancelRefundSubmission() {
        refundJob?.cancel()
        refundJob = null
        pendingReaderConnectionRefund = null
        if (approval.isSubmitted) coordinator.submittedRefundOrderId.value = null
    }

    private fun observeReaderConnectionForPendingRefund() {
        viewModelScope.launch {
            cardReaderFacade.readerStatus.collect { readerStatus ->
                if (readerStatus is Connected) {
                    resumePendingRefundIfReaderConnected()
                }
            }
        }
    }

    private fun resumePendingRefundIfReaderConnected() {
        if (cardReaderFacade.readerStatus.value !is Connected) return
        val pending = pendingReaderConnectionRefund ?: return
        pendingReaderConnectionRefund = null
        submitRefund(
            contentState = pending.contentState,
            request = pending.request,
        )
    }
}

private suspend fun WooCommerceStore.fetchCurrencyDecimals(site: SiteModel): Result<Int> {
    val result = fetchSiteGeneralSettings(site)
    val settings = result.model
    if (result.isError || settings == null) {
        WooLog.d(WooLog.T.POS, "Failed to fetch site settings")
        return Result.failure(Exception("Failed to fetch site settings"))
    }
    return Result.success(settings.currencyDecimalNumber)
}

private suspend fun WooCommerceStore.fetchTaxRoundAtSubtotal(site: SiteModel): Result<Boolean> {
    val result = fetchSiteSettingsTaxRoundAtSubtotal(site)
    val taxRoundAtSubtotal = result.model
    if (result.isError || taxRoundAtSubtotal == null) {
        WooLog.d(WooLog.T.POS, "Failed to fetch tax round at subtotal setting")
        return Result.failure(Exception("Failed to fetch tax round at subtotal setting"))
    }
    return Result.success(taxRoundAtSubtotal)
}

private data class PendingReaderConnectionRefund(
    val contentState: WooPosRefundState.Content,
    val request: WooPosRefundSubmissionRequest,
)

private sealed interface FlowPhase {
    data object Opening : FlowPhase

    data class Open(val refundReason: String) : FlowPhase

    data object Dismissed : FlowPhase
}

private fun WooPosRefundState.Content.accepts(event: WooPosRefundUIEvent): Boolean =
    !step.isNonCancelable() &&
        (step == WooPosRefundState.Content.RefundStep.SelectItems || !event.isFromSelectItems())

private fun WooPosRefundUIEvent.isFromSelectItems(): Boolean = when (this) {
    is WooPosRefundUIEvent.ItemSelectionToggled,
    WooPosRefundUIEvent.SelectAllToggled,
    WooPosRefundUIEvent.RetryPreview,
    WooPosRefundUIEvent.ContinueToReviewClicked -> true
    else -> false
}

private fun WooPosRefundState.isResultToKeep(): Boolean = when (this) {
    is WooPosRefundState.Content,
    is WooPosRefundState.RefundSuccess -> true
    is WooPosRefundState.Error -> errorType != WooPosRefundState.Error.ErrorType.Loading
    WooPosRefundState.Loading,
    WooPosRefundState.NoRefundableItems -> false
}

private fun WooPosRefundState.Content.RefundStep.analyticsName(): String = when (this) {
    WooPosRefundState.Content.RefundStep.SelectItems -> "select_items"
    WooPosRefundState.Content.RefundStep.ReviewRefund -> "review_refund"
    WooPosRefundState.Content.RefundStep.ConfirmRefund -> "confirm_refund"
    WooPosRefundState.Content.RefundStep.PreparingReader -> "preparing_reader"
    WooPosRefundState.Content.RefundStep.ReaderDisconnected -> "reader_disconnected"
    is WooPosRefundState.Content.RefundStep.ReadyForRefund -> "ready_for_refund"
    WooPosRefundState.Content.RefundStep.Processing -> "processing"
    WooPosRefundState.Content.RefundStep.ProcessingRefund -> "processing_refund"
    WooPosRefundState.Content.RefundStep.NotifyingStore -> "notifying_store"
}
