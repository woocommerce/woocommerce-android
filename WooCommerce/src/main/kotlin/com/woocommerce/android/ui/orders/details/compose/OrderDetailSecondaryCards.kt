package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.woocommerce.android.R
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooBadge
import com.woocommerce.android.ui.compose.designsystem.component.WooBadgeDefaults
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.orders.details.OrderDetailAttributionUiState
import com.woocommerce.android.ui.orders.details.OrderDetailCustomAmountUi
import com.woocommerce.android.ui.orders.details.OrderDetailGiftCardUi
import com.woocommerce.android.ui.orders.details.OrderDetailShippingLineUi
import com.woocommerce.android.ui.orders.details.OrderDetailSubscriptionUi

@Composable
internal fun OrderDetailCustomAmountsSection(
    items: List<OrderDetailCustomAmountUi>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.CUSTOM_AMOUNTS_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_custom_amounts_header),
                titleTag = OrderDetailTestTags.CUSTOM_AMOUNTS_TITLE,
            )
        },
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                    .semantics(mergeDescendants = true) {}
                    .testTag(OrderDetailTestTags.customAmountRow(item.id)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .border(
                            width = WooTheme.stroke.regular,
                            color = WooTheme.colors.outlineVariant,
                            shape = RoundedCornerShape(WooTheme.radius.small),
                        )
                        .padding(WooTheme.spacing.space2),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_custom_amount),
                        contentDescription = null,
                        tint = WooTheme.colors.surface.onVariant,
                        modifier = Modifier.size(WooTheme.iconSize.size24),
                    )
                }
                Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = WooTheme.text.bodyLarge.regular,
                        color = WooTheme.colors.surface.onDefault,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.custom_amounts),
                        style = WooTheme.text.bodyMedium.regular,
                        color = WooTheme.colors.surface.onVariant,
                    )
                }
                Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
                Text(
                    text = item.formattedTotal,
                    style = WooTheme.text.bodyLarge.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
    }
}

@Composable
internal fun OrderDetailShippingLinesSection(
    items: List<OrderDetailShippingLineUi>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.SHIPPING_LINES_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_shipping_header),
                titleTag = OrderDetailTestTags.SHIPPING_LINES_TITLE,
            )
        },
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                    .semantics(mergeDescendants = true) {}
                    .testTag(OrderDetailTestTags.shippingLineRow(item.id)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = WooTheme.text.bodyLarge.regular,
                        color = WooTheme.colors.surface.onDefault,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    item.methodName?.let { methodName ->
                        Text(
                            text = methodName,
                            style = WooTheme.text.bodyMedium.regular,
                            color = WooTheme.colors.surface.onVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
                Text(
                    text = item.formattedTotal,
                    style = WooTheme.text.bodyLarge.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
    }
}

@Composable
internal fun OrderDetailSubscriptionsSection(
    items: List<OrderDetailSubscriptionUi>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.SUBSCRIPTIONS_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_subscription).uppercase(),
                titleTag = OrderDetailTestTags.SUBSCRIPTIONS_TITLE,
            )
        },
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            OrderDetailSubscriptionRow(item = item)
        }
    }
}

@Composable
private fun OrderDetailSubscriptionRow(item: OrderDetailSubscriptionUi) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
            .semantics(mergeDescendants = true) {}
            .testTag(OrderDetailTestTags.subscriptionRow(item.id)),
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space2),
    ) {
        Text(
            text = item.formattedStartDate + item.formattedEndDate.orEmpty(),
            style = WooTheme.text.bodySmall.regular,
            color = WooTheme.colors.surface.onVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.title,
                style = WooTheme.text.bodyLarge.regular,
                color = WooTheme.colors.surface.onDefault,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
            Text(
                text = item.formattedTotalWithPeriod,
                style = WooTheme.text.bodyLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
                textAlign = TextAlign.End,
            )
        }
        OrderDetailSubscriptionStatusBadge(status = item.status)
    }
}

@Composable
private fun OrderDetailSubscriptionStatusBadge(status: Subscription.Status) {
    val (text, containerColorRes) = when (status) {
        Subscription.Status.Active -> stringResource(R.string.subscription_status_active) to R.color.tag_bg_processing
        Subscription.Status.Expired -> stringResource(R.string.subscription_status_expired) to R.color.tag_bg_failed
        Subscription.Status.OnHold -> stringResource(R.string.subscription_status_on_hold) to R.color.tag_bg_on_hold
        Subscription.Status.Cancelled -> stringResource(R.string.subscription_status_cancelled) to R.color.tagView_bg
        Subscription.Status.PendingCancellation ->
            stringResource(R.string.subscription_status_pending_cancellation) to R.color.tagView_bg
        is Subscription.Status.Custom -> status.value to R.color.tagView_bg
    }
    WooBadge(
        text = text,
        colors = WooBadgeDefaults.colors(
            containerColor = colorResource(containerColorRes),
            contentColor = colorResource(R.color.tagView_text),
        ),
    )
}

@Composable
internal fun OrderDetailGiftCardsSection(
    items: List<OrderDetailGiftCardUi>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.GIFT_CARDS_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_gift_card).uppercase(),
                titleTag = OrderDetailTestTags.GIFT_CARDS_TITLE,
            )
        },
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                    .semantics(mergeDescendants = true) {}
                    .testTag(OrderDetailTestTags.giftCardRow(item.code)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.code,
                    style = WooTheme.text.bodyLarge.regular,
                    color = WooTheme.colors.surface.onDefault,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
                Text(
                    text = item.formattedUsedAmount,
                    style = WooTheme.text.bodyLarge.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
    }
}

@Composable
internal fun OrderDetailAttributionSection(
    state: OrderDetailAttributionUiState,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.ATTRIBUTION_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_attribution_header).uppercase(),
                titleTag = OrderDetailTestTags.ATTRIBUTION_TITLE,
            )
        },
    ) {
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_origin),
            value = state.originLabel,
            valueTag = OrderDetailTestTags.ATTRIBUTION_ORIGIN,
            valueColor = WooTheme.colors.surface.onVariant,
        )
        if (state.hasAdditionalDetails) {
            var isDetailsExpanded by rememberSaveable { mutableStateOf(false) }
            AnimatedVisibility(
                visible = isDetailsExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column { OrderDetailAttributionDetailRows(state = state) }
            }
            WooDivider()
            OrderDetailExpandToggleRow(
                label = stringResource(if (isDetailsExpanded) R.string.hide_details else R.string.show_details),
                isExpanded = isDetailsExpanded,
                onToggle = { isDetailsExpanded = !isDetailsExpanded },
                modifier = Modifier.testTag(OrderDetailTestTags.ATTRIBUTION_TOGGLE),
            )
        }
    }
}

@Composable
private fun OrderDetailAttributionDetailRows(state: OrderDetailAttributionUiState) {
    val valueColor = WooTheme.colors.surface.onVariant
    state.sourceType?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_source_type),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_SOURCE_TYPE,
            valueColor = valueColor,
        )
    }
    state.campaign?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_campaign),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_CAMPAIGN,
            valueColor = valueColor,
        )
    }
    state.source?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_source),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_SOURCE,
            valueColor = valueColor,
        )
    }
    state.medium?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_medium),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_MEDIUM,
            valueColor = valueColor,
        )
    }
    state.deviceType?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_device_type),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_DEVICE_TYPE,
            valueColor = valueColor,
        )
    }
    state.sessionPageViews?.let { value ->
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_detail_attribution_session_page_views),
            value = value,
            valueTag = OrderDetailTestTags.ATTRIBUTION_PAGE_VIEWS,
            valueColor = valueColor,
        )
    }
}
