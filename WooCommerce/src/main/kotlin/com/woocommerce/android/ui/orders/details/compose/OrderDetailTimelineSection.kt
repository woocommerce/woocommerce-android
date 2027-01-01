package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooButtonSize
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineContentUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineEntryUi
import com.woocommerce.android.ui.orders.details.OrderDetailTimelineUiState
import com.woocommerce.android.ui.compose.designsystem.R as DesignSystemR

private val NOTE_LINK_SCHEMES = setOf("http", "https", "mailto", "tel")

@Composable
internal fun OrderDetailTimelineSection(
    state: OrderDetailTimelineUiState,
    onAddOrderNoteClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.ORDER_NOTES_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_timeline_header).uppercase(),
                titleTag = OrderDetailTestTags.ORDER_NOTES_TITLE,
                trailingIconButton = {
                    WooOutlinedButton(
                        text = stringResource(R.string.orderdetail_add_note),
                        onClick = onAddOrderNoteClicked,
                        size = WooButtonSize.Small,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = WooTheme.padding.padding7 - trailingIconButtonEndPadding)
                            .testTag(OrderDetailTestTags.ORDER_NOTES_ADD),
                    )
                },
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.ORDER_NOTES_LIST)) {
            state.groups.forEachIndexed { groupIndex, group ->
                Text(
                    text = group.dateHeader,
                    style = WooTheme.text.titleSmall.emphasized,
                    color = WooTheme.colors.surface.onVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WooTheme.padding.padding7)
                        .padding(
                            top = if (groupIndex == 0) WooTheme.spacing.space4 else WooTheme.spacing.space2,
                            bottom = WooTheme.spacing.space2,
                        )
                        .semantics { heading() },
                )
                group.entries.forEachIndexed { index, entry ->
                    TimelineEntry(
                        entry = entry,
                        isLast = groupIndex == state.groups.lastIndex && index == group.entries.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineEntry(
    entry: OrderDetailTimelineEntryUi,
    isLast: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(WooTheme.spacing.space5),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = WooTheme.padding.padding7),
    ) {
        TimelineMarker(content = entry.content, isLast = isLast)
        Column(
            verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space2),
            modifier = Modifier
                .weight(1f)
                .padding(
                    top = WooTheme.spacing.space2,
                    bottom = if (isLast) WooTheme.spacing.space7 else WooTheme.spacing.space4,
                ),
        ) {
            when (val content = entry.content) {
                is OrderDetailTimelineContentUi.Note -> NoteContent(content)
                is OrderDetailTimelineContentUi.Refund -> EntryText(AnnotatedString(content.text))
                is OrderDetailTimelineContentUi.ShippingLabel -> EntryText(AnnotatedString(content.text))
            }
            Text(
                text = entry.caption,
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
        }
    }
}

@Composable
private fun TimelineMarker(
    content: OrderDetailTimelineContentUi,
    isLast: Boolean,
) {
    val lineColor = WooTheme.colors.tintLayers.onSurface.opacity16
    val isSystemNote = (content as? OrderDetailTimelineContentUi.Note)?.type == OrderDetailNoteType.System

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space2),
    ) {
        Box(
            modifier = Modifier
                .size(width = WooTheme.stroke.regular, height = WooTheme.spacing.space2)
                .background(lineColor)
        )
        Icon(
            painter = painterResource(content.iconRes()),
            contentDescription = stringResource(R.string.orderdetail_note_system).takeIf { isSystemNote },
            tint = content.iconTint(),
            modifier = Modifier
                .size(WooTheme.iconSize.size24)
                .border(width = WooTheme.stroke.regular, color = lineColor, shape = CircleShape)
                .padding(5.dp),
        )
        if (!isLast) {
            Box(
                modifier = Modifier
                    .width(WooTheme.stroke.regular)
                    .weight(1f)
                    .background(lineColor)
            )
        }
    }
}

@Composable
private fun NoteContent(note: OrderDetailTimelineContentUi.Note) {
    val text = rememberParsedNoteHtml(note.html)
    when (note.type) {
        OrderDetailNoteType.System -> EntryText(text)
        OrderDetailNoteType.Customer -> NoteBox(
            label = stringResource(R.string.order_detail_timeline_sent_to_customer),
            labelBackground = WooTheme.colors.container.secondaryContainer,
            text = text,
        )
        OrderDetailNoteType.Private -> NoteBox(
            label = stringResource(R.string.order_detail_timeline_private_note),
            labelBackground = WooTheme.colors.surface.default,
            text = text,
        )
    }
}

@Composable
private fun NoteBox(
    label: String,
    labelBackground: Color,
    text: AnnotatedString,
) {
    val shape = RoundedCornerShape(WooTheme.radius.medium)
    val borderColor = WooTheme.colors.tintLayers.onSurface.opacity16

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(width = WooTheme.stroke.regular, color = borderColor, shape = shape)
    ) {
        Text(
            text = label,
            style = WooTheme.text.bodyMedium.emphasized,
            color = WooTheme.colors.surface.onDefault,
            modifier = Modifier
                .fillMaxWidth()
                .background(labelBackground)
                .padding(horizontal = WooTheme.padding.padding4, vertical = WooTheme.spacing.space2),
        )
        WooDivider()
        EntryText(
            text = text,
            modifier = Modifier.padding(horizontal = WooTheme.padding.padding4, vertical = WooTheme.spacing.space3),
        )
    }
}

@Composable
private fun EntryText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
) {
    SelectionContainer(modifier = modifier) {
        Text(
            text = text,
            style = WooTheme.text.bodyMedium.regular,
            color = WooTheme.colors.surface.onDefault,
        )
    }
}

@Composable
private fun rememberParsedNoteHtml(html: String): AnnotatedString {
    val linkColor = WooTheme.colors.primary
    return remember(html, linkColor) { parseNoteHtml(html, linkColor) }
}

private fun parseNoteHtml(html: String, linkColor: Color): AnnotatedString = try {
    val linkStyles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    // Notes can include text from plugins or customers, so only keep links that open a browser, email or dialer
    AnnotatedString.fromHtml(html, linkStyles = linkStyles).flatMapAnnotations { range ->
        val link = range.item as? LinkAnnotation.Url
        if (link == null || link.url.toUri().scheme in NOTE_LINK_SCHEMES) listOf(range) else emptyList()
    }
} catch (_: IllegalArgumentException) {
    // Compose rejects some HTML structures, such as overlapping paragraph styles; fall back to plain text
    AnnotatedString(HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString())
}

private fun OrderDetailTimelineContentUi.iconRes(): Int = when (this) {
    is OrderDetailTimelineContentUi.Note -> when (type) {
        OrderDetailNoteType.Customer -> DesignSystemR.drawable.woo_ds_ic_regular_envelope_24dp
        OrderDetailNoteType.System -> DesignSystemR.drawable.woo_ds_ic_regular_gear_24dp
        OrderDetailNoteType.Private -> R.drawable.ic_gridicons_not_visible
    }
    is OrderDetailTimelineContentUi.Refund -> R.drawable.ic_arrow_return
    is OrderDetailTimelineContentUi.ShippingLabel -> DesignSystemR.drawable.woo_ds_ic_regular_truck_24dp
}

@Composable
private fun OrderDetailTimelineContentUi.iconTint(): Color {
    // These two drawables are already translucent
    val isTranslucent = this is OrderDetailTimelineContentUi.Refund ||
        (this is OrderDetailTimelineContentUi.Note && type == OrderDetailNoteType.Private)
    return if (isTranslucent) WooTheme.colors.surface.onDefault else WooTheme.colors.surface.onVariant
}
