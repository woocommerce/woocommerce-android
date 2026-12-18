package com.woocommerce.android.ui.woopos.home

import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent.OrderSuccessfullyPaid.PaymentMethod
import com.woocommerce.android.ui.woopos.home.cart.WooPosCartItemViewState
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.ui.woopos.home.items.customamount.WooPosCustomAmountFormState
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosResolvedParkedCart
import com.woocommerce.android.ui.woopos.receiptprinting.WooPosPrintReceiptFailure
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.math.BigDecimal
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosChildrenToParentCommunication @Inject constructor() :
    WooPosChildrenToParentEventReceiver, WooPosChildrenToParentEventSender {
    private val _events = MutableSharedFlow<ChildToParentEvent>()
    override val events = _events.asSharedFlow()

    override suspend fun sendToParent(event: ChildToParentEvent) {
        _events.emit(event)
    }
}

sealed class ChildToParentEvent {
    data class CheckoutClicked(
        val itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData>
    ) : ChildToParentEvent()

    data object BackFromCheckoutToCartClicked : ChildToParentEvent()
    data object CartEmptied : ChildToParentEvent()
    data class ItemClickedInItemsList(
        val itemData: WooPosItemsViewModel.ItemClickedData,
        val eventForTracking: WooPosAnalyticsEvent.Event.ItemAddedToCart?
    ) : ChildToParentEvent()
    data object OnNewTransactionStarted : ChildToParentEvent()
    data object PaymentCollecting : ChildToParentEvent()
    data object PaymentInProgress : ChildToParentEvent()
    data object PaymentFailed : ChildToParentEvent()
    data object ReturnedFromCardReaderPaymentToCheckout : ChildToParentEvent()
    data object GoBackToCheckoutAfterFailedPayment : ChildToParentEvent()
    data class OrderSuccessfullyPaid(val paymentMethod: PaymentMethod) : ChildToParentEvent()
    data object ExitPosClicked : ChildToParentEvent()
    data object SetupBarcodeScannerClicked : ChildToParentEvent()
    data object CouponsValidationFailed : ChildToParentEvent()
    data class MissingVariationEvent(val variationId: Long) : ChildToParentEvent()
    data object RemoveCouponsClicked : ChildToParentEvent()
    data object CreateCouponClicked : ChildToParentEvent()
    data class CouponsRemoved(
        val cartDataList: List<WooPosItemsViewModel.ItemClickedData>
    ) : ChildToParentEvent()
    data class RemoveProductsClicked(val removedProductsIds: List<Long>) :
        ChildToParentEvent()
    data class ProductsRemoved(
        val cartDataList: List<WooPosItemsViewModel.ItemClickedData>
    ) : ChildToParentEvent()

    data class ToastMessageDisplayed(val message: String) : ChildToParentEvent()
    data object RefreshProductList : ChildToParentEvent()
    data object ShowCardReaderConnectionDialog : ChildToParentEvent()
    data object ShowReceiptPrinterSetupDialog : ChildToParentEvent()
    data class ShowPrintReceiptFailureDialog(val failure: WooPosPrintReceiptFailure) : ChildToParentEvent()

    data class CustomAmountFormRequested(
        val editing: WooPosCartItemViewState.CustomAmount? = null,
    ) : ChildToParentEvent()

    data class CustomAmountSubmitted(
        val name: String,
        val amount: BigDecimal,
        val isTaxable: Boolean,
        val editingItemNumber: Int? = null,
    ) : ChildToParentEvent()

    sealed class NavigationEvent : ChildToParentEvent() {
        data class ToCashPayment(val orderId: Long) : NavigationEvent()
        data class ToMarkOrderAsPaid(val orderId: Long) : NavigationEvent()
        data class ToScanToPay(val orderId: Long) : NavigationEvent()
        data class ToEmailReceipt(val orderId: Long) : NavigationEvent()
        data class ToCustomAmount(val mode: WooPosCustomAmountFormState.Mode) : NavigationEvent()
        data object ReturnHomeFromCashWhenCardPaymentStarted : NavigationEvent()
        data object ExitConfirmed : NavigationEvent()
        data object ToSettings : NavigationEvent()
        data object ToOrders : NavigationEvent()
        data class ToParkCart(val request: WooPosParkCartRequest) : NavigationEvent()

        // Children send it without a cart; the home view model attaches the cart's latest request when emitting it.
        data class ToParkedCarts(val currentCart: WooPosParkCartRequest? = null) : NavigationEvent()
    }

    data class CartContentsChanged(val request: WooPosParkCartRequest) : ChildToParentEvent()
    data object CartParked : ChildToParentEvent()
    data class ParkedCartResumed(val cart: WooPosResolvedParkedCart) : ChildToParentEvent()

    sealed class SearchEvent : ChildToParentEvent() {
        data class QueryChanged(val query: String) : SearchEvent()
        data class RecentSearchSelected(val query: String) : SearchEvent()
        object Finished : SearchEvent()
        object Started : SearchEvent()
    }

    data class OrderCreated(val data: WooPosOrderCreatedData) : ChildToParentEvent()

    sealed class SettingsEvent : ChildToParentEvent() {
        data class ShowSyncErrorDialog(
            val errorMessage: String,
            val isServerPermissionsError: Boolean = false
        ) : SettingsEvent()
        data object ShowCardReaderConnectionDialog : SettingsEvent()
        data object ShowCardReaderUpdateDialog : SettingsEvent()
        data object ShowReceiptPrinterSetupDialog : SettingsEvent()
    }
}

interface WooPosChildrenToParentEventReceiver {
    val events: Flow<ChildToParentEvent>
}

interface WooPosChildrenToParentEventSender {
    suspend fun sendToParent(event: ChildToParentEvent)
}
