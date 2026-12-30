package org.wordpress.android.fluxc.model

import org.wordpress.android.fluxc.persistence.entity.ShippingZoneEntity
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneMethodEntity

data class WCShippingZone(
    val id: Long,
    val name: String,
    val order: Int,
    val methods: List<WCShippingZoneMethod>
)

data class WCShippingZoneMethod(
    val instanceId: Long,
    val zoneId: Long,
    val methodId: String,
    val title: String,
    val order: Int,
    val cost: String?
)

fun ShippingZoneEntity.toAppModel(methods: List<WCShippingZoneMethod>) = WCShippingZone(
    id = id,
    name = name,
    order = sortOrder,
    methods = methods
)

fun ShippingZoneMethodEntity.toAppModel() = WCShippingZoneMethod(
    instanceId = instanceId,
    zoneId = zoneId,
    methodId = methodId,
    title = title,
    order = sortOrder,
    cost = cost
)
