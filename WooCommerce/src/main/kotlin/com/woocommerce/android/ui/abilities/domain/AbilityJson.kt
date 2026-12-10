package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

internal fun JsonObject.objectOrNull(key: String): JsonObject? = get(key) as? JsonObject

internal fun JsonObject.arrayOrNull(key: String): JsonArray? = get(key) as? JsonArray

internal fun JsonObject.textOrNull(key: String): String? = get(key).textOrNull()

internal fun JsonElement?.textOrNull(): String? = (this as? JsonPrimitive)?.asString?.takeIf { it.isNotBlank() }

internal fun JsonElement?.isEmptyValue(): Boolean = when (this) {
    is JsonObject -> size() == 0
    is JsonArray -> size() == 0
    is JsonPrimitive -> asString.isBlank() || (isBoolean && !asBoolean)
    else -> true
}

/** Follows a dot-separated path, such as `extensions.invoice.status`. */
internal fun JsonObject.find(path: String): JsonElement? =
    path.split('.').fold<String, JsonElement?>(this) { element, key -> (element as? JsonObject)?.get(key) }
