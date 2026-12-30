package com.woocommerce.android.ui.woopos.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.util.WooPosSoundHelper
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.CheckoutClicked
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.CouponsRemoved
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.ItemClickedInItemsList
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderCreated
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.SearchEvent.ChangedQuery
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.SearchEvent.RecentSearchSelected
import com.woocommerce.android.ui.woopos.home.WooPosHomeState.DialogState
import com.woocommerce.android.ui.woopos.home.WooPosHomeState.ScreenPositionState
import com.woocommerce.android.ui.woopos.home.items.customamount.WooPosCustomAmountFormState
import com.woocommerce.android.ui.woopos.home.items.customamount.toEditMode
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeError
import com.woocommerce.android.ui.woopos.parkedcarts.ResumeParkedCartException
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosCurrentCart
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartWarning
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResumeParkedCart
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAutoLock
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.BackToCartTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class WooPosHomeViewModel @Inject constructor(
    private val childrenToParentEventReceiver: WooPosChildrenToParentEventReceiver,
    private val parentToChildrenEventSender: WooPosParentToChildrenEventSender,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val soundHelper: WooPosSoundHelper,
    private val preferencesRepository: WooPosPreferencesRepository,
    private val autoLock: WooPosAutoLock,
    private val resourceProvider: ResourceProvider,
    private val parkedCartsRepository: WooPosParkedCartsRepository,
    private val currentCart: WooPosCurrentCart,
    private val resumeParkedCart: WooPosResumeParkedCart,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val newTransactionMutex = Mutex()
    private var resumeJob: Job? = null

    private val _state = savedStateHandle.getStateFlow(
        scope = viewModelScope,
        key = "home_state",
        initialValue = WooPosHomeState(
            screenPositionState = ScreenPositionState.Products,
            dialogState = DialogState.Hidden,
        )
    )
    val state: StateFlow<WooPosHomeState> = _state

    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent: SharedFlow<String> = _toastEvent

    private val _navigationEvent = MutableSharedFlow<NavigationEvent>()
    val navigationEvent: SharedFlow<NavigationEvent> = _navigationEvent

    init {
        listenBottomEvents()
        viewModelScope.launch {
            soundHelper.preloadChaChing()
        }
    }

    override fun onCleared() {
        super.onCleared()
        soundHelper.onCleanup()
    }

    fun onUIEvent(event: WooPosHomeUIEvent) {
        when (event) {
            WooPosHomeUIEvent.SystemBackClicked -> handleSystemBackClicked()

            WooPosHomeUIEvent.PhoneOpenCartClicked -> {
                _state.value = _state.value.copy(
                    screenPositionState = ScreenPositionState.Cart
                )
            }

            WooPosHomeUIEvent.PhoneBackFromCartClicked -> {
                _state.value = _state.value.copy(
                    screenPositionState = ScreenPositionState.Products
                )
            }

            WooPosHomeUIEvent.PhoneBackFromCheckoutClicked -> handlePhoneBackFromCheckout()

            WooPosHomeUIEvent.ExitConfirmationDialogDismissed -> {
                _state.value = _state.value.copy(
                    dialogState = DialogState.Hidden
                )
            }

            WooPosHomeUIEvent.DismissScanningSetupDialog -> {
                _state.value = _state.value.copy(
                    dialogState = DialogState.Hidden
                )
            }

            WooPosHomeUIEvent.DismissCardReaderConnectionDialog,
            WooPosHomeUIEvent.DismissReceiptPrinterSetupDialog,
            WooPosHomeUIEvent.DismissPrintReceiptFailureDialog -> {
                _state.value = _state.value.copy(
                    dialogState = DialogState.Hidden
                )
            }

            WooPosHomeUIEvent.ReceiptPrinterConnected -> {
                _state.value = _state.value.copy(
                    dialogState = DialogState.Hidden
                )
                sendEventToChildren(ParentToChildrenEvent.ReceiptPrinterConnected)
            }

            is WooPosHomeUIEvent.PrintReceiptFailureActionSelected -> {
                _state.value = _state.value.copy(dialogState = DialogState.Hidden)
                sendEventToChildren(ParentToChildrenEvent.PrintReceiptFailureActionSelected(event.action))
            }

            WooPosHomeUIEvent.OnPaymentCompletedViaCash -> onOrderSuccessfullyPaid(
                PaymentMethod.CASH
            )

            WooPosHomeUIEvent.ExitPosClicked -> {
                if (_state.value.dialogState == DialogState.ExitConfirmationDialog) {
                    _state.value = _state.value.copy(dialogState = DialogState.Hidden)
                    viewModelScope.launch { _navigationEvent.emit(NavigationEvent.ExitConfirmed) }
                }
            }

            is WooPosHomeUIEvent.OnBarcodeEvent -> {
                sendEventToChildren(ParentToChildrenEvent.BarcodeEvent(event.result))
            }
        }
    }

    private fun showExitConfirmation() {
        _state.value = _state.value.copy(dialogState = DialogState.ExitConfirmationDialog)
    }

    fun onExitConfirmed() {
        viewModelScope.launch { analyticsTracker.track(WooPosAnalyticsEvent.Event.ExitConfirmed) }
    }

    private fun handleSystemBackClicked() {
        when (_state.value.screenPositionState) {
            ScreenPositionState.Checkout.CartWithTotals -> {
                _state.value = _state.value.copy(
                    screenPositionState = ScreenPositionState.Cart
                )
                sendEventToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
                viewModelScope.launch {
                    analyticsTracker.track(BackToCartTapped)
                }
            }

            ScreenPositionState.Checkout.FullScreenTotals -> {
                _state.value = _state.value.copy(
                    screenPositionState = ScreenPositionState.Cart
                )
                sendEventToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
            }

            ScreenPositionState.Checkout.Receipt -> viewModelScope.launch { startNewTransaction() }

            ScreenPositionState.Products,
            is ScreenPositionState.Cart -> {
                when (_state.value.dialogState) {
                    DialogState.Hidden -> showExitConfirmation()
                    else -> {
                        _state.value = _state.value.copy(
                            dialogState = DialogState.Hidden
                        )
                    }
                }
            }
        }
    }

    private fun handlePhoneBackFromCheckout() {
        val screenPositionState = _state.value.screenPositionState
        if (screenPositionState !is ScreenPositionState.Checkout) return
        if (screenPositionState == ScreenPositionState.Checkout.Receipt) {
            viewModelScope.launch { startNewTransaction() }
            return
        }

        _state.value = _state.value.copy(screenPositionState = ScreenPositionState.Products)
        sendEventToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
        if (screenPositionState == ScreenPositionState.Checkout.CartWithTotals) {
            viewModelScope.launch { analyticsTracker.track(BackToCartTapped) }
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun listenBottomEvents() {
        viewModelScope.launch {
            childrenToParentEventReceiver.events.collect { event ->
                when (event) {
                    is ChildToParentEvent.CheckoutClicked -> {
                        _state.value = _state.value.copy(
                            screenPositionState = ScreenPositionState.Checkout.CartWithTotals
                        )
                        sendEventToChildren(CheckoutClicked(event.itemClickedDataList))
                    }

                    is ChildToParentEvent.CartEmptied -> {
                        if (_state.value.screenPositionState == ScreenPositionState.Cart) {
                            _state.value = _state.value.copy(screenPositionState = ScreenPositionState.Products)
                        }
                    }

                    is ChildToParentEvent.BackFromCheckoutToCartClicked -> {
                        _state.value = _state.value.copy(
                            screenPositionState = ScreenPositionState.Cart
                        )
                        sendEventToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
                    }

                    is ChildToParentEvent.ItemClickedInItemsList -> {
                        sendEventToChildren(
                            ItemClickedInItemsList(
                                itemData = event.itemData,
                                eventForTracking = event.eventForTracking
                            )
                        )
                    }

                    ChildToParentEvent.OnNewTransactionStarted -> startNewTransaction()

                    is ChildToParentEvent.OrderSuccessfullyPaid -> onOrderSuccessfullyPaid(event.paymentMethod)

                    is ChildToParentEvent.PaymentCollecting -> {
                        _state.value = _state.value.copy(
                            screenPositionState = ScreenPositionState.Checkout.CartWithTotals
                        )
                    }

                    is ChildToParentEvent.PaymentInProgress,
                    is ChildToParentEvent.PaymentFailed -> {
                        _state.value = _state.value.copy(
                            screenPositionState = ScreenPositionState.Checkout.FullScreenTotals
                        )
                    }

                    is ChildToParentEvent.GoBackToCheckoutAfterFailedPayment,
                    is ChildToParentEvent.ReturnedFromCardReaderPaymentToCheckout -> {
                        _state.value = _state.value.copy(
                            screenPositionState = ScreenPositionState.Checkout.CartWithTotals
                        )
                    }

                    ChildToParentEvent.ExitPosClicked -> showExitConfirmation()

                    ChildToParentEvent.SetupBarcodeScannerClicked -> {
                        _state.value = _state.value.copy(
                            dialogState = DialogState.ScanningSetupDialog
                        )
                    }

                    is ChildToParentEvent.ToastMessageDisplayed -> {
                        viewModelScope.launch {
                            _toastEvent.emit(event.message)
                        }
                    }

                    is NavigationEvent -> viewModelScope.launch { handleNavigationEvent(event) }
                    is ChildToParentEvent.SearchEvent.QueryChanged -> {
                        sendEventToChildren(ChangedQuery(event.query))
                    }

                    ChildToParentEvent.SearchEvent.Finished -> {
                        sendEventToChildren(ParentToChildrenEvent.SearchEvent.Finished)
                    }

                    ChildToParentEvent.SearchEvent.Started -> {
                        sendEventToChildren(ParentToChildrenEvent.SearchEvent.Started)
                    }

                    is ChildToParentEvent.SearchEvent.RecentSearchSelected -> {
                        sendEventToChildren(RecentSearchSelected(event.query))
                    }

                    is ChildToParentEvent.OrderCreated -> {
                        sendEventToChildren(OrderCreated(event.data))
                    }
                    is ChildToParentEvent.CouponsValidationFailed -> {
                        sendEventToChildren(ParentToChildrenEvent.CouponsValidationFailed)
                    }

                    is ChildToParentEvent.MissingVariationEvent -> {
                        sendEventToChildren(ParentToChildrenEvent.MissingVariationEvent(event.variationId))
                    }

                    is ChildToParentEvent.RemoveCouponsClicked -> {
                        sendEventToChildren(ParentToChildrenEvent.RemoveCouponsClicked)
                    }

                    ChildToParentEvent.CreateCouponClicked -> {
                        sendEventToChildren(ParentToChildrenEvent.CreateCouponClicked)
                    }

                    is ChildToParentEvent.CouponsRemoved -> {
                        sendEventToChildren(CouponsRemoved(event.cartDataList))
                    }

                    is ChildToParentEvent.RemoveProductsClicked -> {
                        sendEventToChildren(ParentToChildrenEvent.RemoveProductsClicked(event.removedProductsIds))
                    }

                    is ChildToParentEvent.ProductsRemoved -> {
                        sendEventToChildren(ParentToChildrenEvent.ProductsRemoved(event.cartDataList))
                    }

                    ChildToParentEvent.RefreshProductList -> {
                        sendEventToChildren(ParentToChildrenEvent.RefreshProductList)
                    }

                    ChildToParentEvent.ShowCardReaderConnectionDialog -> {
                        _state.value = _state.value.copy(
                            dialogState = DialogState.CardReaderConnectionDialog
                        )
                    }

                    ChildToParentEvent.ShowReceiptPrinterSetupDialog -> {
                        _state.value = _state.value.copy(
                            dialogState = DialogState.ReceiptPrinterSetupDialog
                        )
                    }

                    is ChildToParentEvent.ShowPrintReceiptFailureDialog -> {
                        val position = _state.value.screenPositionState
                        val showsFullScreenTotals = position == ScreenPositionState.Checkout.FullScreenTotals ||
                            position == ScreenPositionState.Checkout.Receipt
                        if (showsFullScreenTotals && _state.value.dialogState == DialogState.Hidden) {
                            _state.value = _state.value.copy(
                                dialogState = DialogState.PrintReceiptFailureDialog(event.failure)
                            )
                        }
                    }

                    is ChildToParentEvent.CustomAmountFormRequested -> {
                        val mode = event.editing?.toEditMode() ?: WooPosCustomAmountFormState.Mode.Add
                        handleNavigationEvent(NavigationEvent.ToCustomAmount(mode))
                    }

                    is ChildToParentEvent.CustomAmountSubmitted -> {
                        sendEventToChildren(
                            ParentToChildrenEvent.CustomAmountSubmitted(
                                name = event.name,
                                amount = event.amount,
                                isTaxable = event.isTaxable,
                                editingItemNumber = event.editingItemNumber,
                            )
                        )
                    }

                    ChildToParentEvent.CartParked -> {
                        if (_state.value.screenPositionState == ScreenPositionState.Cart) {
                            _state.value = _state.value.copy(screenPositionState = ScreenPositionState.Products)
                        }
                        sendEventToChildren(ParentToChildrenEvent.CartParked)
                        showToast(resourceProvider.getString(R.string.woopos_parked_carts_cart_parked))
                    }

                    is ChildToParentEvent.ParkedCartResumed -> onParkedCartResumed(event)

                    is ChildToParentEvent.SettingsEvent -> Unit
                }
            }
        }
    }

    private fun onParkedCartResumed(event: ChildToParentEvent.ParkedCartResumed) {
        // A second resume while the current cart is still being saved would replace it before it is safe.
        if (resumeJob?.isActive == true) return
        resumeJob = viewModelScope.launch {
            // The resumed cart is editable, so checkout or a receipt must not stay on screen over it. The cart is
            // shown before any save, so the wait shows on the cart: the sheet on phones, the cart pane on tablets.
            startNewTransaction()
            _state.value = _state.value.copy(screenPositionState = ScreenPositionState.Cart)
            if (event.saveCurrentCartFirst && !saveCurrentCart()) return@launch

            parentToChildrenEventSender.sendToChildren(ParentToChildrenEvent.ParkedCartResumed(event.cart))
            analyticsTracker.track(WooPosAnalyticsEvent.Event.ParkedCartResumed)
            if (event.cart.missingCouponCodes.isNotEmpty()) {
                showToast(
                    resourceProvider.getString(
                        R.string.woopos_parked_carts_missing_coupons,
                        event.cart.missingCouponCodes.joinToString(", ")
                    )
                )
            }
            // The cart is usable while the store is checked; a failure leaves the items and warns instead.
            viewModelScope.launch { finishResume(event.cartId) }
        }
    }

    private suspend fun saveCurrentCart(): Boolean {
        val request = currentCart.request.value
        if (request == null || !request.canPark) return true
        parentToChildrenEventSender.sendToChildren(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = true))
        if (parkedCartsRepository.park(request, name = null).isFailure) {
            parentToChildrenEventSender.sendToChildren(ParentToChildrenEvent.SavingCartBeforeResume(isSaving = false))
            parentToChildrenEventSender.sendToChildren(
                ParentToChildrenEvent.ParkedCartWarningShown(WooPosParkedCartWarning.SAVE_FAILED)
            )
            return false
        }
        analyticsTracker.track(WooPosAnalyticsEvent.Event.CartParked)
        return true
    }

    private suspend fun finishResume(cartId: Long) {
        val error = resumeParkedCart.finish(cartId).exceptionOrNull() ?: return
        val warning = if ((error as? ResumeParkedCartException)?.error == ResumeError.AlreadyResumed) {
            WooPosParkedCartWarning.ALREADY_RESUMED
        } else {
            WooPosParkedCartWarning.NOT_REMOVED
        }
        parentToChildrenEventSender.sendToChildren(ParentToChildrenEvent.ParkedCartWarningShown(warning))
    }

    private fun showToast(message: String) {
        viewModelScope.launch { _toastEvent.emit(message) }
    }

    private fun sendEventToChildren(event: ParentToChildrenEvent) {
        viewModelScope.launch {
            parentToChildrenEventSender.sendToChildren(event)
        }
    }

    private suspend fun startNewTransaction() = newTransactionMutex.withLock {
        val previousPosition = _state.value.screenPositionState
        if (previousPosition == ScreenPositionState.Products) return@withLock

        if (previousPosition == ScreenPositionState.Checkout.Receipt) autoLock.onNewOrderStarted()
        _state.value = _state.value.copy(screenPositionState = ScreenPositionState.Products)
    }

    private suspend fun handleNavigationEvent(event: NavigationEvent) {
        when (event) {
            NavigationEvent.ToOrders, NavigationEvent.ToParkedCarts -> cancelCheckout()
            else -> Unit
        }
        _navigationEvent.emit(event)
    }

    private suspend fun cancelCheckout() {
        val position = _state.value.screenPositionState
        if (position !is ScreenPositionState.Checkout || position == ScreenPositionState.Checkout.Receipt) return

        _state.value = _state.value.copy(
            screenPositionState = ScreenPositionState.Cart
        )
        parentToChildrenEventSender.sendToChildren(ParentToChildrenEvent.BackFromCheckoutToCartClicked)
    }

    private fun onOrderSuccessfullyPaid(paymentMethod: PaymentMethod) {
        viewModelScope.launch {
            if (preferencesRepository.isPaymentSuccessSoundEnabled.first()) {
                soundHelper.playChaChing()
            }
        }
        _state.value = _state.value.copy(
            screenPositionState = ScreenPositionState.Checkout.Receipt
        )
        sendEventToChildren(ParentToChildrenEvent.OrderSuccessfullyPaid(paymentMethod))
    }
}
