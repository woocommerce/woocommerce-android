package org.wordpress.android.fluxc.model.order

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.wordpress.android.fluxc.utils.asStringOrNull

data class AdditionalCheckoutFields(
    val billing: List<Field>,
    val shipping: List<Field>,
    val contact: List<Field>,
    val order: List<Field>,
) {
    data class Field(
        val id: String?,
        val label: String?,
        val type: String?,
        val value: String?,
    )

    companion object {
        private const val BILLING = "billing"
        private const val SHIPPING = "shipping"
        private const val CONTACT = "contact"
        private const val ORDER = "order"
        private const val ID = "id"
        private const val LABEL = "label"
        private const val TYPE = "type"
        private const val VALUE = "value"

        fun fromJson(json: String): AdditionalCheckoutFields? {
            if (json.isBlank()) return null
            val root = runCatching { JsonParser.parseString(json) }
                .getOrNull()
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?: return null
            return AdditionalCheckoutFields(
                billing = root.parseGroup(BILLING),
                shipping = root.parseGroup(SHIPPING),
                contact = root.parseGroup(CONTACT),
                order = root.parseGroup(ORDER),
            )
        }

        private fun JsonObject.parseGroup(key: String): List<Field> {
            val group = get(key)
            val items = when {
                group == null -> emptyList()
                group.isJsonArray -> group.asJsonArray.toList()
                group.isJsonObject -> group.asJsonObject.entrySet().map { it.value }
                else -> emptyList()
            }
            return items.mapNotNull { it.parseField() }
        }

        private fun JsonElement.parseField(): Field? {
            if (!isJsonObject) return null
            val item = asJsonObject
            return Field(
                id = item.get(ID)?.asStringOrNull,
                label = item.get(LABEL)?.asTextOrNull(),
                type = item.get(TYPE)?.asStringOrNull,
                value = item.get(VALUE)?.asTextOrNull(),
            )
        }

        private fun JsonElement.asTextOrNull(): String? {
            if (!isJsonPrimitive) return null
            val primitive = asJsonPrimitive
            return if (primitive.isString || primitive.isNumber) primitive.asString else null
        }
    }
}
