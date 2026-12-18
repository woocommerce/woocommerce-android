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
