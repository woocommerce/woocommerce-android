package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.ProductThumbnail
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooCell
import com.woocommerce.android.ui.compose.designsystem.component.WooCellTrailingAffordance
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooFilledButton
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooNoticeBanner
import com.woocommerce.android.ui.compose.designsystem.component.WooNoticeBannerTone
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailWooShippingShipmentUi

@Composable
internal fun OrderDetailWooShippingSection(
    shipments: List<OrderDetailWooShippingShipmentUi>,
    callbacks: OrderDetailWooShippingCallbacks,
    modifier: Modifier = Modifier,
) {
    if (shipments.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.WOO_SHIPPING_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.shipping_labels).uppercase(),
                titleTag = OrderDetailTestTags.WOO_SHIPPING_TITLE,
            )
        },
    ) {
        shipments.forEachIndexed { index, shipment ->
            if (index > 0) {
                WooDivider()
            }
            OrderDetailWooShippingShipmentItem(
                shipment = shipment,
                callbacks = callbacks,
            )
        }
    }
}

@Composable
private fun OrderDetailWooShippingShipmentItem(
    shipment: OrderDetailWooShippingShipmentUi,
    callbacks: OrderDetailWooShippingCallbacks,
) {
    Column(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.wooShippingShipment(shipment.localId))) {
        WooShippingHeaderRow(shipment = shipment, onRequestRefundClicked = callbacks.onRequestRefundClicked)
        if (shipment.refunded) {
            WooNoticeBanner(
                title = stringResource(R.string.orderdetail_shipping_label_refunded),
                tone = WooNoticeBannerTone.Info,
                modifier = Modifier
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
                    .testTag(OrderDetailTestTags.wooShippingRefundedBanner(shipment.localId)),
            )
        }
        if (shipment.items.isNotEmpty()) {
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            WooShippingItemsRow(shipment = shipment)
        }
        if (shipment.purchased) {
            WooShippingPurchasedFooter(shipment = shipment, callbacks = callbacks)
        } else {
            WooShippingUnpurchasedFooter(
                shipment = shipment,
                onCreateShippingLabelClicked = callbacks.onCreateShippingLabelClicked,
            )
        }
    }
}

@Composable
private fun WooShippingHeaderRow(
    shipment: OrderDetailWooShippingShipmentUi,
    onRequestRefundClicked: (labelId: Long) -> Unit,
) {
    val hasRefundMenu = shipment.purchased && shipment.labelId != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(
                start = WooTheme.padding.padding7,
                end = if (hasRefundMenu) trailingIconButtonEndPadding else WooTheme.padding.padding7,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WooTheme.spacing.space2),
        ) {
            Text(
                text = stringResource(
                    R.string.orderdetail_shipping_label_shipment_header,
                    "${shipment.position + 1}/${shipment.count}",
                ),
                style = WooTheme.text.bodyLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (shipment.purchased) {
                Icon(
                    painter = painterResource(R.drawable.ic_progress_circle_complete),
                    contentDescription = stringResource(R.string.purchased_shipment_content_description),
                    tint = WooTheme.colors.alert.green,
                    modifier = Modifier.size(WooTheme.iconSize.size16),
                )
            }
        }
        if (shipment.purchased) {
            shipment.labelId?.let { labelId ->
                WooOverflowMenu(
                    trigger = { onOpen ->
                        WooIconButton(
                            imageVector = WooIcons.Regular.Ellipsis,
                            contentDescription = stringResource(R.string.orderdetail_shipping_label_item_menu),
                            onClick = onOpen,
                            modifier = Modifier.testTag(OrderDetailTestTags.wooShippingRefundMenu(shipment.localId)),
                        )
                    },
                ) { dismiss ->
                    WooOverflowMenuItem(
                        text = stringResource(R.string.orderdetail_shipping_label_request_refund),
                        onClick = {
                            dismiss()
                            onRequestRefundClicked(labelId)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WooShippingItemsRow(shipment: OrderDetailWooShippingShipmentUi) {
    var isItemsDialogShown by rememberSaveable(shipment.localId) { mutableStateOf(false) }
    WooCell(
        title = shipment.itemsCountText,
        onClick = { isItemsDialogShown = true },
        trailingContent = { WooCellTrailingAffordance() },
        modifier = Modifier.testTag(OrderDetailTestTags.wooShippingItemsRow(shipment.localId)),
    )
    if (isItemsDialogShown) {
        WooShippingItemsDialog(
            title = shipment.itemsCountText,
            items = shipment.items,
            onDismiss = { isItemsDialogShown = false },
        )
    }
}

@Composable
private fun WooShippingItemsDialog(
    title: String,
    items: List<OrderDetailWooShippingItemUi>,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG),
            shape = RoundedCornerShape(WooTheme.radius.large),
            color = WooTheme.colors.surface.default,
        ) {
            Column(
                modifier = Modifier.padding(WooTheme.padding.padding7),
                verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
            ) {
                Text(
                    text = title,
                    style = WooTheme.text.titleMedium.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                    modifier = Modifier.semantics { heading() },
                )
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
                ) {
                    items.forEach { item ->
                        WooShippingDialogItemRow(item = item)
                    }
                }
                WooOutlinedButton(
                    text = stringResource(R.string.done),
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(OrderDetailTestTags.WOO_SHIPPING_ITEMS_DIALOG_DONE),
                )
            }
        }
    }
}

@Composable
private fun WooShippingDialogItemRow(item: OrderDetailWooShippingItemUi) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductThumbnail(
            imageUrl = item.imageUrl.orEmpty(),
            imageSize = DIALOG_THUMBNAIL_SIZE,
            contentDescription = stringResource(R.string.orderdetail_product_image_contentdesc),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Text(
            text = item.title,
            style = WooTheme.text.bodyLarge.emphasized,
            color = WooTheme.colors.surface.onDefault,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Text(
            text = item.quantity,
            style = WooTheme.text.bodyMedium.regular,
            color = WooTheme.colors.surface.onVariant,
        )
    }
}

@Composable
private fun WooShippingPurchasedFooter(
    shipment: OrderDetailWooShippingShipmentUi,
    callbacks: OrderDetailWooShippingCallbacks,
) {
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding7,
                end = if (shipment.trackingNumber.isNotEmpty()) {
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
                text = stringResource(R.string.order_shipment_tracking_number),
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
            SelectionContainer {
                Text(
                    text = shipment.trackingNumber,
                    style = WooTheme.text.bodyLarge.regular,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
        if (shipment.trackingNumber.isNotEmpty()) {
            OrderDetailTrackingOverflowMenu(
                trackingNumber = shipment.trackingNumber,
                trackingLink = shipment.trackingLink,
                contentDescription = stringResource(R.string.order_detail_shipment_tracking_button_contentdesc),
                onCopyTrackingNumber = callbacks.onCopyTrackingNumber,
                onTrackShipment = callbacks.onTrackShipment,
                modifier = Modifier.testTag(OrderDetailTestTags.wooShippingTrackingMenu(shipment.localId)),
            )
        }
    }
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    WooCell(
        title = stringResource(R.string.orderdetail_shipping_label_item_view_purchased_shipping_label),
        onClick = { callbacks.onViewShippingLabelClicked(shipment.localId) },
        trailingContent = { WooCellTrailingAffordance() },
        modifier = Modifier.testTag(OrderDetailTestTags.wooShippingViewLabel(shipment.localId)),
    )
}

@Composable
private fun WooShippingUnpurchasedFooter(
    shipment: OrderDetailWooShippingShipmentUi,
    onCreateShippingLabelClicked: (shipmentLocalId: String) -> Unit,
) {
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    WooFilledButton(
        text = stringResource(R.string.orderdetail_shipping_label_create_shipping_label),
        onClick = { onCreateShippingLabelClicked(shipment.localId) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
            .testTag(OrderDetailTestTags.wooShippingCreateLabel(shipment.localId)),
    )
}

private val DIALOG_THUMBNAIL_SIZE = 40.dp
