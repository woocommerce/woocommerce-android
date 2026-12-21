package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelTrackingUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLabelUi

@Composable
internal fun OrderDetailLegacyShippingLabelsSection(
    labels: List<OrderDetailShippingLabelUi>,
    callbacks: OrderDetailLegacyShippingLabelsCallbacks,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth().testTag(OrderDetailTestTags.LEGACY_SHIPPING_LABELS_SECTION),
    ) {
        labels.forEach { label ->
            when (label) {
                is OrderDetailShippingLabelUi.UnpackagedProducts -> OrderDetailUnpackagedProductsCard(
                    label = label,
                    onProductClicked = callbacks.onProductClicked,
                )
                is OrderDetailShippingLabelUi.PurchasedLabel -> OrderDetailPurchasedLabelCard(
                    label = label,
                    callbacks = callbacks,
                )
            }
        }
    }
}

@Composable
private fun OrderDetailUnpackagedProductsCard(
    label: OrderDetailShippingLabelUi.UnpackagedProducts,
    onProductClicked: (OrderDetailProductItemUi) -> Unit,
) {
    OrderDetailSectionCard(
        modifier = Modifier.testTag(OrderDetailTestTags.LEGACY_UNPACKAGED_CARD),
        header = {
            OrderDetailSectionHeader(
                title = label.headerTitle,
                titleTag = OrderDetailTestTags.LEGACY_UNPACKAGED_TITLE,
            )
        },
    ) {
        label.products.forEachIndexed { index, product ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            OrderDetailProductItemRow(
                item = product,
                onClick = { onProductClicked(product) },
                modifier = Modifier.testTag(OrderDetailTestTags.unpackagedProductRow(product.itemId)),
            )
        }
    }
}

@Composable
private fun OrderDetailPurchasedLabelCard(
    label: OrderDetailShippingLabelUi.PurchasedLabel,
    callbacks: OrderDetailLegacyShippingLabelsCallbacks,
) {
    var isItemsExpanded by rememberSaveable(label.labelId) { mutableStateOf(false) }
    var isDetailsExpanded by rememberSaveable(label.labelId) { mutableStateOf(false) }
    val trackingState = label.trackingState
    OrderDetailSectionCard(
        modifier = Modifier.testTag(OrderDetailTestTags.legacyShippingLabelCard(label.labelId)),
        header = {
            OrderDetailSectionHeader(
                title = label.packageTitle,
                titleTag = OrderDetailTestTags.legacyShippingLabelTitle(label.labelId),
                trailingIconButton = if (trackingState is OrderDetailShippingLabelTrackingUi.Active) {
                    { LegacyShippingLabelMenu(label = label, callbacks = callbacks) }
                } else {
                    null
                },
            )
        },
    ) {
        OrderDetailExpandToggleRow(
            label = label.itemsCountText,
            isExpanded = isItemsExpanded,
            onToggle = { isItemsExpanded = !isItemsExpanded },
            modifier = Modifier.testTag(OrderDetailTestTags.legacyShippingLabelItemsToggle(label.labelId)),
        )
        if (isItemsExpanded) {
            label.products.forEach { product ->
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
                OrderDetailProductItemRow(
                    item = product,
                    onClick = { callbacks.onProductClicked(product) },
                    modifier = Modifier.testTag(
                        OrderDetailTestTags.legacyShippingLabelProductRow(label.labelId, product.itemId),
                    ),
                )
            }
        }
        when (trackingState) {
            is OrderDetailShippingLabelTrackingUi.Active -> LegacyShippingLabelActiveBody(
                label = label,
                trackingState = trackingState,
                callbacks = callbacks,
            )
            is OrderDetailShippingLabelTrackingUi.Refunded -> LegacyShippingLabelRefundedBody(
                trackingState = trackingState,
            )
        }
        if (isDetailsExpanded) {
            LegacyShippingLabelDetailsPanel(label = label)
        }
        WooDivider()
        OrderDetailExpandToggleRow(
            label = stringResource(
                if (isDetailsExpanded) {
                    R.string.orderdetail_shipping_label_item_hide_shipping
                } else {
                    R.string.orderdetail_shipping_label_item_show_shipping
                },
            ),
            isExpanded = isDetailsExpanded,
            onToggle = { isDetailsExpanded = !isDetailsExpanded },
            modifier = Modifier.testTag(OrderDetailTestTags.legacyShippingLabelDetailsToggle(label.labelId)),
        )
    }
}

@Composable
private fun LegacyShippingLabelMenu(
    label: OrderDetailShippingLabelUi.PurchasedLabel,
    callbacks: OrderDetailLegacyShippingLabelsCallbacks,
) {
    WooOverflowMenu(
        trigger = { onOpen ->
            WooIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = stringResource(R.string.orderdetail_shipping_label_item_menu),
                onClick = onOpen,
                modifier = Modifier.testTag(OrderDetailTestTags.legacyShippingLabelMenu(label.labelId)),
            )
        },
    ) { dismiss ->
        WooOverflowMenuItem(
            text = stringResource(R.string.orderdetail_shipping_label_request_refund),
            onClick = {
                dismiss()
                callbacks.onRefundShippingLabelClicked(label.labelId)
            },
        )
        if (label.hasCommercialInvoice) {
            WooOverflowMenuItem(
                text = stringResource(R.string.orderdetail_shipping_label_print_customs_form),
                onClick = {
                    dismiss()
                    callbacks.onPrintCustomsFormClicked(label.labelId)
                },
            )
        }
    }
}

@Composable
private fun LegacyShippingLabelActiveBody(
    label: OrderDetailShippingLabelUi.PurchasedLabel,
    trackingState: OrderDetailShippingLabelTrackingUi.Active,
    callbacks: OrderDetailLegacyShippingLabelsCallbacks,
) {
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    WooOutlinedButton(
        text = stringResource(R.string.orderdetail_shipping_label_print),
        onClick = { callbacks.onPrintShippingLabelClicked(label.labelId) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
            .testTag(OrderDetailTestTags.legacyShippingLabelPrintButton(label.labelId)),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = if (trackingState.trackingNumber.isNotEmpty()) {
                    trailingIconButtonEndPadding
                } else {
                    WooTheme.padding.padding7
                },
                top = WooTheme.spacing.space3,
                bottom = WooTheme.spacing.space3,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_gridicons_location),
            contentDescription = null,
            tint = WooTheme.colors.primary,
            modifier = Modifier.size(WooTheme.iconSize.size24),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.order_shipment_tracking_number_label),
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
            SelectionContainer {
                Text(
                    text = trackingState.trackingNumber,
                    style = WooTheme.text.bodyLarge.regular,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
        if (trackingState.trackingNumber.isNotEmpty()) {
            OrderDetailTrackingOverflowMenu(
                trackingNumber = trackingState.trackingNumber,
                trackingLink = trackingState.trackingLink,
                contentDescription = stringResource(R.string.order_detail_shipment_tracking_button_contentdesc),
                onCopyTrackingNumber = callbacks.onCopyTrackingNumber,
                onTrackShipment = callbacks.onTrackShipment,
                modifier = Modifier.testTag(OrderDetailTestTags.legacyShippingLabelTrackingMenu(label.labelId)),
            )
        }
    }
}

@Composable
private fun LegacyShippingLabelRefundedBody(
    trackingState: OrderDetailShippingLabelTrackingUi.Refunded,
) {
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_gridicons_location),
            contentDescription = null,
            tint = WooTheme.colors.primary,
            modifier = Modifier.size(WooTheme.iconSize.size24),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = trackingState.title,
                style = WooTheme.text.bodyLarge.regular,
                color = WooTheme.colors.surface.onDefault,
            )
            Text(
                text = trackingState.subtitle,
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
        }
    }
}

@Composable
private fun LegacyShippingLabelDetailsPanel(label: OrderDetailShippingLabelUi.PurchasedLabel) {
    val details = buildList {
        label.originAddress?.let { add(stringResource(R.string.orderdetail_shipping_label_item_shipfrom) to it) }
        label.destinationAddress?.let { add(stringResource(R.string.orderdetail_shipping_label_item_shipto) to it) }
        add(stringResource(R.string.orderdetail_shipping_label_item_package_info) to label.packageName)
        add(stringResource(R.string.orderdetail_shipping_label_item_carrier) to label.carrierInfo)
        add(
            stringResource(R.string.orderdetail_shipping_label_item_payment) to
                stringResource(R.string.orderdetail_shipping_label_item_payment_type),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(OrderDetailTestTags.legacyShippingLabelDetailsPanel(label.labelId)),
    ) {
        details.forEach { (title, value) ->
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            LegacyShippingLabelDetailRow(title = title, value = value)
        }
    }
}

@Composable
private fun LegacyShippingLabelDetailRow(
    title: String,
    value: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = title,
            style = WooTheme.text.bodySmall.regular,
            color = WooTheme.colors.surface.onVariant,
        )
        Text(
            text = value,
            style = WooTheme.text.bodyLarge.regular,
            color = WooTheme.colors.surface.onDefault,
        )
    }
}
