package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.ProductThumbnail
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooFilledButton
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.AngleDown
import com.woocommerce.android.ui.compose.designsystem.icons.AngleRight
import com.woocommerce.android.ui.compose.designsystem.icons.AngleUp
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailProductItemUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailProductsUiState

@Composable
internal fun OrderDetailProductListSection(
    state: OrderDetailProductsUiState,
    callbacks: OrderDetailProductListCallbacks,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.PRODUCT_LIST_CARD),
        header = {
            OrderDetailSectionHeader(
                title = state.sectionTitle,
                titleTag = OrderDetailTestTags.PRODUCT_LIST_TITLE,
                trailingIconButton = if (state.isProductMenuVisible) {
                    {
                        OrderDetailProductMenu(
                            onCreateShippingLabelClicked = callbacks.onProductMenuCreateShippingLabelClicked,
                        )
                    }
                } else {
                    null
                },
            )
        },
    ) {
        state.items.forEachIndexed { index, row ->
            val itemId = when (row) {
                is OrderDetailProductRowUi.Simple -> row.item.itemId
                is OrderDetailProductRowUi.Grouped -> row.parent.itemId
            }
            key(itemId) {
                if (index > 0) {
                    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
                }
                when (row) {
                    is OrderDetailProductRowUi.Simple -> OrderDetailSimpleProductRow(
                        item = row.item,
                        callbacks = callbacks,
                    )
                    is OrderDetailProductRowUi.Grouped -> OrderDetailGroupedProductRow(
                        row = row,
                        callbacks = callbacks,
                    )
                }
            }
        }
        if (state.isCreateShippingLabelVisible || state.isMarkOrderCompleteVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4),
                verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
            ) {
                if (state.isCreateShippingLabelVisible) {
                    WooFilledButton(
                        text = stringResource(R.string.orderdetail_shipping_label_create_shipping_label),
                        onClick = callbacks.onCreateShippingLabelClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OrderDetailTestTags.PRODUCT_LIST_CREATE_SHIPPING_LABEL),
                    )
                }
                if (state.isMarkOrderCompleteVisible) {
                    WooOutlinedButton(
                        text = stringResource(R.string.order_mark_complete),
                        onClick = callbacks.onMarkOrderCompleteClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OrderDetailTestTags.PRODUCT_LIST_MARK_ORDER_COMPLETE),
                    )
                }
            }
        }
        if (state.isCreateShippingLabelVisible) {
            OrderDetailInfoNoticeRow(
                text = stringResource(R.string.orderdetail_shipping_label_notice),
                onClick = callbacks.onShippingLabelNoticeClicked,
                modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_LIST_SHIPPING_LABELS_NOTICE),
            )
        }
    }
}

@Composable
private fun OrderDetailProductMenu(onCreateShippingLabelClicked: () -> Unit) {
    WooOverflowMenu(
        trigger = { onOpen ->
            WooIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = stringResource(R.string.more_options),
                onClick = onOpen,
                modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_LIST_MENU),
            )
        },
    ) { dismiss ->
        WooOverflowMenuItem(
            text = stringResource(R.string.orderdetail_products_recreate_shipping_label_menu),
            onClick = {
                dismiss()
                onCreateShippingLabelClicked()
            },
            modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_LIST_MENU_CREATE_LABEL),
        )
    }
}

@Composable
private fun OrderDetailSimpleProductRow(
    item: OrderDetailProductItemUi,
    callbacks: OrderDetailProductListCallbacks,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(OrderDetailTestTags.productRow(item.itemId)),
    ) {
        OrderDetailProductItemRow(
            item = item,
            onClick = { callbacks.onProductClicked(item) },
            modifier = Modifier.testTag(OrderDetailTestTags.productClickable(item.itemId)),
        )
        if (item.hasAddons) {
            OrderDetailAddonsRow(
                onClick = { callbacks.onViewAddonsClicked(item.itemId) },
            )
        }
    }
}

@Composable
internal fun OrderDetailProductItemRow(
    item: OrderDetailProductItemUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
            .then(modifier),
        verticalAlignment = Alignment.Top,
    ) {
        OrderDetailProductInfo(item = item, imageSize = PRODUCT_THUMBNAIL_SIZE)
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Text(
            text = item.formattedTotal,
            style = WooTheme.text.bodyLarge.emphasized,
            color = WooTheme.colors.surface.onDefault,
            textAlign = TextAlign.End,
            modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_TOTAL),
        )
    }
}

@Composable
private fun OrderDetailGroupedProductRow(
    row: OrderDetailProductRowUi.Grouped,
    callbacks: OrderDetailProductListCallbacks,
) {
    var isExpanded by rememberSaveable(row.parent.itemId) { mutableStateOf(true) }
    val toggleDescription = stringResource(R.string.order_creation_collapse_expand_product_card_content_description)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(OrderDetailTestTags.productRow(row.parent.itemId)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = { callbacks.onProductClicked(row.parent) })
                    .padding(
                        start = WooTheme.padding.padding7,
                        top = WooTheme.spacing.space4,
                        bottom = WooTheme.spacing.space4,
                    )
                    .testTag(OrderDetailTestTags.productClickable(row.parent.itemId)),
                verticalAlignment = Alignment.Top,
            ) {
                OrderDetailProductInfo(item = row.parent, imageSize = PRODUCT_THUMBNAIL_SIZE)
            }
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(OrderDetailTestTags.PRODUCT_GROUP_EXPAND)
                    .clickable(role = Role.Button, onClick = { isExpanded = !isExpanded })
                    .semantics {
                        if (isExpanded) {
                            collapse(action = {
                                isExpanded = false
                                true
                            })
                        } else {
                            expand(action = {
                                isExpanded = true
                                true
                            })
                        }
                    }
                    .padding(
                        start = WooTheme.spacing.space4,
                        end = WooTheme.padding.padding7,
                        top = WooTheme.spacing.space4,
                        bottom = WooTheme.spacing.space4,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = row.parent.formattedTotal,
                        style = WooTheme.text.bodyMedium.regular,
                        color = WooTheme.colors.surface.onVariantLowest,
                        modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_GROUP_ITEM_TOTAL),
                    )
                    Text(
                        text = row.formattedGroupTotal,
                        style = WooTheme.text.bodyLarge.emphasized,
                        color = WooTheme.colors.surface.onDefault,
                        modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_GROUP_TOTAL),
                    )
                }
                Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
                Icon(
                    imageVector = if (isExpanded) WooIcons.Regular.AngleUp else WooIcons.Regular.AngleDown,
                    contentDescription = toggleDescription,
                    tint = WooTheme.colors.surface.onVariant,
                    modifier = Modifier.size(WooTheme.iconSize.size18),
                )
            }
        }
        if (row.parent.hasAddons) {
            OrderDetailAddonsRow(
                onClick = { callbacks.onViewAddonsClicked(row.parent.itemId) },
            )
        }
        if (isExpanded) {
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            Column(
                modifier = Modifier.testTag(OrderDetailTestTags.productGroupChildren(row.parent.itemId)),
            ) {
                row.children.forEach { child ->
                    OrderDetailChildProductRow(
                        child = child,
                        onClick = { callbacks.onProductClicked(child) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderDetailChildProductRow(
    child: OrderDetailProductItemUi,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = WooTheme.padding.padding7 + CHILD_ROW_INSET,
                end = WooTheme.padding.padding7,
                top = WooTheme.spacing.space3,
                bottom = WooTheme.spacing.space3,
            )
            .testTag(OrderDetailTestTags.productChildRow(child.itemId)),
        verticalAlignment = Alignment.Top,
    ) {
        OrderDetailProductInfo(item = child, imageSize = CHILD_THUMBNAIL_SIZE)
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Text(
            text = child.formattedTotal,
            style = WooTheme.text.bodyMedium.regular,
            color = if (child.isZeroTotal) {
                WooTheme.colors.surface.onVariantLowest
            } else {
                WooTheme.colors.surface.onDefault
            },
            textAlign = TextAlign.End,
            modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_TOTAL),
        )
    }
}

@Composable
private fun RowScope.OrderDetailProductInfo(
    item: OrderDetailProductItemUi,
    imageSize: Dp,
) {
    ProductThumbnail(
        imageUrl = item.imageUrl.orEmpty(),
        imageSize = imageSize,
        contentDescription = stringResource(R.string.orderdetail_product_image_contentdesc),
    )
    Spacer(modifier = Modifier.width(WooTheme.spacing.space5))
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = item.name,
            style = WooTheme.text.bodyLarge.emphasized,
            color = WooTheme.colors.surface.onDefault,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_NAME),
        )
        if (item.attributesText.isNotEmpty()) {
            Text(
                text = item.attributesText,
                style = WooTheme.text.bodyMedium.regular,
                color = WooTheme.colors.surface.onVariant,
                modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_ATTRIBUTES),
            )
        }
        Text(
            text = item.quantityAndPriceText,
            style = WooTheme.text.bodyMedium.regular,
            color = WooTheme.colors.surface.onVariant,
            modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_QUANTITY_AND_PRICE),
        )
        item.skuText?.let { sku ->
            Text(
                text = sku,
                style = WooTheme.text.bodyMedium.regular,
                color = WooTheme.colors.surface.onVariant,
                modifier = Modifier.testTag(OrderDetailTestTags.PRODUCT_ITEM_SKU),
            )
        }
    }
}

@Composable
private fun OrderDetailAddonsRow(
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = WooTheme.padding.padding7 + PRODUCT_THUMBNAIL_SIZE + WooTheme.spacing.space5,
                end = WooTheme.padding.padding7,
            )
            .testTag(OrderDetailTestTags.PRODUCT_ITEM_ADDONS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.orderdetail_product_lineitem_view_addons_action),
            style = WooTheme.text.bodyMedium.emphasized,
            color = WooTheme.colors.surface.onDefault,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = WooIcons.Regular.AngleRight,
            contentDescription = null,
            tint = WooTheme.colors.surface.onVariant,
            modifier = Modifier.size(WooTheme.iconSize.size18),
        )
    }
}

private val PRODUCT_THUMBNAIL_SIZE = 48.dp
private val CHILD_THUMBNAIL_SIZE = 40.dp
private val CHILD_ROW_INSET = 40.dp
