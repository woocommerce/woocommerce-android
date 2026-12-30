package com.woocommerce.android.ui.woopos.home.cart

import androidx.lifecycle.LiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatus
import com.woocommerce.android.ui.woopos.cardreader.WooPosEffectiveReaderStatusProvider
import com.woocommerce.android.ui.woopos.common.data.WooPosGetCouponById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetVariationById
import com.woocommerce.android.ui.woopos.common.data.WooPosVariation
import com.woocommerce.android.ui.woopos.common.data.WooPosVariationMapper
import com.woocommerce.android.ui.woopos.common.data.getNameForPOS
import com.woocommerce.android.ui.woopos.common.data.models.WooPosProductModel
import com.woocommerce.android.ui.woopos.common.data.searchbyidentifier.WooPosSearchByIdentifier
import com.woocommerce.android.ui.woopos.common.data.searchbyidentifier.WooPosSearchByIdentifierResult
import com.woocommerce.android.ui.woopos.common.util.WooPosLogWrapper
import com.woocommerce.android.ui.woopos.common.util.WooPosSoundHelper
import com.woocommerce.android.ui.woopos.featureflags.WooPosParkedCartsEnabled
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.CouponsRemoved
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.OnNewTransactionStarted
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventReceiver
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState.Coupon.CouponValidationState
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState.Product
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartStatus.CHECKOUT
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartStatus.EDITABLE
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartStatus.EMPTY
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosCurrentCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosHeldOrder
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedCartRow
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedParkedCart
import com.woocommerce.android.ui.woopos.parkedcarts.toParkCartRequest
import com.woocommerce.android.ui.woopos.util.WooPosGetCachedStoreCurrency
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.BackToCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CheckoutTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ClearCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.CustomAmountSubmitted
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.EmptyCartSetUpScannerTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.InteractionWithCustomerStarted
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ItemRemovedFromCart
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.ParkCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTrackingDataKeeper
import com.woocommerce.android.ui.woopos.util.analytics.WooPosBarcodeEventTracker
import com.woocommerce.android.ui.woopos.util.format.WooPosCouponsFormatter
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

// LargeClass: cart-mutation paths should follow WooPosCustomAmountCartHandler's
// handler-extraction pattern; the suppression goes away once coupon and product
// mutations move out too.
@Suppress("LargeClass")
@HiltViewModel
class WooPosCartViewModel @Inject constructor(
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender,
    private val parentToChildrenEventReceiver: WooPosParentToChildrenEventReceiver,
    private val getProductById: WooPosGetProductById,
    private val getCouponById: WooPosGetCouponById,
    private val couponFormatter: WooPosCouponsFormatter,
    private val getVariationsById: WooPosGetVariationById,
    private val resourceProvider: ResourceProvider,
    private val formatPrice: WooPosFormatPrice,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val analyticsTrackingDataKeeper: WooPosAnalyticsTrackingDataKeeper,
    private val updateCartItemsWithChanges: WooPosCartItemsUpdater,
    private val customAmountCartHandler: WooPosCustomAmountCartHandler,
    private val getCachedStoreCurrency: WooPosGetCachedStoreCurrency,
    private val searchByIdentifier: WooPosSearchByIdentifier,
    private val wooPosLogWrapper: WooPosLogWrapper,
    private val soundHelper: WooPosSoundHelper,
    private val barcodeEventTracker: WooPosBarcodeEventTracker,
    private val variationMapper: WooPosVariationMapper,
    private val effectiveReaderStatusProvider: WooPosEffectiveReaderStatusProvider,
    private val isParkedCartsEnabled: WooPosParkedCartsEnabled,
    private val currentCart: WooPosCurrentCart,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = WooPosCartState(),
        key = "cartViewState"
    )

    // Read once when the cart starts; parking stays off until it is known.
    private val isParkingEnabled = MutableStateFlow(false)

    val state: LiveData<WooPosCartState> = combine(_state, isParkingEnabled) { state, _ -> state }
        .asLiveData()
        .map { updateCartStatusDependingOnItems(it) }
        .map { updateToolbarState(it) }
        .map { updateStateDependingOnCartStatus(it) }
        .map { updateCustomAmountDiscountNotAppliedNote(it) }

    private val itemNumberProvider = AtomicInteger(getInitialValueOrHighestUsedItemNumberAfterProcessDeath())

    init {
        // The save that set this died with the process, so the cart must not stay locked.
        if (_state.value.isSavingBeforeResume) _state.value = _state.value.copy(isSavingBeforeResume = false)
        listenEventsFromParent()
        listenToReaderConnectionForAnalytics()
        viewModelScope.launch {
            soundHelper.preloadBarcodeScanFailure()
        }
        viewModelScope.launch {
            isParkingEnabled.value = isParkedCartsEnabled()
        }
        publishCurrentCart()
    }

    override fun onCleared() {
        super.onCleared()
        currentCart.update(null)
        soundHelper.onCleanup()
    }

    fun onUIEvent(event: WooPosCartUIEvent) {
        if (_state.value.isSavingBeforeResume) return
        when (event) {
            is WooPosCartUIEvent.CheckoutClicked -> {
                goToTotals()
            }

            is WooPosCartUIEvent.ItemRemovedFromCart -> {
                removeItemsFromCart(setOf(event.item), WooPosAnalyticsEventConstant.CartSource.CART)
            }

            is WooPosCartUIEvent.EditCustomAmountClicked -> {
                sendEventToParent(ChildToParentEvent.CustomAmountFormRequested(editing = event.item))
            }

            WooPosCartUIEvent.BackClicked -> {
                val currentState = _state.value
                if (currentState.cartStatus == EDITABLE) {
                    return
                }
                _state.value = currentState.copy(
                    cartStatus = EDITABLE,
                    isCustomAmountDiscountNotAppliedNoteVisible = false,
                )

                sendEventToParent(ChildToParentEvent.BackFromCheckoutToCartClicked)
                viewModelScope.launch {
                    analyticsTracker.track(BackToCartTapped)
                }
            }

            WooPosCartUIEvent.ClearAllClicked -> {
                viewModelScope.launch { analyticsTracker.track(ClearCartTapped) }
                val currentState = _state.value
                _state.value = currentState.withBody(WooPosCartState.Body.Empty).copy(parkedCartWarning = null)
                sendEventToParent(ChildToParentEvent.CartEmptied)
            }

            WooPosCartUIEvent.ParkClicked -> onParkClicked()

            is WooPosCartUIEvent.OnBarcodeEvent -> {
                onBarcodeEvent(event.result)
            }

            WooPosCartUIEvent.ParkedCartWarningDismissed -> {
                _state.value = _state.value.copy(parkedCartWarning = null)
            }

            WooPosCartUIEvent.BarcodeSetupClicked -> {
                viewModelScope.launch {
                    analyticsTracker.track(EmptyCartSetUpScannerTapped)
                }
                sendEventToParent(ChildToParentEvent.SetupBarcodeScannerClicked)
            }
        }
    }

    private fun onParkClicked() {
        val request = _state.value.toParkCartRequest(isParkingEnabled.value)
        if (!request.canPark) return
        viewModelScope.launch {
            analyticsTracker.track(ParkCartTapped)
            childrenToParentEventSender.sendToParent(ChildToParentEvent.NavigationEvent.ToParkCart(request))
        }
    }

    private fun publishCurrentCart() {
        viewModelScope.launch {
            combine(_state, isParkingEnabled) { state, isEnabled ->
                if (isEnabled) state.toParkCartRequest(isParkingEnabled = true) else null
            }.collect { currentCart.update(it) }
        }
    }

    private fun removeItemsFromCart(
        items: Set<WooPosCartItemViewState>,
        source: WooPosAnalyticsEventConstant.CartSource
    ) {
        val currentState = _state.value
        _state.value = if (currentState.body.amountOfItems == items.size) {
            sendEventToParent(ChildToParentEvent.CartEmptied)
            currentState.withBody(WooPosCartState.Body.Empty).copy(parkedCartWarning = null)
        } else {
            currentState.withBody(
                (currentState.body as WooPosCartState.Body.WithItems)
                    .copy(itemsInCart = currentState.body.itemsInCart - items)
            )
        }
        viewModelScope.launch {
            items.forEach { item ->
                analyticsTracker.track(ItemRemovedFromCart(item = item, source = source))
            }
        }
    }

    private fun goToTotals() {
        val itemClickedDataList = getCartItemsDataList()
        sendEventToParent(ChildToParentEvent.CheckoutClicked(itemClickedDataList))
        _state.value = _state.value.copy(
            cartStatus = CHECKOUT,
            isCustomAmountDiscountNotAppliedNoteVisible = false,
        )
        trackCheckoutTapped(
            itemClickedDataList.filterIsInstance<WooPosItemsViewModel.ItemClickedData.Product>().size,
            itemClickedDataList.filterIsInstance<WooPosItemsViewModel.ItemClickedData.Coupon>().size
        )
    }

    private fun getCartItemsDataList(): List<WooPosItemsViewModel.ItemClickedData> =
        _state.value.toItemClickedDataList()

    private fun trackCheckoutTapped(productsInCart: Int, couponsInCart: Int) {
        viewModelScope.launch {
            analyticsTracker.track(CheckoutTapped(productsInCart, couponsInCart))
        }
    }

    private fun listenEventsFromParent() {
        viewModelScope.launch {
            parentToChildrenEventReceiver.events.collect { event ->
                when (event) {
                    is ParentToChildrenEvent.BackFromCheckoutToCartClicked -> handleBackFromCheckoutToCartClicked()

                    is ParentToChildrenEvent.ItemClickedInItemsList -> handleItemClickedInItemsSelector(event)

                    is ParentToChildrenEvent.OrderSuccessfullyPaid,
                    ParentToChildrenEvent.CartParked -> clearCart()

                    is ParentToChildrenEvent.ParkedCartResumed,
                    is ParentToChildrenEvent.SavingCartBeforeResume,
                    is ParentToChildrenEvent.ParkedCartWarningShown -> onParkedCartEvent(event)

                    is ParentToChildrenEvent.OrderCreated -> onOrderCreated(event)

                    is ParentToChildrenEvent.SearchEvent.RecentSearchSelected,
                    is ParentToChildrenEvent.CheckoutClicked,
                    is ParentToChildrenEvent.SearchEvent.ChangedQuery,
                    ParentToChildrenEvent.SearchEvent.Finished,
                    ParentToChildrenEvent.SearchEvent.Started,
                    ParentToChildrenEvent.RefreshProductList,
                    is ParentToChildrenEvent.CouponsRemoved,
                    ParentToChildrenEvent.ReceiptPrinterConnected,
                    ParentToChildrenEvent.CreateCouponClicked,
                    is ParentToChildrenEvent.PrintReceiptFailureActionSelected,
                    is ParentToChildrenEvent.SettingsEvent -> Unit

                    is ParentToChildrenEvent.CouponsValidationFailed -> {
                        onCouponsValidationFails()
                    }

                    is ParentToChildrenEvent.MissingVariationEvent -> {
                        markVariationAsUnknown(event.variationId)
                    }

                    is ParentToChildrenEvent.RemoveCouponsClicked -> {
                        removeCouponsFromCart()
                    }

                    is ParentToChildrenEvent.RemoveProductsClicked -> {
                        removeNotFoundProductsFromCart(event)
                    }

                    is ParentToChildrenEvent.BarcodeEvent -> {
                        onBarcodeEvent(event.result)
                    }

                    is ParentToChildrenEvent.ProductsRemoved -> Unit

                    is ParentToChildrenEvent.CustomAmountSubmitted -> handleCustomAmountSubmitted(event)
                }
            }
        }
    }

    private suspend fun handleCustomAmountSubmitted(event: ParentToChildrenEvent.CustomAmountSubmitted) {
        if (_state.value.isSavingBeforeResume) return
        val formattedAmount = formatPrice(event.amount)
        val result = customAmountCartHandler.applySubmittedToCart(
            event = event,
            formattedAmount = formattedAmount,
            nextItemNumber = { getItemNumber() },
        )
        when (result) {
            is WooPosCustomAmountCartHandler.SubmittedResult.Edited -> {
                // Re-derive against the live state at write time so any concurrent cart
                // mutations during the formatPrice suspension are preserved.
                val current = _state.value.body as? WooPosCartState.Body.WithItems ?: return
                val updated = current.itemsInCart.map { item ->
                    if (item is WooPosCartItemViewState.CustomAmount &&
                        item.itemNumber == result.editingItemNumber
                    ) {
                        result.updatedItem
                    } else {
                        item
                    }
                }
                _state.value = _state.value.withBody(current.copy(itemsInCart = updated))
                analyticsTracker.track(
                    CustomAmountSubmitted(CustomAmountSubmitted.Mode.EDIT, event.isTaxable)
                )
            }

            is WooPosCustomAmountCartHandler.SubmittedResult.Added -> {
                handleNewTransactionIfNeeded()
                updateCartItem(result.newItem)
                analyticsTracker.track(
                    CustomAmountSubmitted(CustomAmountSubmitted.Mode.ADD, event.isTaxable)
                )
                analyticsTracker.track(WooPosAnalyticsEvent.Event.ItemAddedToCart(item = result.newItem))
            }
        }
    }

    private suspend fun onOrderCreated(event: ParentToChildrenEvent.OrderCreated) {
        val body = _state.value.body as? WooPosCartState.Body.WithItems ?: return
        val result = updateCartItemsWithChanges(
            itemsInCart = body.itemsInCart,
            updatedProducts = event.data.updatedProducts,
            updatedCoupons = event.data.updatedCoupons,
        )
        // The cart may have been cleared while the order was checked. Writing back the stale items would bring them
        // back and skip the next sale's customer interaction start. Product changes still refresh the product list.
        if (_state.value.body == WooPosCartState.Body.Empty) {
            if (result.productsChanged) {
                childrenToParentEventSender.sendToParent(ChildToParentEvent.RefreshProductList)
            }
            return
        }
        // Responses that arrive after the user already left checkout must not store
        // order-derived verdicts, or they would resurface stale on the next checkout.
        val isCheckout = _state.value.cartStatus == CHECKOUT
        val acceptedItems = if (isCheckout) {
            result.updatedItems
        } else {
            clearDiscountedFromProducts(result.updatedItems)
        }
        val discountsAccepted = isCheckout && result.discountsChanged
        val updatedBody = if (result.productsChanged || result.couponsChanged || discountsAccepted) {
            body.copy(itemsInCart = acceptedItems)
        } else {
            body
        }
        _state.value = _state.value.copy(
            body = updatedBody,
            isCustomAmountDiscountNotAppliedNoteVisible = isCheckout &&
                event.data.wholeCartCouponDiscountApplied,
            heldOrder = when {
                isCheckout -> WooPosHeldOrder(id = event.data.orderId, total = event.data.orderTotal)
                updatedBody != body -> null
                else -> _state.value.heldOrder
            },
        )
        if (result.productsChanged) {
            childrenToParentEventSender.sendToParent(
                ChildToParentEvent.ToastMessageDisplayed(
                    message = resourceProvider.getString(R.string.woopos_cart_changes_in_the_cart)
                )
            )
            childrenToParentEventSender.sendToParent(
                ChildToParentEvent.RefreshProductList
            )
        }
    }

    private fun markVariationAsUnknown(variationId: Long) {
        val body = _state.value.body as? WooPosCartState.Body.WithItems ?: return
        _state.value = _state.value.copy(
            body = body.copy(
                itemsInCart = body.itemsInCart.map {
                    if ((it as? Product.Variation)?.variationId == variationId) {
                        it.copy(productDoesNotExist = true)
                    } else { it }
                },
            ),
        )
    }

    private fun onCouponsValidationFails() {
        val currentState = _state.value
        val body = currentState.body as? WooPosCartState.Body.WithItems ?: return

        val updatedItems = body.itemsInCart.map { item ->
            if (item is WooPosCartItemViewState.Coupon) {
                item.copy(validationState = CouponValidationState.Invalid)
            } else {
                item
            }
        }

        _state.value = currentState.copy(
            body = body.copy(itemsInCart = updatedItems)
        )
    }

    private fun removeCouponsFromCart() {
        val cartBody = _state.value.body as? WooPosCartState.Body.WithItems
        cartBody?.itemsInCart
            ?.filterIsInstance<WooPosCartItemViewState.Coupon>()
            ?.toSet()?.let { couponsToRemove ->
                removeItemsFromCart(couponsToRemove, WooPosAnalyticsEventConstant.CartSource.ERROR)
            }
        sendEventToParent(CouponsRemoved(getCartItemsDataList()))
    }

    private fun removeNotFoundProductsFromCart(event: ParentToChildrenEvent.RemoveProductsClicked) {
        val cartBody = _state.value.body as? WooPosCartState.Body.WithItems ?: return

        val itemsToRemove = cartBody.itemsInCart
            .filterIsInstance<Product>()
            .filter { product ->
                when (product) {
                    is Product.Simple -> product.id in event.productIdsToRemove
                    is Product.Variation -> product.variationId in event.productIdsToRemove
                }
            }
            .toSet()

        removeItemsFromCart(itemsToRemove, WooPosAnalyticsEventConstant.CartSource.ERROR)

        sendEventToParent(ChildToParentEvent.ProductsRemoved(getCartItemsDataList()))
    }

    private fun handleBackFromCheckoutToCartClicked() {
        val currentState = _state.value
        val newCartStatus = EDITABLE
        when (val body = currentState.body) {
            is WooPosCartState.Body.WithItems -> {
                _state.value = currentState.copy(
                    cartStatus = newCartStatus,
                    body = body.copy(itemsInCart = clearOrderResponseStateFromItems(body)),
                    isCustomAmountDiscountNotAppliedNoteVisible = false,
                )
            }

            else -> _state.value = currentState.copy(
                cartStatus = newCartStatus,
                isCustomAmountDiscountNotAppliedNoteVisible = false,
            )
        }
    }

    private fun handleItemClickedInItemsSelector(event: ParentToChildrenEvent.ItemClickedInItemsList) {
        if (_state.value.isSavingBeforeResume) return
        viewModelScope.launch {
            val itemClicked = async {
                when (event.itemData) {
                    is WooPosItemsViewModel.ItemClickedData.Product.Simple ->
                        handleSimpleProductClicked(event.itemData.id)

                    is WooPosItemsViewModel.ItemClickedData.Product.Variation ->
                        handleVariationClicked(event.itemData.productId, event.itemData.id)

                    is WooPosItemsViewModel.ItemClickedData.Coupon ->
                        handleCouponClicked(event.itemData.id)

                    is WooPosItemsViewModel.ItemClickedData.VariableProduct -> null

                    is WooPosItemsViewModel.ItemClickedData.CustomAmount -> null
                }
            }

            if (_state.value.body == WooPosCartState.Body.Empty) {
                analyticsTracker.track(InteractionWithCustomerStarted)
            }

            val item = itemClicked.await()
            if (item == null && event.itemData is WooPosItemsViewModel.ItemClickedData.Coupon) return@launch
            item?.let {
                updateCartItem(it)
            }
            event.eventForTracking?.let {
                analyticsTracker.track(it)
            }
        }
    }

    private suspend fun handleSimpleProductClicked(productId: Long): WooPosCartItemViewState {
        val product = getProductById(productId) ?: error("Product not found: $productId")

        val itemNumber = getItemNumber()
        return product.toCartListItem(itemNumber)
    }

    private suspend fun handleVariationClicked(productId: Long, variationId: Long): WooPosCartItemViewState {
        val product = getProductById(productId) ?: error("Product not found: $productId")
        val itemNumber = getItemNumber()
        val productVariation = getVariationsById(productId, variationId) ?: error("Variation not found: $variationId")
        return productVariation.toCartListItem(itemNumber, product)
    }

    private suspend fun handleCouponClicked(couponId: Long): WooPosCartItemViewState? {
        val coupon = getCouponById(couponId) ?: return null
        return WooPosCartItemViewState.Coupon(
            itemNumber = getItemNumber(),
            id = couponId,
            name = coupon.code ?: "",
            summary = couponFormatter.formatSummary(coupon, getCachedStoreCurrency()),
            validationState = CouponValidationState.Unknown
        )
    }

    private suspend fun onParkedCartEvent(event: ParentToChildrenEvent) {
        when (event) {
            is ParentToChildrenEvent.ParkedCartResumed -> resumeParkedCart(event.cart)
            is ParentToChildrenEvent.SavingCartBeforeResume ->
                _state.value = _state.value.copy(isSavingBeforeResume = event.isSaving)
            is ParentToChildrenEvent.ParkedCartWarningShown ->
                _state.value = _state.value.copy(parkedCartWarning = event.warning)
            else -> Unit
        }
    }

    private fun clearCart() {
        _state.value = WooPosCartState()
    }

    private suspend fun resumeParkedCart(cart: WooPosResolvedParkedCart) {
        itemNumberProvider.set(0)
        // Rows are saved top to bottom and placeItemInList puts each new item on top of its group, so placing them
        // from the last row up keeps the parked order.
        var items = emptyList<WooPosCartItemViewState>()
        cart.rows.reversed().forEach { row ->
            row.toCartItems().forEach { item ->
                items = placeItemInList(WooPosCartState.Body.WithItems(items), item)
            }
        }
        if (items.isNotEmpty()) {
            analyticsTrackingDataKeeper.startCustomerInteraction(System.currentTimeMillis())
        }
        _state.value = WooPosCartState(
            body = if (items.isEmpty()) WooPosCartState.Body.Empty else WooPosCartState.Body.WithItems(items),
        )
    }

    private suspend fun WooPosResolvedCartRow.toCartItems(): List<WooPosCartItemViewState> = when (this) {
        is WooPosResolvedCartRow.Product -> List(quantity) {
            product.toCartListItem(itemNumberProvider.incrementAndGet())
        }

        is WooPosResolvedCartRow.Variation -> List(quantity) {
            variation.toCartListItem(itemNumberProvider.incrementAndGet(), product)
        }

        is WooPosResolvedCartRow.Unavailable -> {
            val message = resourceProvider.getString(R.string.woopos_parked_carts_item_unavailable)
            List(quantity) {
                WooPosCartItemViewState.Error(
                    itemNumber = itemNumberProvider.incrementAndGet(),
                    name = name,
                    message = message,
                )
            }
        }

        is WooPosResolvedCartRow.Coupon -> listOf(
            WooPosCartItemViewState.Coupon(
                itemNumber = itemNumberProvider.incrementAndGet(),
                id = coupon.id,
                name = coupon.code.orEmpty(),
                summary = couponFormatter.formatSummary(coupon, getCachedStoreCurrency()),
                validationState = CouponValidationState.Unknown,
            )
        )

        is WooPosResolvedCartRow.CustomAmount -> listOf(
            WooPosCartItemViewState.CustomAmount(
                itemNumber = itemNumberProvider.incrementAndGet(),
                name = name,
                amount = amount,
                formattedAmount = formatPrice(amount),
                isTaxable = isTaxable,
            )
        )
    }

    private suspend fun handleNewTransactionIfNeeded() {
        if (_state.value.body == WooPosCartState.Body.Empty) {
            childrenToParentEventSender.sendToParent(OnNewTransactionStarted)
            analyticsTracker.track(InteractionWithCustomerStarted)
        }
    }

    private fun onBarcodeEvent(result: BarcodeInputDetector.BarcodeResult) {
        if (_state.value.isSavingBeforeResume) return
        if (_state.value.cartStatus !in listOf(EDITABLE, EMPTY)) {
            return
        }

        viewModelScope.launch {
            barcodeEventTracker.trackBarcodeEvent(result)

            when (result) {
                is BarcodeInputDetector.BarcodeResult.Success -> {
                    processBarcodeSuccess(result.barcode)
                }

                is BarcodeInputDetector.BarcodeResult.Error -> {
                    processBarcodeError(result)
                }
            }
        }
    }

    private suspend fun processBarcodeSuccess(barcode: String) {
        handleNewTransactionIfNeeded()
        val itemNumber = getItemNumber()

        WooPosCartItemViewState.Loading(itemNumber = itemNumber, name = barcode).let { loadingItem ->
            analyticsTracker.track(WooPosAnalyticsEvent.Event.ItemAddedToCart(item = loadingItem))
            updateCartItem(loadingItem)
        }

        val searchResult = searchByIdentifier(barcode)

        if (!isItemStillInCart(itemNumber)) {
            wooPosLogWrapper.w("Item no longer in the cart. Ignoring barcode scan result.")
            return
        }

        val cartItem = searchResult.mapToCartItem(identifier = barcode, itemNumber = itemNumber)
        if (cartItem is WooPosCartItemViewState.Error) {
            soundHelper.playBarcodeScanFailure()
        }

        analyticsTracker.track(WooPosAnalyticsEvent.Event.ItemAddedToCart(item = cartItem))
        updateCartItem(cartItem)
    }

    private suspend fun processBarcodeError(result: BarcodeInputDetector.BarcodeResult.Error) {
        handleNewTransactionIfNeeded()
        val itemNumber = getItemNumber()
        val errorMessage = when (result.failureReason) {
            BarcodeInputDetector.FailureReason.TOO_SHORT -> {
                resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_too_short)
            }

            BarcodeInputDetector.FailureReason.NO_TERMINATOR -> {
                resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_no_terminator)
            }
        }

        val errorItem = WooPosCartItemViewState.Error(
            itemNumber = itemNumber,
            name = result.barcode,
            message = errorMessage
        )

        soundHelper.playBarcodeScanFailure()
        analyticsTracker.track(WooPosAnalyticsEvent.Event.ItemAddedToCart(item = errorItem))
        updateCartItem(errorItem)
    }

    private fun isItemStillInCart(itemNumber: Int): Boolean {
        val body = _state.value.body
        return when (body) {
            is WooPosCartState.Body.Empty -> false
            is WooPosCartState.Body.WithItems -> body.itemsInCart.any { it.itemNumber == itemNumber }
        }
    }

    private fun getItemNumber(): Int {
        return when (_state.value.body) {
            is WooPosCartState.Body.Empty -> 1
            is WooPosCartState.Body.WithItems -> itemNumberProvider.incrementAndGet()
        }
    }

    private fun updateCartItem(newItem: WooPosCartItemViewState) {
        val currentState = _state.value

        _state.value = when (val body = currentState.body) {
            is WooPosCartState.Body.Empty -> {
                // The only place an empty cart gets items, so the customer interaction starts here, like on iOS.
                analyticsTrackingDataKeeper.startCustomerInteraction(System.currentTimeMillis())
                currentState.withBody(WooPosCartState.Body.WithItems(listOf(newItem)))
            }

            is WooPosCartState.Body.WithItems -> {
                val existingItemIndex = body.itemsInCart.indexOfFirst { it.itemNumber == newItem.itemNumber }

                val updatedItemsList = if (existingItemIndex != -1) {
                    body.itemsInCart.mapIndexed { index, item ->
                        if (index == existingItemIndex) newItem else item
                    }
                } else {
                    placeItemInList(body, newItem)
                }

                currentState.withBody(body.copy(itemsInCart = updatedItemsList))
            }
        }
    }

    private fun placeItemInList(
        currentState: WooPosCartState.Body.WithItems,
        newItem: WooPosCartItemViewState
    ): List<WooPosCartItemViewState> {
        val existingCoupons = currentState.itemsInCart.filterIsInstance<WooPosCartItemViewState.Coupon>()
        val existingCustomAmounts = currentState.itemsInCart.filterIsInstance<WooPosCartItemViewState.CustomAmount>()
        val existingOther = currentState.itemsInCart.filterNot {
            it is WooPosCartItemViewState.Coupon || it is WooPosCartItemViewState.CustomAmount
        }

        return when (newItem) {
            is WooPosCartItemViewState.Coupon -> {
                val couponAlreadyInCart = existingCoupons.any { it.id == newItem.id }
                if (couponAlreadyInCart) {
                    currentState.itemsInCart
                } else {
                    listOf(newItem) + existingCoupons + existingCustomAmounts + existingOther
                }
            }

            is WooPosCartItemViewState.CustomAmount -> {
                existingCoupons + listOf(newItem) + existingCustomAmounts + existingOther
            }

            else -> existingCoupons + existingCustomAmounts + listOf(newItem) + existingOther
        }
    }

    private fun updateToolbarState(newState: WooPosCartState): WooPosCartState {
        val itemsCount = resourceProvider.getQuantityString(
            newState.body.amountOfItems,
            default = R.string.woopos_items_in_cart_multiple,
            zero = R.string.woopos_items_in_cart_multiple,
            one = R.string.woopos_items_in_cart,
        )
        val newToolbar = when (newState.cartStatus) {
            EDITABLE -> {
                WooPosCartState.Toolbar(
                    backIconVisible = false,
                    itemsCount = itemsCount,
                    isClearAllButtonVisible = newState.body is WooPosCartState.Body.WithItems,
                    isParkButtonVisible = newState.toParkCartRequest(isParkingEnabled.value).canPark,
                )
            }

            CHECKOUT -> {
                WooPosCartState.Toolbar(
                    backIconVisible = true,
                    itemsCount = itemsCount,
                    isClearAllButtonVisible = false
                )
            }

            EMPTY -> {
                WooPosCartState.Toolbar(
                    backIconVisible = false,
                    itemsCount = null,
                    isClearAllButtonVisible = false
                )
            }
        }
        return if (newState.isSavingBeforeResume) {
            newState.copy(toolbar = newToolbar.copy(isClearAllButtonVisible = false, isParkButtonVisible = false))
        } else {
            newState.copy(toolbar = newToolbar)
        }
    }

    private fun updateStateDependingOnCartStatus(newState: WooPosCartState) =
        when {
            newState.isSavingBeforeResume -> newState.copy(
                areItemsRemovable = false,
                checkoutButtonState = WooPosCartState.CheckoutButtonState.Invisible,
            )

            else -> updateStateDependingOnCartStatusWhenUsable(newState)
        }

    private fun updateStateDependingOnCartStatusWhenUsable(newState: WooPosCartState) =
        when (newState.cartStatus) {
            EDITABLE -> {
                val checkoutButtonState = when {
                    newState.body !is WooPosCartState.Body.WithItems -> WooPosCartState.CheckoutButtonState.Invisible
                    cartContainsLoadingOrErrorItems(newState.body) -> WooPosCartState.CheckoutButtonState.Disabled
                    cartContainsPurchasableItems(newState.body) -> WooPosCartState.CheckoutButtonState.Enabled
                    else -> WooPosCartState.CheckoutButtonState.Invisible
                }
                newState.copy(
                    areItemsRemovable = true,
                    checkoutButtonState = checkoutButtonState,
                )
            }

            CHECKOUT, EMPTY -> {
                newState.copy(
                    areItemsRemovable = false,
                    checkoutButtonState = WooPosCartState.CheckoutButtonState.Invisible,
                )
            }
        }

    private fun updateCartStatusDependingOnItems(newState: WooPosCartState): WooPosCartState =
        when (newState.body) {
            is WooPosCartState.Body.Empty -> newState.copy(cartStatus = EMPTY)
            is WooPosCartState.Body.WithItems -> newState
        }

    // The stored flag comes from the order creation response; showing it is additionally
    // gated on the live cart so the note disappears the moment the user leaves checkout
    // or removes the coupons, without waiting for another order update.
    private fun updateCustomAmountDiscountNotAppliedNote(newState: WooPosCartState): WooPosCartState {
        val cartContainsCoupons = (newState.body as? WooPosCartState.Body.WithItems)
            ?.itemsInCart
            ?.any { it is WooPosCartItemViewState.Coupon } == true
        return newState.copy(
            isCustomAmountDiscountNotAppliedNoteVisible = newState.isCustomAmountDiscountNotAppliedNoteVisible &&
                newState.cartStatus == CHECKOUT &&
                cartContainsCoupons
        )
    }

    private fun sendEventToParent(event: ChildToParentEvent) {
        viewModelScope.launch {
            childrenToParentEventSender.sendToParent(event)
        }
    }

    private fun listenToReaderConnectionForAnalytics() {
        viewModelScope.launch {
            effectiveReaderStatusProvider.flow.collect { status ->
                analyticsTrackingDataKeeper.onReaderConnectionChanged(
                    isConnected = status == WooPosEffectiveReaderStatus.BluetoothConnected ||
                        status == WooPosEffectiveReaderStatus.RemoteConnected,
                    timestamp = System.currentTimeMillis(),
                )
            }
        }
    }

    private fun clearOrderResponseStateFromItems(body: WooPosCartState.Body.WithItems) =
        clearDiscountedFromProducts(
            body.itemsInCart.map { item ->
                when (item) {
                    is WooPosCartItemViewState.Coupon -> item.copy(validationState = CouponValidationState.Unknown)
                    is Product -> item
                    is WooPosCartItemViewState.CustomAmount -> item
                    is WooPosCartItemViewState.Error -> item
                    is WooPosCartItemViewState.Loading -> item
                }
            }
        )

    private fun clearDiscountedFromProducts(items: List<WooPosCartItemViewState>) = items.map { item ->
        when (item) {
            is Product.Simple -> item.copy(discounted = false)
            is Product.Variation -> item.copy(discounted = false)
            is WooPosCartItemViewState.Coupon -> item
            is WooPosCartItemViewState.CustomAmount -> item
            is WooPosCartItemViewState.Error -> item
            is WooPosCartItemViewState.Loading -> item
        }
    }

    private suspend fun WooPosProductModel.toCartListItem(itemNumber: Int): Product.Simple = Product.Simple(
        itemNumber = itemNumber,
        id = this.remoteId,
        name = name,
        description = null,
        price = formatPrice(pricing.displayPrice),
        imageUrl = firstImageUrl,
    )

    private suspend fun WooPosVariation.toCartListItem(
        itemNumber: Int,
        product: WooPosProductModel
    ): Product.Variation =
        Product.Variation(
            itemNumber = itemNumber,
            id = product.remoteId,
            variationId = this.remoteVariationId,
            name = product.name,
            description = getNameForPOS(variationMapper, product, resourceProvider),
            price = formatPrice(price),
            imageUrl = image?.source,
        )

    private fun getInitialValueOrHighestUsedItemNumberAfterProcessDeath() =
        (_state.value.body as? WooPosCartState.Body.WithItems)?.itemsInCart?.maxOfOrNull { it.itemNumber } ?: 1

    private fun cartContainsPurchasableItems(body: WooPosCartState.Body.WithItems) =
        body.itemsInCart.any { it is Product || it is WooPosCartItemViewState.CustomAmount }

    private fun cartContainsLoadingOrErrorItems(body: WooPosCartState.Body.WithItems) =
        body.itemsInCart.any { it is WooPosCartItemViewState.Loading || it is WooPosCartItemViewState.Error }

    private suspend fun WooPosSearchByIdentifierResult.mapToCartItem(
        identifier: String,
        itemNumber: Int,
    ): WooPosCartItemViewState {
        return when (this) {
            is WooPosSearchByIdentifierResult.Success -> {
                val product = this.product
                Product.Simple(
                    itemNumber = itemNumber,
                    id = product.remoteId,
                    name = product.name,
                    description = null,
                    price = formatPrice(product.pricing.displayPrice),
                    imageUrl = product.firstImageUrl
                )
            }

            is WooPosSearchByIdentifierResult.VariationSuccess -> {
                Product.Variation(
                    itemNumber = itemNumber,
                    id = variation.remoteProductId,
                    variationId = variation.remoteVariationId,
                    name = this.parentProduct.name,
                    description = variation.getNameForPOS(variationMapper, this.parentProduct, resourceProvider),
                    price = formatPrice(variation.price),
                    imageUrl = variation.image?.source
                )
            }

            is WooPosSearchByIdentifierResult.Failure -> {
                val errorMessage = when (this.error) {
                    WooPosSearchByIdentifierResult.Error.NotFound -> {
                        resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_product_not_found)
                    }

                    WooPosSearchByIdentifierResult.Error.NetworkError -> {
                        resourceProvider.getString(R.string.woopos_cart_barcode_scan_result_network_error)
                    }

                    is WooPosSearchByIdentifierResult.Error.UnknownError -> this.error.message
                    is WooPosSearchByIdentifierResult.Error.UnsupportedProduct -> {
                        resourceProvider.getString(
                            R.string.woopos_cart_barcode_scan_result_unsupported_product,
                            this.error.productName
                        )
                    }

                    is WooPosSearchByIdentifierResult.Error.ServerError -> {
                        resourceProvider.getString(
                            R.string.woopos_cart_barcode_scan_result_server_error,
                            this.error.message
                        )
                    }
                }
                WooPosCartItemViewState.Error(
                    itemNumber = itemNumber,
                    name = identifier,
                    message = errorMessage
                )
            }
        }
    }
}
