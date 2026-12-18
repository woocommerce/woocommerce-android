package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooBadge
import com.woocommerce.android.ui.compose.designsystem.component.WooBadgeDefaults
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.icons.CircleInfo
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import com.woocommerce.android.ui.orders.list.toOrderStatusBadgeContainerColorRes

@Composable
internal fun OrderDetailSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = WooTheme.colors.surface.bright,
    ) {
        Column { content() }
    }
}

@Composable
internal fun OrderDetailSectionHeader(
    title: String,
    titleTag: String,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = WooTheme.padding.padding7),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = WooTheme.text.titleMedium.emphasized,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier
                    .weight(1f)
                    .testTag(titleTag)
                    .semantics { heading() },
            )
            trailingContent()
        }
        WooDivider()
    }
}

@Composable
internal fun OrderDetailKeyValueRow(
    label: String,
    value: String,
    valueTag: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    emphasized: Boolean = false,
) {
    val textStyle = if (emphasized) WooTheme.text.bodyLarge.emphasized else WooTheme.text.bodyLarge.regular
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = label,
                style = textStyle,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
            Text(
                text = value,
                style = textStyle,
                color = WooTheme.colors.surface.onDefault,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .testTag(valueTag),
            )
        }
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
        }
    }
}

@Composable
internal fun OrderDetailInfoNoticeRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = WooIcons.Regular.CircleInfo,
            contentDescription = null,
            tint = WooTheme.colors.surface.onVariant,
            modifier = Modifier.size(WooTheme.iconSize.size18),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Text(
            text = text,
            style = WooTheme.text.bodySmall.regular,
            color = WooTheme.colors.surface.onVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun OrderDetailStatusBadge(
    status: OrderDetailStatusUiState,
    modifier: Modifier = Modifier,
) {
    WooBadge(
        text = status.statusLabel,
        colors = WooBadgeDefaults.colors(
            containerColor = colorResource(status.statusKey.toOrderStatusBadgeContainerColorRes()),
            contentColor = colorResource(R.color.tagView_text),
        ),
        modifier = modifier,
    )
}

@Composable
internal fun OrderDetailPosBadge(modifier: Modifier = Modifier) {
    WooBadge(
        text = stringResource(R.string.pos_badge),
        colors = WooBadgeDefaults.colors(
            containerColor = colorResource(R.color.tag_bg_pos),
            contentColor = colorResource(R.color.tag_text_pos),
        ),
        modifier = modifier.semantics(mergeDescendants = true) {},
    )
}
