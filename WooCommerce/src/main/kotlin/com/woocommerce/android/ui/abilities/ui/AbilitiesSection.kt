package com.woocommerce.android.ui.abilities.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.abilities.domain.OrderCard
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooBadge
import com.woocommerce.android.ui.compose.designsystem.component.WooBadgeTone
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooIconButton
import com.woocommerce.android.ui.compose.designsystem.component.WooLinearProgressIndicator
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenu
import com.woocommerce.android.ui.compose.designsystem.component.WooOverflowMenuItem
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AbilitiesSection(viewModel: AbilitiesViewModel) {
    val state by viewModel.state.collectAsState()
    AbilitiesSection(
        cards = state.cards,
        running = state.running,
        onLinkClicked = viewModel::onLinkClicked,
        onActionClicked = viewModel::onActionClicked,
    )
    state.form?.let { form ->
        AbilityFormDialog(
            form = form,
            isRunning = state.isBusy,
            onValueChanged = viewModel::onFormValueChanged,
            onSubmitted = viewModel::onFormSubmitted,
            onDismissed = viewModel::onFormDismissed,
        )
    }
    state.confirmation?.let { confirmation ->
        AbilityConfirmationDialog(
            confirmation = confirmation,
            onConfirmed = viewModel::onConfirmed,
            onDismissed = viewModel::onConfirmationDismissed,
        )
    }
}

@Composable
private fun AbilitiesSection(
    cards: List<OrderCard>,
    running: OrderCard.Action?,
    onLinkClicked: (String) -> Unit,
    onActionClicked: (OrderCard.Action) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (cards.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        cards.forEach { card ->
            key(card.name) {
                AbilityCard(
                    card = card,
                    running = running,
                    onLinkClicked = onLinkClicked,
                    onActionClicked = onActionClicked,
                )
                Spacer(modifier = Modifier.height(WooTheme.spacing.space5))
            }
        }
    }
}

@Composable
private fun AbilityCard(
    card: OrderCard,
    running: OrderCard.Action?,
    onLinkClicked: (String) -> Unit,
    onActionClicked: (OrderCard.Action) -> Unit,
) {
    Surface(color = WooTheme.colors.surface.bright, modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                text = card.title,
                color = WooTheme.colors.surface.onDefault,
                style = WooTheme.text.titleMedium.emphasized,
                modifier = Modifier
                    .padding(horizontal = WooTheme.padding.padding5, vertical = WooTheme.padding.padding4)
                    .semantics { heading() },
            )
            WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding5))
            card.rows.forEach { CardRow(row = it) }
            card.items.forEach { item ->
                CardItem(
                    item = item,
                    isEnabled = running == null,
                    onLinkClicked = onLinkClicked,
                    onActionClicked = onActionClicked,
                )
            }
            if (running != null && (running in card.actions || card.items.any { running in it.actions })) {
                WooLinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            card.actions.forEach { action ->
                WooOutlinedButton(
                    text = action.label,
                    onClick = { onActionClicked(action) },
                    enabled = running == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = WooTheme.padding.padding5, vertical = WooTheme.padding.padding3),
                )
            }
        }
    }
}

@Composable
private fun CardRow(row: OrderCard.Row) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = WooTheme.padding.padding5, vertical = WooTheme.padding.padding4),
        horizontalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.label,
            color = WooTheme.colors.surface.onDefault,
            style = WooTheme.text.bodyLarge.emphasized,
            modifier = Modifier.weight(1f),
        )
        when (row) {
            is OrderCard.Row.Badge -> WooBadge(text = row.value, tone = WooBadgeTone.Neutral)
            is OrderCard.Row.Date -> RowValue(text = rememberFormattedDate(row.value))
            is OrderCard.Row.Text -> RowValue(text = row.value)
        }
    }
}

@Composable
private fun RowScope.RowValue(text: String) {
    Text(
        text = text,
        color = WooTheme.colors.surface.onVariant,
        style = WooTheme.text.bodyLarge.regular,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun CardItem(
    item: OrderCard.Item,
    isEnabled: Boolean,
    onLinkClicked: (String) -> Unit,
    onActionClicked: (OrderCard.Action) -> Unit,
) {
    val openLinkLabel = stringResource(R.string.abilities_open_link)
    val modifier = item.link?.let { link ->
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET_HEIGHT)
            .clickable(role = Role.Button, onClickLabel = openLinkLabel) { onLinkClicked(link) }
    } ?: Modifier.semantics(mergeDescendants = true) {}
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding5, vertical = WooTheme.padding.padding4),
        horizontalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = WooTheme.colors.surface.onDefault,
                style = WooTheme.text.bodyMedium.emphasized,
            )
            item.subtitle?.let { ItemDetail(text = it) }
            item.date?.let { ItemDetail(text = rememberFormattedDate(it)) }
        }
        if (item.link != null) {
            Icon(
                painter = painterResource(R.drawable.ic_external),
                contentDescription = null,
                tint = WooTheme.colors.primary,
                modifier = Modifier.size(WooTheme.iconSize.size20),
            )
        }
        if (item.actions.isNotEmpty()) {
            ItemMenu(actions = item.actions, isEnabled = isEnabled, onActionClicked = onActionClicked)
        }
    }
}

@Composable
private fun ItemMenu(
    actions: List<OrderCard.Action>,
    isEnabled: Boolean,
    onActionClicked: (OrderCard.Action) -> Unit,
) {
    WooOverflowMenu(
        trigger = { onClick ->
            WooIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = stringResource(R.string.more_options),
                onClick = onClick,
            )
        },
    ) { dismiss ->
        actions.forEach { action ->
            WooOverflowMenuItem(
                text = action.label,
                enabled = isEnabled,
                onClick = {
                    dismiss()
                    onActionClicked(action)
                },
            )
        }
    }
}

@Composable
private fun ItemDetail(text: String) {
    Text(
        text = text,
        color = WooTheme.colors.surface.onVariant,
        style = WooTheme.text.bodyMedium.regular,
    )
}

private val MIN_TOUCH_TARGET_HEIGHT = 48.dp

@Composable
internal fun rememberFormattedDate(value: LocalDate): String = remember(value) {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(value)
}

@PreviewLightDark
@Composable
private fun AbilitiesSectionPreview() {
    WooDesignSystemThemeWithBackground {
        AbilitiesSection(
            cards = listOf(
                OrderCard(
                    name = "invoice",
                    title = "Invoice",
                    rows = listOf(
                        OrderCard.Row.Badge("Status", "Accepted"),
                        OrderCard.Row.Text("Invoice number", "INV/2026/0001"),
                        OrderCard.Row.Date("Issued", LocalDate.of(2026, 12, 7)),
                    ),
                    items = emptyList(),
                    actions = listOf(OrderCard.Action("invoice/cancel", "Cancel invoice")),
                ),
                OrderCard(
                    name = "tracking",
                    title = "Shipment tracking",
                    rows = emptyList(),
                    items = listOf(
                        OrderCard.Item(
                            title = "1Z999AA10123456784",
                            subtitle = "UPS",
                            date = LocalDate.of(2026, 12, 3),
                            link = "https://example.com/track/1Z999AA10123456784",
                            actions = listOf(OrderCard.Action("tracking/delete", "Delete tracking")),
                        ),
                        OrderCard.Item(title = "LC-2026-00042", subtitle = "Local Courier", date = null, link = null),
                    ),
                    actions = listOf(OrderCard.Action("tracking/add", "Add tracking")),
                ),
            ),
            running = null,
            onLinkClicked = {},
            onActionClicked = {},
        )
    }
}
