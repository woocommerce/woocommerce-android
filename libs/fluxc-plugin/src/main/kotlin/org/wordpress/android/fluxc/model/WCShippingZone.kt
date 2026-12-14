package org.wordpress.android.fluxc.model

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
