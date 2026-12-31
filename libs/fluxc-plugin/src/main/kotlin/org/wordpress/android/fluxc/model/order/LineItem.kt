package org.wordpress.android.fluxc.model.order

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.WCMetaDataValue
import org.wordpress.android.fluxc.model.metadata.get
import org.wordpress.android.fluxc.utils.JsonElementToLongSerializerDeserializer

data class LineItem(
    @JsonAdapter(JsonElementToLongSerializerDeserializer::class)
    val id: Long? = null,
    val name: String? = null,
    @SerializedName("parent_name")
    val parentName: String? = null,
    @SerializedName("product_id")
    val productId: Long? = null,
    @SerializedName("variation_id")
    val variationId: Long? = null,
    val quantity: Float? = null,
    val subtotal: String? = null,
    @SerializedName("subtotal_tax")
    val subtotalTax: String? = null,
    val total: String? = null, // Price x quantity
    @SerializedName("total_tax")
    val totalTax: String? = null,
    val sku: String? = null,
    val price: String? = null, // The per-item price
    @SerializedName("meta_data")
    val metaData: List<WCMetaData>? = null,
    @SerializedName("bundled_by")
    val bundledBy: String? = null,
    @SerializedName("composite_parent")
    val compositeParent: String? = null,
    @SerializedName("taxes")
    val taxes: List<WCLineTaxEntry>? = null,
) {
    class Attribute(val key: String?, val value: String?)

    /**
     * An add-on chosen for this item, as recorded in the order by Product Add-Ons 5.0.2+.
     *
     * [rawPrice] and [priceType] are only present in orders placed with Product Add-Ons 6.9.0+.
     */
    data class AddOn(
        val name: String,
        val value: String,
        val rawPrice: String? = null,
        val priceType: String? = null
    )

    fun getAttributeList(): List<Attribute> {
        return metaData?.filter {
            it.displayKey is String && it.displayValue?.isPrimitive == true
        }?.map {
            Attribute(it.displayKey, it.displayValue?.stringValue)
        } ?: emptyList()
    }

    /**
     * Returns the add-ons recorded in the order, or an empty list if there are none or they can't be read.
     */
    fun getAddOnList(): List<AddOn> {
        val entries = metaData?.get(WCMetaData.AddOnsMetadataKeys.ORDER_ITEM_ADDONS)?.value
        return (entries as? WCMetaDataValue.JsonArrayValue)?.jsonValue
            ?.mapNotNull { it.toAddOn() }
            .orEmpty()
    }

    private fun JsonElement.toAddOn(): AddOn? {
        val entry = this as? JsonObject
        val name = entry?.primitiveAsString("key")
        val value = entry?.primitiveAsString("value")
        if (name.isNullOrEmpty() || value == null) return null

        return AddOn(
            name = name,
            value = displayValueFor(name, value),
            rawPrice = entry.primitiveAsString("raw_price"),
            priceType = entry.primitiveAsString("price_type")
        )
    }

    // Date add-ons are recorded as timestamps. The store sends the formatted date in the matching attribute.
    private fun displayValueFor(name: String, value: String): String =
        metaData?.firstOrNull { it.key == name && it.valueAsString == value }
            ?.displayValue
            ?.takeIf { it.isPrimitive }
            ?.stringValue
            ?: value

    private fun JsonObject.primitiveAsString(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString

    val configurationKey
        get() = bundledBy.takeIf { it.isNullOrBlank().not() }
            ?.let { metaData?.get(WCMetaData.BundleMetadataKeys.BUNDLED_ITEM_ID) }
            ?.valueAsString
            ?.toLongOrNull()
}
