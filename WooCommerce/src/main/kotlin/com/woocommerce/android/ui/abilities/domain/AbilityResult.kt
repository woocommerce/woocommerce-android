package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonElement
import com.google.gson.JsonObject

sealed interface AbilityResult {
    data class Success(val message: String? = null, val file: AbilityFile? = null) : AbilityResult {
        companion object {
            fun parse(output: JsonElement?): Success {
                val json = output as? JsonObject
                return Success(message = json?.textOrNull("message"), file = json?.objectOrNull("file")?.toFile())
            }

            private fun JsonObject.toFile(): AbilityFile? = textOrNull("content_base64")?.let { content ->
                AbilityFile(
                    filename = textOrNull("filename"),
                    mimeType = textOrNull("mime_type"),
                    contentBase64 = content,
                )
            }
        }
    }

    /** [message] is the store's own message, or null when the request failed without one. */
    data class Failure(val message: String?) : AbilityResult
}

data class AbilityFile(
    val filename: String?,
    val mimeType: String?,
    val contentBase64: String,
) {
    val isPdf: Boolean
        get() = mimeType.equals("application/pdf", ignoreCase = true) ||
            (mimeType == null && filename?.endsWith(".pdf", ignoreCase = true) == true)
}
