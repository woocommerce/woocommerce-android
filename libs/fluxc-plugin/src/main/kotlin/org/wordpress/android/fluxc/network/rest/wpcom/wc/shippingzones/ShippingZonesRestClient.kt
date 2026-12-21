package org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import org.wordpress.android.fluxc.generated.endpoint.WOOCOMMERCE
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCShippingZoneMethod
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooNetwork
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooPayload
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient.ShippingZoneDto
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient.ShippingZoneMethodDto
import org.wordpress.android.fluxc.utils.toWooPayload
import javax.inject.Inject

class ShippingZonesRestClient @Inject constructor(private val wooNetwork: WooNetwork) {
    suspend fun fetchZones(site: SiteModel): WooPayload<List<ShippingZoneDto>> {
        val url = WOOCOMMERCE.shipping.zones.pathV3

        return wooNetwork.executeGetGsonRequest(
            site = site,
            path = url,
            clazz = Array<ShippingZoneDto>::class.java,
        ).toWooPayload { zones -> zones.toList() }
    }

    suspend fun fetchZoneMethods(site: SiteModel, zoneId: Long): WooPayload<List<ShippingZoneMethodDto>> {
        val url = WOOCOMMERCE.shipping.zones.id(zoneId).methods.pathV3

        return wooNetwork.executeGetGsonRequest(
            site = site,
            path = url,
            clazz = Array<ShippingZoneMethodDto>::class.java,
        ).toWooPayload { methods -> methods.toList() }
    }

    data class ShippingZoneDto(
        val id: Long? = null,
        val name: String? = null,
        val order: Int? = null,
    )

    data class ShippingZoneMethodDto(
        @SerializedName("instance_id") val instanceId: Long? = null,
        val title: String? = null,
        val order: Int? = null,
        val enabled: Boolean? = null,
        @SerializedName("method_id") val methodId: String? = null,
        // JsonElement because PHP sends an empty settings map as an array
        val settings: JsonElement? = null,
    )
}

fun ShippingZoneMethodDto.toAppModel(zoneId: Long) = WCShippingZoneMethod(
    instanceId = instanceId ?: 0L,
    zoneId = zoneId,
    methodId = methodId.orEmpty(),
    title = title.orEmpty(),
    order = order ?: 0,
    cost = settings?.costValue()
)

private fun JsonElement.costValue(): String? {
    if (!isJsonObject) return null
    val cost = asJsonObject.get("cost")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
    return cost.get("value")?.takeIf { it.isJsonPrimitive }?.asString
}
