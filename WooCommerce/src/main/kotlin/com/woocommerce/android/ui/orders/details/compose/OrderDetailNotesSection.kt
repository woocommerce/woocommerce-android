package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooCell
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.icons.Plus
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailNoteType
import com.woocommerce.android.ui.orders.details.OrderDetailNoteUi
import com.woocommerce.android.ui.orders.details.OrderDetailNotesUiState

private val NOTE_LINK_SCHEMES = setOf("http", "https", "mailto", "tel")

@Composable
internal fun OrderDetailNotesSection(
    state: OrderDetailNotesUiState,
    onAddOrderNoteClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.ORDER_NOTES_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.orderdetail_order_notes_uppercase),
                titleTag = OrderDetailTestTags.ORDER_NOTES_TITLE,
            )
        },
    ) {
        WooCell(
            title = stringResource(R.string.orderdetail_add_note),
            leadingContent = {
                Icon(
                    imageVector = WooIcons.Regular.Plus,
                    contentDescription = null,
                    tint = WooTheme.colors.primary,
                )
            },
            onClick = onAddOrderNoteClicked,
            modifier = Modifier.testTag(OrderDetailTestTags.ORDER_NOTES_ADD),
        )
        Column(modifier = Modifier.fillMaxWidth().testTag(OrderDetailTestTags.ORDER_NOTES_LIST)) {
            state.groups.forEach { group ->
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
                Text(
                    text = group.dateHeader,
                    style = WooTheme.text.titleSmall.emphasized,
                    color = WooTheme.colors.surface.onDefault,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
                        .semantics { heading() },
                )
                group.notes.forEach { note ->
                    OrderDetailNoteRow(note = note)
                }
            }
        }
    }
}

@Composable
private fun OrderDetailNoteRow(note: OrderDetailNoteUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
            .testTag(OrderDetailTestTags.orderNoteRow(note.id)),
        verticalAlignment = Alignment.Top,
    ) {
        Image(
            painter = painterResource(note.type.iconRes()),
            contentDescription = null,
            modifier = Modifier.size(WooTheme.iconSize.size24),
        )
        Spacer(modifier = Modifier.width(WooTheme.spacing.space3))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = note.header,
                style = WooTheme.text.bodySmall.regular,
                color = WooTheme.colors.surface.onVariant,
            )
            SelectionContainer {
                Text(
                    text = rememberParsedNoteHtml(note.noteHtml),
                    style = WooTheme.text.bodyMedium.regular,
                    color = WooTheme.colors.surface.onDefault,
                )
            }
        }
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

private fun OrderDetailNoteType.iconRes(): Int = when (this) {
    OrderDetailNoteType.Customer -> R.drawable.ic_note_public
    OrderDetailNoteType.System -> R.drawable.ic_note_system
    OrderDetailNoteType.Private -> R.drawable.ic_note_private
}
