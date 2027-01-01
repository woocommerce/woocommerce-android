package com.woocommerce.android.ui.orders.details

import androidx.compose.runtime.Immutable
import com.woocommerce.android.model.Subscription

@Immutable
data class OrderDetailUiState(
    val toolbar: OrderDetailToolbarUiState = OrderDetailToolbarUiState(),
    val screenState: OrderDetailScreenState = OrderDetailScreenState.None,
    val isRefreshing: Boolean = false,
) {
    companion object {
        val Initial = OrderDetailUiState()
    }
}

@Immutable
data class OrderDetailToolbarUiState(
    val title: String = "",
    val isEditEnabled: Boolean = false,
    val isOrderNavigationVisible: Boolean = false,
    val isPreviousOrderEnabled: Boolean = false,
    val isNextOrderEnabled: Boolean = false,
)

sealed interface OrderDetailScreenState {
    data object Loading : OrderDetailScreenState

    data object Empty : OrderDetailScreenState

    data object None : OrderDetailScreenState

    @Immutable
    data class Content(val sections: OrderDetailContentUiState) : OrderDetailScreenState
}

@Immutable
data class OrderDetailContentUiState(
    val orderId: Long = 0L,
    val header: OrderDetailHeaderUiState,
    val orderStatus: OrderDetailStatusUiState?,
    val isAiThankYouNoteVisible: Boolean,
    val products: OrderDetailProductsUiState?,
    val customAmounts: List<OrderDetailCustomAmountUi>,
    val shippingLines: List<OrderDetailShippingLineUi>,
    val refundedItems: OrderDetailRefundsCardUiState?,
    val wooShippingShipments: List<OrderDetailWooShippingShipmentUi>,
    val legacyShippingLabels: List<OrderDetailShippingLabelUi>,
    val otherAdditionalCheckoutFields: List<AdditionalCheckoutField>,
    val payment: OrderDetailPaymentUiState,
    val customer: OrderDetailCustomerUiState,
    val subscriptions: List<OrderDetailSubscriptionUi>,
    val giftCards: List<OrderDetailGiftCardUi>,
    val shipmentTrackings: OrderDetailShipmentTrackingUiState?,
    val attribution: OrderDetailAttributionUiState?,
    val timeline: OrderDetailTimelineUiState,
)

@Immutable
data class OrderDetailHeaderUiState(
    val dateTimeSubtitle: String,
    val billingName: String,
    val isPosOrder: Boolean,
)

@Immutable
data class OrderDetailStatusUiState(
    val statusLabel: String,
    val statusKey: String,
)

@Immutable
data class OrderDetailProductsUiState(
    val sectionTitle: String,
    val items: List<OrderDetailProductRowUi>,
    val isMarkOrderCompleteVisible: Boolean,
    val isCreateShippingLabelVisible: Boolean,
    val isProductMenuVisible: Boolean,
)

@Immutable
sealed interface OrderDetailProductRowUi {
    data class Simple(val item: OrderDetailProductItemUi) : OrderDetailProductRowUi

    data class Grouped(
        val parent: OrderDetailProductItemUi,
        val children: List<OrderDetailProductItemUi>,
        val formattedGroupTotal: String,
    ) : OrderDetailProductRowUi
}

@Immutable
data class OrderDetailProductItemUi(
    val itemId: Long,
    val productId: Long,
    val variationId: Long,
    val isVariation: Boolean,
    val name: String,
    val formattedTotal: String,
    val quantityAndPriceText: String,
    val skuText: String?,
    val attributesText: String,
    val hasAddons: Boolean,
    val isZeroTotal: Boolean,
    val imageUrl: String?,
)

@Immutable
data class OrderDetailCustomAmountUi(
    val id: Long,
    val name: String,
    val formattedTotal: String,
)

@Immutable
data class OrderDetailShippingLineUi(
    val id: Long,
    val name: String,
    val methodName: String?,
    val formattedTotal: String,
)

@Immutable
data class OrderDetailRefundsCardUiState(
    val title: String,
    val refundedProductsText: String?,
    val refundedShippingLines: List<OrderDetailRefundedShippingLineUi>,
)

@Immutable
data class OrderDetailRefundedShippingLineUi(
    val methodTitle: String,
    val formattedAmount: String,
)

@Immutable
data class OrderDetailWooShippingShipmentUi(
    val localId: String,
    val position: Int,
    val count: Int,
    val purchased: Boolean,
    val refunded: Boolean,
    val itemsCountText: String,
    val items: List<OrderDetailWooShippingItemUi>,
    val labelId: Long?,
    val trackingNumber: String,
    val trackingLink: String,
)

@Immutable
data class OrderDetailWooShippingItemUi(
    val title: String,
    val quantity: String,
    val imageUrl: String?,
)

@Immutable
sealed interface OrderDetailShippingLabelUi {
    data class UnpackagedProducts(
        val headerTitle: String,
        val products: List<OrderDetailProductItemUi>,
    ) : OrderDetailShippingLabelUi

    data class PurchasedLabel(
        val labelId: Long,
        val packageTitle: String,
        val itemsCountText: String,
        val products: List<OrderDetailProductItemUi>,
        val originAddress: String?,
        val destinationAddress: String?,
        val packageName: String,
        val carrierInfo: String,
        val trackingState: OrderDetailShippingLabelTrackingUi,
        val hasCommercialInvoice: Boolean,
    ) : OrderDetailShippingLabelUi
}

@Immutable
sealed interface OrderDetailShippingLabelTrackingUi {
    data class Active(val trackingNumber: String, val trackingLink: String) : OrderDetailShippingLabelTrackingUi

    data class Refunded(val title: String, val subtitle: String) : OrderDetailShippingLabelTrackingUi
}

@Immutable
data class OrderDetailPaymentUiState(
    val showCoreBreakdown: Boolean,
    val formattedProductsTotal: String,
    val formattedShippingTotal: String,
    val formattedTaxesTotal: String,
    val formattedTotal: String,
    val discount: OrderDetailPaymentAdjustmentUi?,
    val formattedFeesTotal: String?,
    val giftCardSummary: OrderDetailPaymentAdjustmentUi?,
    val paidSummary: OrderDetailPaidSummaryUi,
    val refundSection: OrderDetailPaymentRefundSectionUi?,
    val isIssueRefundVisible: Boolean,
    val isCollectPaymentVisible: Boolean,
    val receiptButtonStatus: OrderDetailViewState.ReceiptButtonStatus,
)

@Immutable
data class OrderDetailPaymentAdjustmentUi(
    val formattedTotal: String,
    val itemsText: String,
)

@Immutable
sealed interface OrderDetailPaidSummaryUi {
    data class Paid(val formattedPaidAmount: String, val message: String) : OrderDetailPaidSummaryUi

    data class OnHold(val message: String) : OrderDetailPaidSummaryUi
}

@Immutable
data class OrderDetailPaymentRefundSectionUi(
    val formattedNewTotal: String,
    val refunds: OrderDetailPaymentRefundsUi,
)

@Immutable
sealed interface OrderDetailPaymentRefundsUi {
    data class Items(val rows: List<OrderDetailPaymentRefundRowUi>) : OrderDetailPaymentRefundsUi

    data class TotalOnly(val formattedRefundTotal: String) : OrderDetailPaymentRefundsUi
}

@Immutable
data class OrderDetailPaymentRefundRowUi(
    val id: Long,
    val title: String,
    val formattedAmount: String,
    val subtitle: String,
)

@Immutable
data class OrderDetailCustomerUiState(
    val billingAddress: String,
    val shippingAddress: String,
    val isVirtualOrder: Boolean,
    val shippingMethodTitle: String?,
    val formattedCustomerNote: String?,
    val email: String,
    val phone: String?,
    val billingCheckoutFields: List<AdditionalCheckoutField>,
    val shippingCheckoutFields: List<AdditionalCheckoutField>,
    val hasCustomerId: Boolean,
)

@Immutable
data class OrderDetailSubscriptionUi(
    val id: Long,
    val title: String,
    val status: Subscription.Status,
    val formattedStartDate: String,
    val formattedEndDate: String?,
    val formattedTotalWithPeriod: String,
)

@Immutable
data class OrderDetailGiftCardUi(
    val code: String,
    val formattedUsedAmount: String,
)

@Immutable
data class OrderDetailShipmentTrackingUiState(
    val items: List<OrderDetailShipmentTrackingItemUi>,
)

@Immutable
data class OrderDetailShipmentTrackingItemUi(
    val remoteTrackingId: String,
    val provider: String,
    val trackingNumber: String,
    val formattedDateShipped: String,
    val trackingLink: String,
)

@Immutable
data class OrderDetailAttributionUiState(
    val originLabel: String,
    val sourceType: String?,
    val campaign: String?,
    val source: String?,
    val medium: String?,
    val deviceType: String?,
    val sessionPageViews: String?,
) {
    val hasAdditionalDetails: Boolean
        get() = campaign != null ||
            source != null ||
            sourceType != null ||
            medium != null ||
            deviceType != null ||
            sessionPageViews != null
}

@Immutable
data class OrderDetailTimelineUiState(
    val groups: List<OrderDetailTimelineGroupUi>,
)

@Immutable
data class OrderDetailTimelineGroupUi(
    val dateHeader: String,
    val entries: List<OrderDetailTimelineEntryUi>,
)

@Immutable
data class OrderDetailTimelineEntryUi(
    val content: OrderDetailTimelineContentUi,
    val caption: String,
)

@Immutable
sealed interface OrderDetailTimelineContentUi {
    data class Note(val type: OrderDetailNoteType, val html: String) : OrderDetailTimelineContentUi

    data class Refund(val text: String) : OrderDetailTimelineContentUi

    data class ShippingLabel(val text: String) : OrderDetailTimelineContentUi
}

enum class OrderDetailNoteType { Customer, System, Private }
