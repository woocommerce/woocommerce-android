package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/** One plugin's card on an order: the described values that this order has, and what the merchant can do. */
data class OrderCard(
    val name: String,
    val title: String,
    val rows: List<Row>,
    val items: List<Item>,
    val actions: List<Action> = emptyList(),
) {
    sealed interface Row {
        val label: String

        data class Text(override val label: String, val value: String) : Row
        data class Badge(override val label: String, val value: String) : Row
        data class Date(override val label: String, val value: LocalDate) : Row
    }

    data class Item(
        val title: String,
        val subtitle: String?,
        val date: LocalDate?,
        val link: String?,
        val actions: List<Action> = emptyList(),
    )

    /** [itemTitle] names the list item the action is for, and is null for an action on the whole card. */
    data class Action(
        val ability: String,
        val label: String,
        val input: Map<String, String> = emptyMap(),
        val itemTitle: String? = null,
    )
}

/** Returns null when the order has none of the described values and no available action. */
fun CardDescription.toCard(order: JsonObject, zone: ZoneId = ZoneId.systemDefault()): OrderCard? = OrderCard(
    name = name,
    title = title,
    rows = fields.mapNotNull { it.toRow(order, zone) },
    items = lists.flatMap { it.toItems(order, zone) },
    actions = actions.mapNotNull { it.toCardAction(order) },
).takeIf { it.rows.isNotEmpty() || it.items.isNotEmpty() || it.actions.isNotEmpty() }

private fun CardDescription.Field.toRow(order: JsonObject, zone: ZoneId): OrderCard.Row? {
    val raw = order.find(path).textOrNull() ?: return null
    val value = if (values == null) raw else values[raw] ?: return null
    return when (type) {
        CardDescription.Type.TEXT -> OrderCard.Row.Text(label, value)
        CardDescription.Type.BADGE -> OrderCard.Row.Badge(label, value)
        CardDescription.Type.DATE -> raw.toDate(zone)?.let { OrderCard.Row.Date(label, it) }
    }
}

private fun CardDescription.ItemList.toItems(order: JsonObject, zone: ZoneId): List<OrderCard.Item> =
    (order.find(path) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty().mapNotNull { item ->
        val title = item.textOrNull(titleKey) ?: return@mapNotNull null
        OrderCard.Item(
            title = title,
            subtitle = subtitleKey?.let { item.textOrNull(it) },
            date = dateKey?.let { item.textOrNull(it) }?.toDate(zone),
            link = linkKey?.let { item.textOrNull(it) }?.takeIf { it.isWebUrl() },
            actions = actions.mapNotNull { it.toCardAction(item, itemTitle = title) },
        )
    }

private fun CardDescription.Action.toCardAction(source: JsonObject, itemTitle: String? = null): OrderCard.Action? {
    val isAvailable = (whenEmpty == null || source.find(whenEmpty).isEmptyValue()) &&
        (whenSet == null || !source.find(whenSet).isEmptyValue())
    if (!isAvailable) return null
    return OrderCard.Action(
        ability = ability,
        label = label,
        input = input.mapValues { (_, path) -> source.find(path).textOrNull() ?: return null },
        itemTitle = itemTitle,
    )
}

/** A plain date keeps its day in every time zone. Only a date with a time is moved to [zone]. */
private fun String.toDate(zone: ZoneId): LocalDate? =
    runCatching { LocalDate.parse(this) }
        .recoverCatching { OffsetDateTime.parse(this).atZoneSameInstant(zone).toLocalDate() }
        .getOrNull()

private fun String.isWebUrl() = startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)
