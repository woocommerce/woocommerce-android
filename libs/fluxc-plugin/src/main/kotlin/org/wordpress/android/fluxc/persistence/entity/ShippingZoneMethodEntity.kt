package org.wordpress.android.fluxc.persistence.entity

import androidx.room.Entity
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.WCShippingZoneMethod

@Entity(tableName = "ShippingZoneMethod", primaryKeys = ["localSiteId", "instanceId"])
data class ShippingZoneMethodEntity(
    val localSiteId: LocalId,
    val instanceId: Long,
    val zoneId: Long,
    val methodId: String,
    val title: String,
    val sortOrder: Int,
    val cost: String?
)

fun WCShippingZoneMethod.toEntity(localSiteId: LocalId) = ShippingZoneMethodEntity(
    localSiteId = localSiteId,
    instanceId = instanceId,
    zoneId = zoneId,
    methodId = methodId,
    title = title,
    sortOrder = order,
    cost = cost
)
