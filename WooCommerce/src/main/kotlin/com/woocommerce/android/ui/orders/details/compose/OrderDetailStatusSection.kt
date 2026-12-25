package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.icons.Pen
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailHeaderUiState
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState

@Composable
internal fun OrderDetailStatusSection(
    header: OrderDetailHeaderUiState,
    status: OrderDetailStatusUiState?,
    onEditOrderStatusClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(modifier = modifier.testTag(OrderDetailTestTags.ORDER_STATUS_CARD)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space5),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = header.dateTimeSubtitle,
                    style = WooTheme.text.bodyMedium.regular,
                    color = WooTheme.colors.surface.onVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(OrderDetailTestTags.ORDER_STATUS_SUBTITLE),
                )
                if (header.isPosOrder) {
                    Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
                    OrderDetailPosBadge(modifier = Modifier.testTag(OrderDetailTestTags.ORDER_STATUS_POS_TAG))
                }
            }
            Spacer(modifier = Modifier.height(WooTheme.spacing.space4))
            Text(
                text = header.billingName,
                style = WooTheme.text.titleLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier
                    .testTag(OrderDetailTestTags.ORDER_STATUS_HEADER)
                    .semantics { heading() },
            )
            // No spacer here: the status row's 48dp touch target already leaves the same gap above the badge.
            if (status != null) {
                OrderDetailStatusRow(
                    status = status,
                    onClick = onEditOrderStatusClicked,
                )
            }
        }
    }
}

@Composable
private fun OrderDetailStatusRow(
    status: OrderDetailStatusUiState,
    onClick: () -> Unit,
) {
    val statusDescription = stringResource(R.string.orderstatus_contentDesc_withStatus, status.statusLabel)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(OrderDetailTestTags.ORDER_STATUS_CONTAINER)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.edit),
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            OrderDetailStatusBadge(
                status = status,
                modifier = Modifier
                    .testTag(OrderDetailTestTags.ORDER_STATUS_TAGS)
                    .clearAndSetSemantics {
                        text = AnnotatedString(status.statusLabel)
                        contentDescription = statusDescription
                    },
            )
        }
        Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
        Icon(
            imageVector = WooIcons.Regular.Pen,
            contentDescription = null,
            tint = WooTheme.colors.primary,
            modifier = Modifier.size(WooTheme.iconSize.size18),
        )
    }
}
