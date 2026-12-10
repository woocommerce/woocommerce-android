package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/** What a plugin wants the app to show for an order, read from the `meta` of its ability category. */
data class CardDescription(
    val name: String,
    val title: String,
    val fields: List<Field>,
    val lists: List<ItemList>,
    val actions: List<Action> = emptyList(),
) {
    data class Field(val path: String, val label: String, val type: Type, val values: Map<String, String>?)

    enum class Type { TEXT, BADGE, DATE }

    /** The keys are read from each object in the list at [path]. */
    data class ItemList(
        val path: String,
        val titleKey: String,
        val subtitleKey: String?,
        val dateKey: String?,
        val linkKey: String?,
        val actions: List<Action> = emptyList(),
    )

    /**
     * A button that runs [ability]. The paths in [whenEmpty], [whenSet] and the values of [input] start at the object
     * the action belongs to: the order for a card, or the list item.
     */
    data class Action(
        val ability: String,
        val label: String,
        val whenEmpty: String? = null,
        val whenSet: String? = null,
        val input: Map<String, String> = emptyMap(),
    )

    companion object {
        private const val SUPPORTED_VERSION = "1"
        private val ABILITY_NAME = Regex("[a-z0-9-]+(/[a-z0-9-]+)+")

        /** Skips everything the app doesn't understand. */
        fun parse(categories: JsonArray): List<CardDescription> =
            categories.filterIsInstance<JsonObject>().mapNotNull { it.toDescription() }

        private fun JsonObject.toDescription(): CardDescription? {
            val order = objectOrNull("meta")
                ?.objectOrNull("woo_mobile")
                ?.takeIf { it.textOrNull("version") == SUPPORTED_VERSION }
                ?.objectOrNull("order")
                ?: return null
            return CardDescription(
                name = textOrNull("slug") ?: return null,
                title = textOrNull("label") ?: return null,
                fields = order.objects("fields").mapNotNull { it.toField() },
                lists = order.objects("lists").mapNotNull { it.toItemList() },
                actions = order.objects("actions").mapNotNull { it.toAction() },
            ).takeIf { it.fields.isNotEmpty() || it.lists.isNotEmpty() || it.actions.isNotEmpty() }
        }

        private fun JsonObject.toField(): Field? {
            return Field(
                path = textOrNull("path") ?: return null,
                label = textOrNull("label") ?: return null,
                type = when (if (has("type")) textOrNull("type") else "text") {
                    "text" -> Type.TEXT
                    "badge" -> Type.BADGE
                    "date" -> Type.DATE
                    else -> return null
                },
                values = objectOrNull("values")?.texts(),
            )
        }

        private fun JsonObject.toItemList(): ItemList? {
            val item = objectOrNull("item") ?: return null
            return ItemList(
                path = textOrNull("path") ?: return null,
                titleKey = item.textOrNull("title") ?: return null,
                subtitleKey = item.textOrNull("subtitle"),
                dateKey = item.textOrNull("date"),
                linkKey = item.textOrNull("link"),
                actions = item.objects("actions").mapNotNull { it.toAction() },
            )
        }

        /** An action with a broken condition or input is skipped, because it could show or run at the wrong time. */
        private fun JsonObject.toAction(): Action? {
            val input = objectOrNull("input")?.texts().orEmpty()
            val isBroken = listOf("when_empty", "when_set").any { has(it) && textOrNull(it) == null } ||
                (has("input") && objectOrNull("input")?.size() != input.size)
            if (isBroken) return null
            return Action(
                ability = textOrNull("ability")?.takeIf { ABILITY_NAME.matches(it) } ?: return null,
                label = textOrNull("label") ?: return null,
                whenEmpty = textOrNull("when_empty"),
                whenSet = textOrNull("when_set"),
                input = input,
            )
        }

        private fun JsonObject.texts() =
            keySet().mapNotNull { key -> textOrNull(key)?.let { key to it } }.toMap()

        private fun JsonObject.objects(key: String) = arrayOrNull(key)?.filterIsInstance<JsonObject>().orEmpty()
    }
}
