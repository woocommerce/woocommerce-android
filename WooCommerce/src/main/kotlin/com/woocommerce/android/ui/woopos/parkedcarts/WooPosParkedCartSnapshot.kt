package com.woocommerce.android.ui.woopos.parkedcarts

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object WooPosParkedCartMetaKey {
    const val PARKED = "pos_parked"
    const val NAME = "pos_parked_name"
    const val PARKED_AT = "pos_parked_at"
    const val CART = "pos_parked_cart"
}

const val PARKED_CART_STATUS = "checkout-draft"

/**
 * The cart contents stored as JSON in the `pos_parked_cart` order meta. The JSON is shared with the iOS app,
 * so the key names must not change.
 */
@Parcelize
@Serializable
data class WooPosParkedCartSnapshot(
    val version: Int = CURRENT_VERSION,
    val rows: List<Row>
) : Parcelable {
    @Serializable
    sealed class Row : Parcelable {
        @Parcelize
        @Serializable
        @SerialName("product")
        data class Product(
            @SerialName("productID") val productId: Long,
            val name: String,
            val quantity: Int
        ) : Row()

        @Parcelize
        @Serializable
        @SerialName("variation")
        data class Variation(
            @SerialName("productID") val productId: Long,
            @SerialName("variationID") val variationId: Long,
            val name: String,
            val quantity: Int
        ) : Row()

        @Parcelize
        @Serializable
        @SerialName("coupon")
        data class Coupon(val code: String) : Row()

        @Parcelize
        @Serializable
        @SerialName("customAmount")
        data class CustomAmount(
            val name: String,
            val amount: String,
            val isTaxable: Boolean
        ) : Row()
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val CURRENT_VERSION = 1

        private val json = Json {
            classDiscriminator = "type"
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun decode(json: String?): SnapshotResult {
            if (json == null) return SnapshotResult.Missing
            return try {
                val root = this.json.parseToJsonElement(json).jsonObject
                val version = root["version"]?.jsonPrimitive?.int ?: return SnapshotResult.Unreadable
                if (version != CURRENT_VERSION) return SnapshotResult.UnsupportedVersion(version)
                SnapshotResult.Success(this.json.decodeFromJsonElement(serializer(), JsonObject(root)))
            } catch (ignored: IllegalArgumentException) {
                // SerializationException and JSON shape errors are all IllegalArgumentException: any malformed JSON, missing field or unknown row type means the cart cannot be restored
                SnapshotResult.Unreadable
            }
        }
    }
}

sealed class SnapshotResult {
    data class Success(val snapshot: WooPosParkedCartSnapshot) : SnapshotResult()
    data object Missing : SnapshotResult()
    data object Unreadable : SnapshotResult()
    data class UnsupportedVersion(val version: Int) : SnapshotResult()
}
