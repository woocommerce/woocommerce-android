package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailShipmentTrackingUiState

@Composable
internal fun OrderDetailShipmentTrackingSection(
    state: OrderDetailShipmentTrackingUiState,
    callbacks: OrderDetailShipmentTrackingCallbacks,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.SHIPMENT_TRACKING_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_shipment_tracking).uppercase(),
                titleTag = OrderDetailTestTags.SHIPMENT_TRACKING_TITLE,
            )
        },
    ) {
        state.items.forEachIndexed { index, item ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            OrderDetailShipmentTrackingRow(item = item, callbacks = callbacks)
        }
        if (state.items.isNotEmpty()) {
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
        }
        WooOutlinedButton(
            text = stringResource(R.string.order_shipment_tracking_add_button),
            onClick = callbacks.onAddTrackingClicked,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                .testTag(OrderDetailTestTags.SHIPMENT_TRACKING_ADD),
        )
    }
}

@Composable
private fun OrderDetailShipmentTrackingRow(
    item: OrderDetailShipmentTrackingItemUi,
    callbacks: OrderDetailShipmentTrackingCallbacks,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = { isMenuExpanded = true })
            .padding(
                start = WooTheme.padding.padding7,
                end = trailingIconButtonEndPadding,
                top = WooTheme.spacing.space3,
                bottom = WooTheme.spacing.space3,
            )
            .testTag(OrderDetailTestTags.shipmentTrackingRow(item.remoteTrackingId)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.provider,
                style = WooTheme.text.bodyMedium.regular,
                color = WooTheme.colors.surface.onVariant,
            )
            Text(
                text = item.trackingNumber,
                style = WooTheme.text.bodyLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
            )
            if (item.formattedDateShipped.isNotEmpty()) {
                Text(
                    text = item.formattedDateShipped,
                    style = WooTheme.text.bodyMedium.regular,
                    color = WooTheme.colors.surface.onVariant,
                )
            }
        }
        OrderDetailShipmentTrackingMenu(
            item = item,
            isExpanded = isMenuExpanded,
            onExpandedChange = { isMenuExpanded = it },
            callbacks = callbacks,
        )
    }
}

@Composable
private fun OrderDetailShipmentTrackingMenu(
    item: OrderDetailShipmentTrackingItemUi,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    callbacks: OrderDetailShipmentTrackingCallbacks,
) {
    WooOverflowMenu(
        isExpanded = isExpanded,
        onExpandedChange = onExpandedChange,
        trigger = { onOpen ->
            WooIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = stringResource(R.string.order_detail_shipment_tracking_button_contentdesc),
                onClick = onOpen,
                modifier = Modifier.testTag(OrderDetailTestTags.shipmentTrackingMenu(item.remoteTrackingId)),
            )
        },
    ) { dismiss ->
        WooOverflowMenuItem(
            text = stringResource(R.string.orderdetail_copy_tracking_number),
            onClick = {
                dismiss()
                callbacks.onCopyTrackingNumber(item.trackingNumber)
            },
        )
        if (item.trackingLink.isNotEmpty()) {
            WooOverflowMenuItem(
                text = stringResource(R.string.orderdetail_track_shipment),
                onClick = {
                    dismiss()
                    callbacks.onTrackShipment(item.trackingLink)
                },
            )
        }
        WooOverflowMenuItem(
            text = stringResource(R.string.orderdetail_delete_tracking),
            onClick = {
                dismiss()
                callbacks.onDeleteTrackingClicked(item.trackingNumber)
            },
            isDestructive = true,
        )
    }
}
