package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woocommerce.android.ui.compose.component.WCPullToRefreshBox
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailContentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailCustomAmountUi
import com.woocommerce.android.ui.orders.details.OrderDetailCustomerUiState
import com.woocommerce.android.ui.orders.details.OrderDetailHeaderUiState
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailPaidSummaryUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductsUiState
import com.woocommerce.android.ui.orders.details.OrderDetailScreenState
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineContentUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineEntryUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineGroupUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineUiState
import com.woocommerce.android.ui.orders.details.OrderDetailToolbarUiState
import com.woocommerce.android.ui.orders.details.OrderDetailUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewModel
import com.woocommerce.android.ui.orders.details.OrderDetailViewState
import com.woocommerce.android.util.PhoneContactOption

@Composable
internal fun OrderDetailScreen(
    viewModel: OrderDetailViewModel,
    showNavigationIcon: Boolean,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    horizontalContentPadding: Dp,
    callbacks: OrderDetailScreenCallbacks,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    OrderDetailScreen(
        state = uiState,
        showNavigationIcon = showNavigationIcon,
        isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
        availablePhoneContactOptions = availablePhoneContactOptions,
        horizontalContentPadding = horizontalContentPadding,
        callbacks = callbacks,
    )
}

@Composable
internal fun OrderDetailScreen(
    state: OrderDetailUiState,
    showNavigationIcon: Boolean,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    horizontalContentPadding: Dp,
    callbacks: OrderDetailScreenCallbacks,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val screenState = state.screenState
    Surface(
        modifier = modifier.fillMaxSize(),
        color = WooTheme.colors.surface.default,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            OrderDetailTopAppBar(
                state = state.toolbar,
                showNavigationIcon = showNavigationIcon,
                showDivider = screenState is OrderDetailScreenState.Content && listState.canScrollBackward,
                callbacks = callbacks.toolbar,
            )
            WCPullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = callbacks.onRefreshRequested,
                enabled = screenState is OrderDetailScreenState.Content ||
                    screenState is OrderDetailScreenState.None,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                OrderDetailScreenBody(
                    screenState = screenState,
                    listState = listState,
                    horizontalContentPadding = horizontalContentPadding,
                    isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
                    availablePhoneContactOptions = availablePhoneContactOptions,
                    callbacks = callbacks,
                )
            }
        }
    }
}

@Composable
private fun OrderDetailScreenBody(
    screenState: OrderDetailScreenState,
    listState: LazyListState,
    horizontalContentPadding: Dp,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailScreenCallbacks,
) {
    when (screenState) {
        OrderDetailScreenState.Loading -> OrderDetailLoadingState(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalContentPadding),
        )

        OrderDetailScreenState.Empty -> OrderDetailEmptyState(modifier = Modifier.fillMaxSize())

        OrderDetailScreenState.None -> OrderDetailNoOrderState(modifier = Modifier.fillMaxSize())

        is OrderDetailScreenState.Content -> OrderDetailContentList(
            content = screenState.sections,
            listState = listState,
            horizontalContentPadding = horizontalContentPadding,
            isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
            availablePhoneContactOptions = availablePhoneContactOptions,
            callbacks = callbacks,
        )
    }
}

@Composable
private fun OrderDetailContentList(
    content: OrderDetailContentUiState,
    listState: LazyListState,
    horizontalContentPadding: Dp,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailScreenCallbacks,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = horizontalContentPadding,
            end = horizontalContentPadding,
            top = 0.dp,
            bottom = WooTheme.spacing.space5,
        ),
        modifier = Modifier
            .fillMaxSize()
            .testTag(OrderDetailTestTags.ORDER_DETAIL_CONTAINER),
    ) {
        orderSummarySections(content, callbacks)
        productAndShippingSections(content, callbacks)
        paymentAndCustomerSections(
            content = content,
            isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
            availablePhoneContactOptions = availablePhoneContactOptions,
            callbacks = callbacks,
        )
        trailingSections(content, callbacks)
    }
}

private fun LazyListScope.orderSummarySections(
    content: OrderDetailContentUiState,
    callbacks: OrderDetailScreenCallbacks,
) {
    item(key = "order_status") {
        OrderDetailStatusSection(
            header = content.header,
            status = content.orderStatus,
            onEditOrderStatusClicked = callbacks.onEditOrderStatusClicked,
        )
    }
    if (content.isAiThankYouNoteVisible) {
        item(key = "ai_thank_you") {
            OrderDetailAiThankYouCard(onAiThankYouNoteClicked = callbacks.onAiThankYouNoteClicked)
        }
    }
    content.products?.let { products ->
        item(key = "products") {
            OrderDetailProductListSection(state = products, callbacks = callbacks.productList)
        }
    }
    if (content.customAmounts.isNotEmpty()) {
        item(key = "custom_amounts") {
            OrderDetailCustomAmountsSection(items = content.customAmounts)
        }
    }
    item(key = "custom_fields") {
        OrderDetailCustomFieldsCard(onCustomFieldsClicked = callbacks.onCustomFieldsClicked)
    }
    if (content.shippingLines.isNotEmpty()) {
        item(key = "shipping_lines") {
            OrderDetailShippingLinesSection(items = content.shippingLines)
        }
    }
}

private fun LazyListScope.productAndShippingSections(
    content: OrderDetailContentUiState,
    callbacks: OrderDetailScreenCallbacks,
) {
    content.refundedItems?.let { refunds ->
        item(key = "refunded_items") {
            OrderDetailRefundsCard(
                state = refunds,
                onViewRefundedProductsClicked = callbacks.onViewRefundedProductsClicked,
            )
        }
    }
    if (content.wooShippingShipments.isNotEmpty()) {
        item(key = "woo_shipping") {
            OrderDetailWooShippingSection(
                shipments = content.wooShippingShipments,
                callbacks = callbacks.wooShipping,
            )
        }
    }
    if (content.legacyShippingLabels.isNotEmpty()) {
        item(key = "legacy_shipping_labels") {
            OrderDetailLegacyShippingLabelsSection(
                labels = content.legacyShippingLabels,
                callbacks = callbacks.legacyShippingLabels,
            )
        }
    }
    if (content.otherAdditionalCheckoutFields.isNotEmpty()) {
        item(key = "additional_checkout_info") {
            OrderDetailAdditionalCheckoutInfoSection(fields = content.otherAdditionalCheckoutFields)
        }
    }
}

private fun LazyListScope.paymentAndCustomerSections(
    content: OrderDetailContentUiState,
    isViewCustomerOrdersVisible: Boolean,
    availablePhoneContactOptions: List<PhoneContactOption>,
    callbacks: OrderDetailScreenCallbacks,
) {
    item(key = "payment") {
        OrderDetailPaymentSection(state = content.payment, callbacks = callbacks.payment)
    }
    item(key = "customer") {
        OrderDetailCustomerSection(
            state = content.customer,
            isViewCustomerOrdersVisible = isViewCustomerOrdersVisible,
            availablePhoneContactOptions = availablePhoneContactOptions,
            callbacks = callbacks.customer,
        )
    }
    if (content.subscriptions.isNotEmpty()) {
        item(key = "subscriptions") {
            OrderDetailSubscriptionsSection(items = content.subscriptions)
        }
    }
    if (content.giftCards.isNotEmpty()) {
        item(key = "gift_cards") {
            OrderDetailGiftCardsSection(items = content.giftCards)
        }
    }
}

private fun LazyListScope.trailingSections(
    content: OrderDetailContentUiState,
    callbacks: OrderDetailScreenCallbacks,
) {
    content.shipmentTrackings?.let { trackings ->
        item(key = "shipment_tracking") {
            OrderDetailShipmentTrackingSection(
                state = trackings,
                callbacks = callbacks.shipmentTracking,
            )
        }
    }
    content.attribution?.let { attribution ->
        item(key = "attribution") {
            OrderDetailAttributionSection(state = attribution)
        }
    }
    item(key = "timeline") {
        OrderDetailTimelineSection(
            state = content.timeline,
            onAddOrderNoteClicked = callbacks.onAddOrderNoteClicked,
        )
    }
    item(key = "trash") {
        OrderDetailTrashCard(onTrashClicked = callbacks.onTrashOrderClicked)
    }
}

@PreviewLightDark
@Preview(name = "RTL", locale = "ar")
@Preview(name = "Large font", fontScale = 2f)
@Composable
private fun OrderDetailScreenContentPreview() {
    WooDesignSystemThemeWithBackground {
        OrderDetailScreen(
            state = previewOrderDetailUiState(OrderDetailScreenState.Content(sections = previewContentState())),
            showNavigationIcon = true,
            isViewCustomerOrdersVisible = true,
            availablePhoneContactOptions = listOf(PhoneContactOption.CALL, PhoneContactOption.SMS),
            horizontalContentPadding = 0.dp,
            callbacks = previewScreenCallbacks(),
        )
    }
}

@PreviewLightDark
@Composable
private fun OrderDetailScreenLoadingPreview() {
    WooDesignSystemThemeWithBackground {
        OrderDetailScreen(
            state = previewOrderDetailUiState(OrderDetailScreenState.Loading),
            showNavigationIcon = true,
            isViewCustomerOrdersVisible = false,
            availablePhoneContactOptions = emptyList(),
            horizontalContentPadding = 0.dp,
            callbacks = previewScreenCallbacks(),
        )
    }
}

@PreviewLightDark
@Composable
private fun OrderDetailScreenEmptyPreview() {
    WooDesignSystemThemeWithBackground {
        OrderDetailScreen(
            state = previewOrderDetailUiState(OrderDetailScreenState.Empty),
            showNavigationIcon = true,
            isViewCustomerOrdersVisible = false,
            availablePhoneContactOptions = emptyList(),
            horizontalContentPadding = 0.dp,
            callbacks = previewScreenCallbacks(),
        )
    }
}

private fun previewOrderDetailUiState(screenState: OrderDetailScreenState) = OrderDetailUiState(
    toolbar = OrderDetailToolbarUiState(title = "Order #1234", isEditEnabled = true),
    screenState = screenState,
)

private fun previewContentState() = OrderDetailContentUiState(
    header = OrderDetailHeaderUiState(
        dateTimeSubtitle = "Dec 18, 2026 at 10:15",
        billingName = "Alexandria Montgomery",
        isPosOrder = false,
    ),
    orderStatus = OrderDetailStatusUiState(statusLabel = "Processing", statusKey = "processing"),
    isAiThankYouNoteVisible = false,
    products = previewProductsState(),
    customAmounts = listOf(OrderDetailCustomAmountUi(id = 1L, name = "Gift wrap", formattedTotal = "$3.00")),
    shippingLines = listOf(
        OrderDetailShippingLineUi(id = 1L, name = "Flat rate", methodName = "Flat rate", formattedTotal = "$5.00"),
    ),
    refundedItems = null,
    wooShippingShipments = emptyList(),
    legacyShippingLabels = emptyList(),
    otherAdditionalCheckoutFields = emptyList(),
    payment = previewPaymentState(),
    customer = previewCustomerState(),
    subscriptions = emptyList(),
    giftCards = emptyList(),
    shipmentTrackings = null,
    attribution = OrderDetailAttributionUiState(
        originLabel = "Google",
        sourceType = null,
        campaign = null,
        source = null,
        medium = null,
        deviceType = null,
        sessionPageViews = null,
    ),
    timeline = previewTimelineState(),
)

private fun previewProductsState() = OrderDetailProductsUiState(
    sectionTitle = "Products",
    items = listOf(
        OrderDetailProductRowUi.Simple(
            OrderDetailProductItemUi(
                itemId = 1L,
                productId = 15L,
                variationId = 0L,
                isVariation = false,
                name = "Cotton tote bag",
                formattedTotal = "$40.00",
                quantityAndPriceText = "2 x $20.00",
                skuText = "TOTE-01",
                attributesText = "",
                hasAddons = false,
                isZeroTotal = false,
                imageUrl = null,
            ),
        ),
    ),
    isMarkOrderCompleteVisible = true,
    isCreateShippingLabelVisible = true,
    isProductMenuVisible = true,
)

private fun previewTimelineState() = OrderDetailTimelineUiState(
    groups = listOf(
        OrderDetailTimelineGroupUi(
            dateHeader = "Dec 18, 2026",
            entries = listOf(
                OrderDetailTimelineEntryUi(
                    content = OrderDetailTimelineContentUi.Refund(text = "$5.00 refunded"),
                    caption = "10:20 AM",
                ),
                OrderDetailTimelineEntryUi(
                    content = OrderDetailTimelineContentUi.ShippingLabel(text = "Shipping label purchased"),
                    caption = "10:15 AM",
                ),
                OrderDetailTimelineEntryUi(
                    content = OrderDetailTimelineContentUi.Note(
                        type = OrderDetailNoteType.Customer,
                        html = "We added a gift card to your parcel. Thank you!",
                    ),
                    caption = "10:12 AM · Store Manager",
                ),
                OrderDetailTimelineEntryUi(
                    content = OrderDetailTimelineContentUi.Note(
                        type = OrderDetailNoteType.Private,
                        html = "Gift wrap with the <b>blue ribbon</b>.",
                    ),
                    caption = "10:11 AM · Store Manager",
                ),
            ),
        ),
        OrderDetailTimelineGroupUi(
            dateHeader = "Dec 17, 2026",
            entries = listOf(
                OrderDetailTimelineEntryUi(
                    content = OrderDetailTimelineContentUi.Note(
                        type = OrderDetailNoteType.System,
                        html = "Order status changed from Pending payment to Processing.",
                    ),
                    caption = "9:03 AM",
                ),
            ),
        ),
    ),
)

private fun previewPaymentState() = OrderDetailPaymentUiState(
    showCoreBreakdown = true,
    formattedProductsTotal = "$40.00",
    formattedShippingTotal = "$5.00",
    formattedTaxesTotal = "$0.00",
    formattedTotal = "$45.00",
    discount = null,
    formattedFeesTotal = null,
    giftCardSummary = null,
    paidSummary = OrderDetailPaidSummaryUi.OnHold(message = "Awaiting payment"),
    refundSection = null,
    isIssueRefundVisible = true,
    isCollectPaymentVisible = true,
    receiptButtonStatus = OrderDetailViewState.ReceiptButtonStatus.Hidden,
)

private fun previewCustomerState() = OrderDetailCustomerUiState(
    billingAddress = "12 Rue de Rivoli, 75001 Paris",
    shippingAddress = "45 Market Street, San Francisco",
    isVirtualOrder = false,
    shippingMethodTitle = "Flat rate",
    formattedCustomerNote = "Please leave the parcel with the concierge.",
    email = "alexandria@example.com",
    phone = "+1 555 010 2030",
    billingCheckoutFields = emptyList(),
    shippingCheckoutFields = emptyList(),
    hasCustomerId = true,
)

private fun previewScreenCallbacks() = OrderDetailScreenCallbacks(
    toolbar = OrderDetailToolbarCallbacks(
        onBackClicked = {},
        onPreviousOrderClicked = {},
        onNextOrderClicked = {},
        onEditClicked = {},
    ),
    onRefreshRequested = {},
    onEditOrderStatusClicked = {},
    onAiThankYouNoteClicked = {},
    productList = OrderDetailProductListCallbacks(
        onProductClicked = {},
        onViewAddonsClicked = {},
        onMarkOrderCompleteClicked = {},
        onCreateShippingLabelClicked = {},
        onShippingLabelNoticeClicked = {},
        onProductMenuCreateShippingLabelClicked = {},
    ),
    onCustomFieldsClicked = {},
    onViewRefundedProductsClicked = {},
    wooShipping = previewWooShippingCallbacks(),
    legacyShippingLabels = previewLegacyShippingCallbacks(),
    payment = OrderDetailPaymentCallbacks(
        onSeeReceiptClicked = {},
        onCollectPaymentClicked = {},
        onIssueRefundClicked = {},
        onPrintingInstructionsClicked = {},
    ),
    customer = OrderDetailCustomerCallbacks(
        onEditCustomerNoteClicked = {},
        onEditShippingAddressClicked = {},
        onEditBillingAddressClicked = {},
        onEmailClicked = {},
        onCallClicked = {},
        onMessageClicked = {},
        onWhatsAppClicked = {},
        onTelegramClicked = {},
        onBillingExpandedChanged = {},
        onViewCustomerOrdersClicked = {},
    ),
    shipmentTracking = previewShipmentTrackingCallbacks(),
    onAddOrderNoteClicked = {},
    onTrashOrderClicked = {},
)

private fun previewWooShippingCallbacks() = OrderDetailWooShippingCallbacks(
    onCreateShippingLabelClicked = {},
    onViewShippingLabelClicked = {},
    onRequestRefundClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
)

private fun previewLegacyShippingCallbacks() = OrderDetailLegacyShippingLabelsCallbacks(
    onProductClicked = {},
    onPrintShippingLabelClicked = {},
    onRefundShippingLabelClicked = {},
    onPrintCustomsFormClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
)

private fun previewShipmentTrackingCallbacks() = OrderDetailShipmentTrackingCallbacks(
    onAddTrackingClicked = {},
    onCopyTrackingNumber = {},
    onTrackShipment = {},
    onDeleteTrackingClicked = {},
)
