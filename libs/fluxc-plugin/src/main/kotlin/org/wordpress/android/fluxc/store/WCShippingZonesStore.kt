package org.wordpress.android.fluxc.store

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCShippingZone
import org.wordpress.android.fluxc.model.WCShippingZoneMethod
import org.wordpress.android.fluxc.model.toAppModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.UNKNOWN
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType.GENERIC_ERROR
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.toAppModel
import org.wordpress.android.fluxc.persistence.dao.ShippingZoneDao
import org.wordpress.android.fluxc.persistence.entity.toEntity
import org.wordpress.android.fluxc.tools.CoroutineEngine
import org.wordpress.android.util.AppLog
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WCShippingZonesStore @Inject constructor(
    private val restClient: ShippingZonesRestClient,
    private val shippingZoneDao: ShippingZoneDao,
    private val coroutineEngine: CoroutineEngine
) {
    fun observeShippingZones(site: SiteModel): Flow<List<WCShippingZone>> {
        return combine(
            shippingZoneDao.observeZones(site.localId()),
            shippingZoneDao.observeZoneMethods(site.localId())
        ) { zones, methods ->
            val methodsByZoneId = methods.groupBy({ it.zoneId }, { it.toAppModel() })
            zones.map { zone -> zone.toAppModel(methodsByZoneId[zone.id].orEmpty()) }
        }
    }

    suspend fun updateShippingZones(site: SiteModel, zones: List<WCShippingZone>) {
        val localSiteId = site.localId()
        shippingZoneDao.updateZones(
            localSiteId = localSiteId,
            zones = zones.map { it.toEntity(localSiteId) },
            methods = zones.flatMap { zone -> zone.methods.map { it.toEntity(localSiteId) } }
        )
    }

    suspend fun getShippingZoneMethod(site: SiteModel, instanceId: Long): WCShippingZoneMethod? {
        return shippingZoneDao.getZoneMethod(site.localId(), instanceId)?.toAppModel()
    }

    suspend fun fetchShippingZones(site: SiteModel): WooResult<List<WCShippingZone>> {
        return coroutineEngine.withDefaultContext(
            AppLog.T.API,
            this, "fetchShippingZones"
        ) {
            val zonesResponse = restClient.fetchZones(site)
            val zones = when {
                zonesResponse.isError -> return@withDefaultContext WooResult(zonesResponse.error)
                zonesResponse.result == null -> return@withDefaultContext WooResult(WooError(GENERIC_ERROR, UNKNOWN))
                else -> zonesResponse.result.filter { it.id != null }
            }

            val methodsResponses = zones
                .map { zone -> async { restClient.fetchZoneMethods(site, requireNotNull(zone.id)) } }
                .awaitAll()

            methodsResponses.firstOrNull { it.isError }?.let { return@withDefaultContext WooResult(it.error) }
            if (methodsResponses.any { it.result == null }) {
                return@withDefaultContext WooResult(WooError(GENERIC_ERROR, UNKNOWN))
            }

            val result = zones.zip(methodsResponses) { zone, methodsResponse ->
                val zoneId = requireNotNull(zone.id)
                WCShippingZone(
                    id = zoneId,
                    name = zone.name.orEmpty(),
                    order = zone.order ?: 0,
                    methods = methodsResponse.result.orEmpty()
                        .filter { it.enabled == true }
                        .map { it.toAppModel(zoneId) }
                        .sortedBy { it.order }
                )
            }
                .filter { it.methods.isNotEmpty() }
                .sortedWith(compareBy<WCShippingZone> { it.id == REST_OF_THE_WORLD_ZONE_ID }.thenBy { it.order })

            WooResult(result)
        }
    }

    companion object {
        private const val REST_OF_THE_WORLD_ZONE_ID = 0L
    }
}
