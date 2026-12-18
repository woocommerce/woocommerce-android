package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailHeaderUiState
import com.woocommerce.android.ui.orders.details.OrderDetailPaidSummaryUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentAdjustmentUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundSectionUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundsUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductsUiState
import com.woocommerce.android.ui.orders.details.OrderDetailRefundedShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailRefundsCardUiState
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import com.woocommerce.android.ui.orders.details.OrderDetailToolbarUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewState

@Suppress("UnusedPrivateMember")
@PreviewLightDark
@Preview(name = "RTL", locale = "ar")
@Preview(name = "Large font", fontScale = 2f)
@Composable
private fun OrderDetailPart1Preview() {
    WooDesignSystemThemeWithBackground {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3),
        ) {
            OrderDetailTopAppBar(
                state = OrderDetailToolbarUiState(
                    title = "Order #1234",
                    isEditEnabled = true,
                    isOrderNavigationVisible = true,
                    isPreviousOrderEnabled = true,
                    isNextOrderEnabled = true,
                ),
                showNavigationIcon = true,
                showDivider = true,
                callbacks = OrderDetailToolbarCallbacks(
                    onBackClicked = {},
                    onPreviousOrderClicked = {},
                    onNextOrderClicked = {},
                    onEditClicked = {},
                ),
            )
            OrderDetailStatusSection(
                header = OrderDetailHeaderUiState(
                    dateTimeSubtitle = "Mar 3, 2026 at 10:42 AM",
                    billingName = "Alexandria Montgomery-Rutherford",
                    isPosOrder = true,
                ),
                status = OrderDetailStatusUiState(
                    statusLabel = "Awaiting fulfillment with an extremely long custom label",
                    statusKey = "processing",
                ),
                onEditOrderStatusClicked = {},
            )
            OrderDetailProductListSection(
                state = OrderDetailProductsUiState(
                    sectionTitle = "Products",
                    items = listOf(
                        OrderDetailProductRowUi.Simple(
                            previewProduct(itemId = 1L, name = "Blue Hoodie", total = "US$1,234,567.89"),
                        ),
                        OrderDetailProductRowUi.Grouped(
                            parent = previewProduct(itemId = 2L, name = "Bundle", total = "US$90.00", hasAddons = true),
                            children = listOf(
                                previewProduct(
                                    itemId = 3L,
                                    name = "Bundle item",
                                    total = "US$0.00",
                                    isZeroTotal = true,
                                ),
                            ),
                            formattedGroupTotal = "US$90.00",
                        ),
                    ),
                    isMarkOrderCompleteVisible = true,
                    isCreateShippingLabelVisible = true,
                    isProductMenuVisible = true,
                ),
                callbacks = previewProductCallbacks(),
            )
            OrderDetailRefundsCard(
                state = OrderDetailRefundsCardUiState(
                    title = "Refunds",
                    refundedProductsText = "2 products refunded",
                    refundedShippingLines = listOf(
                        OrderDetailRefundedShippingLineUi(
                            methodTitle = "Flat rate shipping",
                            formattedAmount = "-US$12.00",
                        ),
                    ),
                ),
                onViewRefundedProductsClicked = {},
            )
            OrderDetailPaymentSection(
                state = OrderDetailPaymentUiState(
                    showCoreBreakdown = true,
                    formattedProductsTotal = "US$1,234,567.89",
                    formattedShippingTotal = "US$12.00",
                    formattedTaxesTotal = "US$4.20",
                    formattedTotal = "US$1,234,584.09",
                    discount = OrderDetailPaymentAdjustmentUi(
                        formattedTotal = "-US$50.00",
                        itemsText = "SUMMER10",
                    ),
                    formattedFeesTotal = "US$3.00",
                    giftCardSummary = null,
                    paidSummary = OrderDetailPaidSummaryUi.Paid(
                        formattedPaidAmount = "US$1,234,584.09",
                        message = "Paid with card ending in 4242",
                    ),
                    refundSection = OrderDetailPaymentRefundSectionUi(
                        formattedNewTotal = "US$1,234,500.00",
                        refunds = OrderDetailPaymentRefundsUi.Items(
                            rows = listOf(
                                OrderDetailPaymentRefundRowUi(
                                    id = 9L,
                                    title = "Refund",
                                    formattedAmount = "-US$84.09",
                                    subtitle = "Issued by Store Manager",
                                ),
                            ),
                        ),
                    ),
                    isIssueRefundVisible = true,
                    isCollectPaymentVisible = false,
                    receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Visible,
                ),
                callbacks = OrderDetailPaymentCallbacks(
                    onSeeReceiptClicked = {},
                    onCollectPaymentClicked = {},
                    onIssueRefundClicked = {},
                    onPrintingInstructionsClicked = {},
                ),
            )
        }
    }
}

private fun previewProduct(
    itemId: Long,
    name: String,
    total: String,
    hasAddons: Boolean = false,
    isZeroTotal: Boolean = false,
) = OrderDetailProductItemUi(
    itemId = itemId,
    productId = itemId,
    variationId = 0L,
    isVariation = false,
    name = name,
    formattedTotal = total,
    quantityAndPriceText = "2 × US$45.00",
    skuText = "SKU-$itemId",
    attributesText = "Size: M, Color: Blue",
    hasAddons = hasAddons,
    isZeroTotal = isZeroTotal,
    imageUrl = null,
)

private fun previewProductCallbacks() = OrderDetailProductListCallbacks(
    onProductClicked = {},
    onViewAddonsClicked = {},
    onMarkOrderCompleteClicked = {},
    onCreateShippingLabelClicked = {},
    onShippingLabelNoticeClicked = {},
    onProductMenuCreateShippingLabelClicked = {},
)
