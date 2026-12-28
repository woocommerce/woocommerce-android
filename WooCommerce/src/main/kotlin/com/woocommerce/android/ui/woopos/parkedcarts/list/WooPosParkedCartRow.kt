package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCard
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosIconButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
internal fun WooPosParkedCartRow(
    row: WooPosParkedCartsState.Row,
    isEnabled: Boolean,
    isResuming: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WooPosCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WooPosCornerRadius.Medium.value),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = isEnabled,
                    onClickLabel = stringResource(R.string.woopos_parked_carts_row_resume),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(
                    start = WooPosSpacing.Medium.value,
                    top = WooPosSpacing.Medium.value,
                    bottom = WooPosSpacing.Medium.value,
                    end = WooPosSpacing.Small.value,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            ) {
                // The same size as a cart item image, so a saved cart reads like the cart it restores.
                WooPosParkedCartImageGrid(
                    imageUrls = row.imageUrls,
                    modifier = Modifier.size(WooPosComponentSize.Medium.value),
                )
                ParkedCartDetails(row = row, modifier = Modifier.weight(1f))
            }
            TrailingAction(isEnabled = isEnabled, isResuming = isResuming, onDelete = onDelete)
        }
    }
}

@Composable
private fun ParkedCartDetails(
    row: WooPosParkedCartsState.Row,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
            WooPosText(
                text = row.title,
                style = WooPosTypography.BodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            WooPosText(
                text = row.total,
                style = WooPosTypography.BodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
        row.itemNames?.let { itemNames ->
            Spacer(modifier = Modifier.height(WooPosSpacing.XSmall.value))
            WooPosText(
                text = itemNames,
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(WooPosSpacing.XSmall.value))
        WooPosText(
            text = row.countAndAge,
            style = WooPosTypography.BodyMedium,
            color = WooPosTheme.colors.onSurfaceVariantHighest,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The button is larger than its icon, so the icon keeps its place and the tap area grows around it.
@Composable
private fun TrailingAction(isEnabled: Boolean, isResuming: Boolean, onDelete: () -> Unit) {
    val size = WooPosIconSize.Medium.value + WooPosSpacing.Small.value * 2
    if (isResuming) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            WooPosCircularLoadingIndicator(size = WooPosIconSize.Medium.value)
        }
    } else {
        WooPosIconButton(
            icon = ImageVector.vectorResource(R.drawable.ic_delete_24dp),
            contentDescription = stringResource(R.string.woopos_parked_carts_list_delete),
            enabled = isEnabled,
            onClick = onDelete,
            modifier = Modifier.size(size),
        )
    }
}

@WooPosPreview
@Composable
fun WooPosParkedCartRowPreview() {
    WooPosTheme {
        Column(verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
            WooPosParkedCartRow(
                row = WooPosParkedCartsState.Row(
                    id = 1L,
                    title = "Sam, blue jacket and a much longer name that wraps onto a second line",
                    total = "$1,224.00",
                    itemNames = "Denim jacket, Scarf +3 more",
                    countAndAge = "5 items · 25 min. ago",
                    imageUrls = listOf(null, null, null),
                ),
                isEnabled = true,
                isResuming = false,
                onClick = {},
                onDelete = {},
            )
            WooPosParkedCartRow(
                row = WooPosParkedCartsState.Row(
                    id = 2L,
                    title = "Apples, Jam",
                    total = "$12.50",
                    itemNames = null,
                    countAndAge = "2 items · 1 hr. ago",
                ),
                isEnabled = false,
                isResuming = true,
                onClick = {},
                onDelete = {},
            )
        }
    }
}
