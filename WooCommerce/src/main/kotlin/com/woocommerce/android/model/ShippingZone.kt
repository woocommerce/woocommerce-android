package com.woocommerce.android.model

import org.apache.commons.text.StringEscapeUtils
import org.wordpress.android.fluxc.model.WCShippingZone
import org.wordpress.android.fluxc.model.WCShippingZoneMethod
import java.math.BigDecimal

data class ShippingZone(
    val id: Long,
    val name: String,
    val methods: List<ShippingMethod>
)

private const val FREE_SHIPPING_METHOD_ID = "free_shipping"

fun WCShippingZone.toAppModel(): ShippingZone {
    return ShippingZone(
        id = id,
        name = StringEscapeUtils.unescapeHtml4(name),
        methods = methods.map { it.toAppModel() }
    )
}

fun WCShippingZoneMethod.toAppModel(): ShippingMethod {
    return ShippingMethod(
        id = methodId,
        title = StringEscapeUtils.unescapeHtml4(title),
        instanceId = instanceId.toString(),
        cost = if (methodId == FREE_SHIPPING_METHOD_ID) BigDecimal.ZERO else cost?.trim()?.toBigDecimalOrNull()
    )
}
