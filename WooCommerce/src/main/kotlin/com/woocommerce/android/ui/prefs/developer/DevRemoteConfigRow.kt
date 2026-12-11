package com.woocommerce.android.ui.prefs.developer

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.woocommerce.android.config.RemoteConfigKey

/** One remote config key with the value in use and its stored JSON values. */
data class DevRemoteConfigRow(
    val key: RemoteConfigKey<*>,
    val effective: Any,
    val fetched: JsonPrimitive?,
    val override: JsonPrimitive?,
) {
    enum class Choice(val label: String) { OVERRIDE("Override"), SERVER("Server"), DEFAULT("Default") }

    val wireName: String get() = key.wireName

    val subtitles: List<String>
        get() {
            val server = "Server: ${fetched ?: "not sent"}"
            if (override == null) return listOf(server)
            val status = if (key.decode(override) != null) "Overridden locally" else "Local override ignored"
            return listOf(server, "$status: $override")
        }

    /** Forcing the default while the server sends a value is stored as an override equal to the default. */
    val savedChoice: Choice
        get() = when {
            override == null -> if (fetched == null) Choice.DEFAULT else Choice.SERVER
            key.decode(override) == key.defaultValue -> Choice.DEFAULT
            else -> Choice.OVERRIDE
        }

    val savedOverrideText: String
        get() = override?.takeIf { savedChoice == Choice.OVERRIDE }?.let(::plain).orEmpty()

    /** The override to store for a choice; null removes it. Default is pinned only over a server value. */
    fun overrideToSave(choice: Choice, text: String): JsonPrimitive? = when (choice) {
        Choice.OVERRIDE -> overrideValue(text)
        Choice.SERVER -> null
        Choice.DEFAULT -> Gson().toJsonTree(key.defaultValue).asJsonPrimitive.takeIf { fetched != null }
    }

    fun canSave(choice: Choice, text: String): Boolean {
        val changed = choice != savedChoice || (choice == Choice.OVERRIDE && text != savedOverrideText)
        return changed && (choice != Choice.OVERRIDE || overrideValue(text) != null)
    }

    /** Text is taken as is for string keys; other keys need a JSON number or boolean. */
    private fun overrideValue(text: String): JsonPrimitive? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (key.defaultValue is String) return JsonPrimitive(trimmed)
        val parsed = runCatching { JsonParser.parseString(trimmed) }.getOrNull() as? JsonPrimitive
        return parsed?.takeIf { it.isNumber || it.isBoolean }
    }

    companion object {
        /** A JSON value without the quotes around strings. */
        fun plain(value: JsonPrimitive): String = if (value.isString) value.asString else value.toString()
    }
}
