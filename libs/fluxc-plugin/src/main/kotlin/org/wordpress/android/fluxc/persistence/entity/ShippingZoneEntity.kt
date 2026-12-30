package org.wordpress.android.fluxc.persistence.entity

import androidx.room.Entity
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.WCShippingZone

@Entity(tableName = "ShippingZone", primaryKeys = ["localSiteId", "id"])
data class ShippingZoneEntity(
    val localSiteId: LocalId,
    val id: Long,
    val name: String,
    val sortOrder: Int
)

fun WCShippingZone.toEntity(localSiteId: LocalId) = ShippingZoneEntity(
    localSiteId = localSiteId,
    id = id,
    name = name,
    sortOrder = order
)
