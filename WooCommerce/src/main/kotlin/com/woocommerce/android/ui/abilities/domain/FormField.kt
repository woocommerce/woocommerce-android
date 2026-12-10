package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.time.LocalDate

sealed interface FormField {
    val key: String
    val label: String
    val isRequired: Boolean
    val default: String?

    data class Text(
        override val key: String,
        override val label: String,
        override val isRequired: Boolean,
        override val default: String? = null,
        val maxLength: Int? = null,
    ) : FormField

    data class Choice(
        override val key: String,
        override val label: String,
        override val isRequired: Boolean,
        override val default: String? = null,
        val options: List<Option>,
    ) : FormField

    /** The value is a plain date, such as `2026-12-03`. */
    data class Date(
        override val key: String,
        override val label: String,
        override val isRequired: Boolean,
        override val default: String? = null,
    ) : FormField

    data class Option(val value: String, val label: String)
}

/**
 * Returns the fields the merchant has to fill in, without the [given] inputs. Returns null when the app can't show all
 * of them: an unsupported type, or an input without a title.
 */
fun Ability.formFields(given: Set<String>): List<FormField>? {
    val properties = inputSchema?.objectOrNull("properties")
    val required = inputSchema?.arrayOrNull("required")?.mapNotNull { it.textOrNull() }.orEmpty().toSet()
    val keys = properties?.keySet().orEmpty() + required - given
    return keys.map { key -> properties?.objectOrNull(key)?.toField(key, key in required) ?: return null }
}

private fun JsonObject.toField(key: String, isRequired: Boolean): FormField? {
    val label = textOrNull("title")
    if (label == null || !isString()) return null
    val default = textOrNull("default")
    return when {
        has("enum") || has("oneOf") -> options()?.let { options ->
            FormField.Choice(key, label, isRequired, default.takeIf { options.any { it.value == default } }, options)
        }
        textOrNull("format") == "date" ->
            FormField.Date(key, label, isRequired, default?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess })
        textOrNull("format") == "date-time" -> null
        else -> FormField.Text(key, label, isRequired, default, textOrNull("maxLength")?.toIntOrNull())
    }
}

private fun JsonObject.isString() = when (val type = get("type")) {
    is JsonArray -> type.any { it.textOrNull() == "string" }
    else -> type.textOrNull() == "string"
}

/** Reads `enum`, or `oneOf` entries with a title, such as `{ "enum": ["receipt"], "title": "Receipt" }`. */
private fun JsonObject.options(): List<FormField.Option>? {
    val options = arrayOrNull("oneOf")?.map { entry ->
        val option = entry as? JsonObject
        FormField.Option(
            value = option?.arrayOrNull("enum")?.singleOrNull().textOrNull() ?: return null,
            label = option?.textOrNull("title") ?: return null,
        )
    } ?: arrayOrNull("enum")?.mapNotNull { it.textOrNull() }?.map { FormField.Option(value = it, label = it) }
    return options?.distinctBy { it.value }?.takeIf { it.isNotEmpty() }
}
