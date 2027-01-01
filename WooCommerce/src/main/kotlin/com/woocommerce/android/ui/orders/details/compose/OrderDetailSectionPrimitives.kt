package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooBadge
import com.woocommerce.android.ui.compose.designsystem.component.WooBadgeDefaults
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.icons.AngleDown
import com.woocommerce.android.ui.compose.designsystem.icons.AngleUp
import com.woocommerce.android.ui.compose.designsystem.icons.CircleInfo
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailStatusUiState
import com.woocommerce.android.ui.orders.list.toOrderStatusBadgeContainerColorRes

@Composable
internal fun OrderDetailSectionCard(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        header()
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = WooTheme.colors.surface.bright,
        ) {
            Column { content() }
        }
    }
}

@Composable
internal fun OrderDetailSectionHeader(
    title: String,
    titleTag: String,
    modifier: Modifier = Modifier,
    trailingIconButton: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(WooTheme.colors.surface.default)
            .heightIn(min = 48.dp)
            .padding(
                start = WooTheme.padding.padding7,
                end = if (trailingIconButton != null) {
                    trailingIconButtonEndPadding
                } else {
                    WooTheme.padding.padding7
                },
                top = WooTheme.spacing.space2,
                bottom = WooTheme.spacing.space2,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = WooTheme.text.titleMedium.emphasized,
            color = WooTheme.colors.background.onSectionVariant,
            modifier = Modifier
                .weight(1f)
                .testTag(titleTag)
                .semantics { heading() },
        )
        trailingIconButton?.invoke(this)
    }
}

@Composable
internal fun OrderDetailKeyValueRow(
    label: String,
    value: String,
    valueTag: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    textStyle: TextStyle = WooTheme.text.bodyLarge.regular,
    valueColor: Color = WooTheme.colors.surface.onDefault,
    verticalPadding: Dp = WooTheme.spacing.space3,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = verticalPadding)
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
                color = valueColor,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .testTag(valueTag)
                    .wrapContentWidth(Alignment.End),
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
internal fun OrderDetailLabelValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelTag: String? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space2),
    ) {
        Text(
            text = label,
            style = WooTheme.text.bodyLarge.emphasized,
            color = WooTheme.colors.surface.onDefault,
            modifier = if (labelTag != null) Modifier.testTag(labelTag) else Modifier,
        )
        SelectionContainer {
            Text(
                text = value,
                style = WooTheme.text.bodyMedium.regular,
                color = WooTheme.colors.surface.onVariant,
                maxLines = maxLines,
                overflow = if (maxLines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
    }
}

@Composable
internal fun OrderDetailExpandToggleRow(
    label: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                if (isExpanded) {
                    collapse(action = {
                        onToggle()
                        true
                    })
                } else {
                    expand(action = {
                        onToggle()
                        true
                    })
                }
            }
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = WooTheme.text.labelLarge.emphasized,
            color = WooTheme.colors.container.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (isExpanded) WooIcons.Regular.AngleUp else WooIcons.Regular.AngleDown,
            contentDescription = null,
            tint = WooTheme.colors.container.onSecondaryContainer,
            modifier = Modifier.size(WooTheme.iconSize.size18),
        )
    }
}

@Composable
internal fun OrderDetailTrackingOverflowMenu(
    trackingNumber: String,
    trackingLink: String,
    contentDescription: String,
    onCopyTrackingNumber: (String) -> Unit,
    onTrackShipment: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    WooOverflowMenu(
        trigger = { onOpen ->
            WooIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = contentDescription,
                onClick = onOpen,
                modifier = modifier,
            )
        },
    ) { dismiss ->
        WooOverflowMenuItem(
            text = stringResource(R.string.orderdetail_copy_tracking_number),
            onClick = {
                dismiss()
                onCopyTrackingNumber(trackingNumber)
            },
        )
        if (trackingLink.isNotEmpty()) {
            WooOverflowMenuItem(
                text = stringResource(R.string.orderdetail_track_shipment),
                onClick = {
                    dismiss()
                    onTrackShipment(trackingLink)
                },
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

// A 48dp WooIconButton centers a 24dp glyph, so a 12dp end padding puts the glyph on the padding7 keyline
// shared by the pens, chevrons and amounts in the rows around it.
internal val trailingIconButtonEndPadding: Dp
    @Composable
    @ReadOnlyComposable
    get() = WooTheme.padding.padding4
