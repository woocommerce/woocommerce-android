package com.woocommerce.android.config

import com.google.gson.JsonPrimitive

/** A typed `mobile/config` key. The keys live in [RemoteConfigKeys]. */
class RemoteConfigKey<out T : Any> private constructor(
    val wireName: String,
    val defaultValue: T,
    /** The value as this key's type, or null when it is of another type. */
    val decode: (JsonPrimitive) -> T?,
) {
    companion object {
        fun string(wireName: String, defaultValue: String) =
            RemoteConfigKey(wireName, defaultValue) { it.takeIf { it.isString }?.asString }

        /** Whole numbers within the signed 32-bit range only, so `5.0` passes and `5.5` does not. */
        fun int(wireName: String, defaultValue: Int) = RemoteConfigKey(wireName, defaultValue) {
            it.takeIf { it.isNumber }?.let { runCatching { it.asBigDecimal.intValueExact() }.getOrNull() }
        }

        fun double(wireName: String, defaultValue: Double) =
            RemoteConfigKey(wireName, defaultValue) { it.takeIf { it.isNumber }?.asDouble }

        fun boolean(wireName: String, defaultValue: Boolean) =
            RemoteConfigKey(wireName, defaultValue) { it.takeIf { it.isBoolean }?.asBoolean }
    }
}
