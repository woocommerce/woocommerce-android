package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooCell
import com.woocommerce.android.ui.compose.designsystem.component.WooCellTrailingAffordance
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.icons.Truck
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailRefundsCardUiState

@Composable
internal fun OrderDetailRefundsCard(
    state: OrderDetailRefundsCardUiState,
    onViewRefundedProductsClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.REFUNDS_CARD),
        header = {
            OrderDetailSectionHeader(
                title = state.title,
                titleTag = OrderDetailTestTags.REFUNDS_TITLE,
            )
        },
    ) {
        state.refundedProductsText?.let { refundedProductsText ->
            WooCell(
                title = refundedProductsText,
                onClick = onViewRefundedProductsClicked,
                trailingContent = { WooCellTrailingAffordance() },
                modifier = Modifier.testTag(OrderDetailTestTags.REFUNDS_COUNT),
            )
        }
        state.refundedShippingLines.forEachIndexed { index, line ->
            if (index > 0 || state.refundedProductsText != null) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4)
                    .testTag(OrderDetailTestTags.refundedShippingRow(index))
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = WooIcons.Regular.Truck,
                    contentDescription = null,
                    tint = WooTheme.colors.surface.onVariant,
                )
                Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
                Text(
                    text = line.methodTitle,
                    style = WooTheme.text.bodyLarge.regular,
                    color = WooTheme.colors.surface.onDefault,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
                Text(
                    text = line.formattedAmount,
                    style = WooTheme.text.bodyLarge.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
