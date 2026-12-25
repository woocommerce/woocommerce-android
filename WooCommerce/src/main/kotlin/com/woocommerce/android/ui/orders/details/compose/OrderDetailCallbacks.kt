package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.runtime.Immutable
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi

@Immutable
data class OrderDetailToolbarCallbacks(
    val onBackClicked: () -> Unit,
    val onPreviousOrderClicked: () -> Unit,
    val onNextOrderClicked: () -> Unit,
    val onEditClicked: () -> Unit,
)

@Immutable
data class OrderDetailProductListCallbacks(
    val onProductClicked: (OrderDetailProductItemUi) -> Unit,
    val onViewAddonsClicked: (itemId: Long) -> Unit,
    val onMarkOrderCompleteClicked: () -> Unit,
    val onCreateShippingLabelClicked: () -> Unit,
    val onShippingLabelNoticeClicked: () -> Unit,
    val onProductMenuCreateShippingLabelClicked: () -> Unit,
)

@Immutable
data class OrderDetailPaymentCallbacks(
    val onSeeReceiptClicked: () -> Unit,
    val onCollectPaymentClicked: () -> Unit,
    val onIssueRefundClicked: () -> Unit,
    val onPrintingInstructionsClicked: () -> Unit,
)

@Immutable
data class OrderDetailCustomerCallbacks(
    val onEditCustomerNoteClicked: () -> Unit,
    val onEditShippingAddressClicked: () -> Unit,
    val onEditBillingAddressClicked: () -> Unit,
    val onEmailClicked: () -> Unit,
    val onCallClicked: () -> Unit,
    val onMessageClicked: () -> Unit,
    val onWhatsAppClicked: () -> Unit,
    val onTelegramClicked: () -> Unit,
    val onBillingExpandedChanged: (isExpanded: Boolean) -> Unit,
    val onViewCustomerOrdersClicked: () -> Unit,
)

@Immutable
data class OrderDetailWooShippingCallbacks(
    val onCreateShippingLabelClicked: (shipmentLocalId: String) -> Unit,
    val onViewShippingLabelClicked: (shipmentLocalId: String) -> Unit,
    val onRequestRefundClicked: (labelId: Long) -> Unit,
    val onCopyTrackingNumber: (trackingNumber: String) -> Unit,
    val onTrackShipment: (trackingLink: String) -> Unit,
)

@Immutable
data class OrderDetailLegacyShippingLabelsCallbacks(
    val onProductClicked: (OrderDetailProductItemUi) -> Unit,
    val onPrintShippingLabelClicked: (labelId: Long) -> Unit,
    val onRefundShippingLabelClicked: (labelId: Long) -> Unit,
    val onPrintCustomsFormClicked: (labelId: Long) -> Unit,
    val onCopyTrackingNumber: (trackingNumber: String) -> Unit,
    val onTrackShipment: (trackingLink: String) -> Unit,
)

@Immutable
data class OrderDetailShipmentTrackingCallbacks(
    val onAddTrackingClicked: () -> Unit,
    val onCopyTrackingNumber: (trackingNumber: String) -> Unit,
    val onTrackShipment: (trackingLink: String) -> Unit,
    val onDeleteTrackingClicked: (trackingNumber: String) -> Unit,
)

@Immutable
data class OrderDetailScreenCallbacks(
    val toolbar: OrderDetailToolbarCallbacks,
    val onRefreshRequested: () -> Unit,
    val onEditOrderStatusClicked: () -> Unit,
    val onAiThankYouNoteClicked: () -> Unit,
    val productList: OrderDetailProductListCallbacks,
    val onCustomFieldsClicked: () -> Unit,
    val onViewRefundedProductsClicked: () -> Unit,
    val wooShipping: OrderDetailWooShippingCallbacks,
    val legacyShippingLabels: OrderDetailLegacyShippingLabelsCallbacks,
    val payment: OrderDetailPaymentCallbacks,
    val customer: OrderDetailCustomerCallbacks,
    val shipmentTracking: OrderDetailShipmentTrackingCallbacks,
    val onAddOrderNoteClicked: () -> Unit,
    val onTrashOrderClicked: () -> Unit,
)
