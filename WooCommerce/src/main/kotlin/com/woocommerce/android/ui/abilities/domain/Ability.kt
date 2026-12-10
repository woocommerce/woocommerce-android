package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonObject

data class Ability(
    val name: String,
    val description: String?,
    val inputSchema: JsonObject?,
    val isDestructive: Boolean,
    val runMethod: RunMethod,
) {
    enum class RunMethod { GET, DELETE, POST }

    companion object {
        fun parse(json: JsonObject): Ability? {
            val annotations = json.objectOrNull("meta")?.objectOrNull("annotations")
            fun isSet(key: String) = annotations?.textOrNull(key).toBoolean()
            return Ability(
                name = json.textOrNull("name") ?: return null,
                description = json.textOrNull("description"),
                inputSchema = json.objectOrNull("input_schema"),
                isDestructive = isSet("destructive"),
                runMethod = when {
                    isSet("readonly") -> RunMethod.GET
                    isSet("destructive") && isSet("idempotent") -> RunMethod.DELETE
                    else -> RunMethod.POST
                },
            )
        }
    }
}
