package org.wordpress.android.fluxc.store

import com.google.gson.JsonParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCShippingZone
import org.wordpress.android.fluxc.model.WCShippingZoneMethod
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.NETWORK_ERROR
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType.GENERIC_ERROR
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooPayload
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient.ShippingZoneDto
import org.wordpress.android.fluxc.network.rest.wpcom.wc.shippingzones.ShippingZonesRestClient.ShippingZoneMethodDto
import org.wordpress.android.fluxc.persistence.dao.ShippingZoneDao
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneEntity
import org.wordpress.android.fluxc.persistence.entity.ShippingZoneMethodEntity
import org.wordpress.android.fluxc.utils.initCoroutineEngine

@ExperimentalCoroutinesApi
class WCShippingZonesStoreTest {
    private lateinit var sut: WCShippingZonesStore
    private val restClient: ShippingZonesRestClient = mock()
    private val shippingZoneDao: ShippingZoneDao = mock()
    private val coroutineEngine = initCoroutineEngine()
    private val site = SiteModel().apply {
        id = 7
        siteId = 1L
    }
    private val localSiteId = LocalId(7)

    @Before
    fun setup() {
        sut = WCShippingZonesStore(
            restClient = restClient,
            shippingZoneDao = shippingZoneDao,
            coroutineEngine = coroutineEngine
        )
    }

    @Test
    fun `given a zone with methods, when fetching zones, then zone and methods are mapped`() = runTest {
        givenZones(ShippingZoneDto(id = 1L, name = "US", order = 0))
        givenMethods(
            zoneId = 1L,
            methodDto(instanceId = 3L, title = "2-Day", methodId = "flat_rate", settings = COST_35_SETTINGS)
        )

        val result = sut.fetchShippingZones(site)

        assertThat(result.isError).isFalse()
        assertThat(result.model).containsExactly(
            zone(id = 1L, name = "US", zoneMethod(instanceId = 3L, zoneId = 1L, title = "2-Day", cost = "35"))
        )
    }

    @Test
    fun `given settings without cost or sent as an array, when fetching zones, then cost is null`() = runTest {
        givenZones(ShippingZoneDto(id = 1L, name = "US", order = 0))
        givenMethods(
            zoneId = 1L,
            methodDto(instanceId = 1L, order = 0, settings = """{"title":{"value":"Free"}}"""),
            methodDto(instanceId = 2L, order = 1, settings = "[]"),
            methodDto(instanceId = 3L, order = 2, settings = null)
        )

        val result = sut.fetchShippingZones(site)

        assertThat(requireNotNull(result.model).single().methods.map { it.cost }).containsExactly(null, null, null)
    }

    @Test
    fun `given disabled methods and empty zones, when fetching zones, then only enabled methods are kept`() =
        runTest {
            givenZones(
                ShippingZoneDto(id = 1L, name = "US", order = 0),
                ShippingZoneDto(id = 2L, name = "EU", order = 1),
                ShippingZoneDto(id = 3L, name = "UK", order = 2)
            )
            givenMethods(zoneId = 1L, methodDto(instanceId = 1L), methodDto(instanceId = 2L, enabled = false))
            givenMethods(zoneId = 2L, methodDto(instanceId = 3L, enabled = false))
            givenMethods(zoneId = 3L)

            val result = sut.fetchShippingZones(site)

            assertThat(requireNotNull(result.model).map { it.id }).containsExactly(1L)
            assertThat(result.model?.single()?.methods?.map { it.instanceId }).containsExactly(1L)
        }

    @Test
    fun `given zones request fails, when fetching zones, then result is error and no methods are fetched`() =
        runTest {
            val error = WooError(GENERIC_ERROR, NETWORK_ERROR)
            whenever(restClient.fetchZones(site)).doReturn(WooPayload(error))

            val result = sut.fetchShippingZones(site)

            assertThat(result.isError).isTrue()
            assertThat(result.error).isEqualTo(error)
            verify(restClient, never()).fetchZoneMethods(any(), any())
        }

    @Test
    fun `given zones response is null, when fetching zones, then result is error`() = runTest {
        whenever(restClient.fetchZones(site)).doReturn(WooPayload(null))

        val result = sut.fetchShippingZones(site)

        assertThat(result.isError).isTrue()
        assertThat(result.model).isNull()
    }

    @Test
    fun `given one zone methods request fails, when fetching zones, then result is error`() = runTest {
        val error = WooError(GENERIC_ERROR, NETWORK_ERROR)
        givenZones(
            ShippingZoneDto(id = 1L, name = "US", order = 0),
            ShippingZoneDto(id = 2L, name = "EU", order = 1)
        )
        givenMethods(zoneId = 1L, methodDto(instanceId = 1L))
        whenever(restClient.fetchZoneMethods(site, 2L)).doReturn(WooPayload(error))

        val result = sut.fetchShippingZones(site)

        assertThat(result.isError).isTrue()
        assertThat(result.error).isEqualTo(error)
        assertThat(result.model).isNull()
    }

    @Test
    fun `given saved zones and methods, when observing zones, then methods are grouped by zone in dao order`() =
        runTest {
            whenever(shippingZoneDao.observeZones(localSiteId)).doReturn(
                flowOf(listOf(zoneEntity(2L, name = "EU"), zoneEntity(1L, name = "US", sortOrder = 3), zoneEntity(3L)))
            )
            whenever(shippingZoneDao.observeZoneMethods(localSiteId)).doReturn(
                flowOf(
                    listOf(
                        methodEntity(instanceId = 5L, zoneId = 1L, title = "2-Day", sortOrder = 2, cost = "35"),
                        methodEntity(instanceId = 6L, zoneId = 2L, title = "Express"),
                        methodEntity(instanceId = 7L, zoneId = 1L, title = "Pickup")
                    )
                )
            )

            val zones = sut.observeShippingZones(site).first()

            assertThat(zones).containsExactly(
                zone(id = 2L, name = "EU", zoneMethod(instanceId = 6L, zoneId = 2L, title = "Express")),
                zone(
                    id = 1L,
                    name = "US",
                    zoneMethod(instanceId = 5L, zoneId = 1L, title = "2-Day", order = 2, cost = "35"),
                    zoneMethod(instanceId = 7L, zoneId = 1L, title = "Pickup"),
                    order = 3
                ),
                zone(id = 3L, name = "Zone 3")
            )
        }

    @Test
    fun `when updating zones, then zones and their methods are saved as entities for the site`() = runTest {
        val zones = listOf(
            zone(id = 1L, name = "US", zoneMethod(5L, zoneId = 1L, title = "2-Day", order = 2, cost = "35"), order = 3),
            zone(id = 0L, name = "Rest", zoneMethod(6L, zoneId = 0L, methodId = "local_pickup", title = "Pickup"))
        )

        sut.updateShippingZones(site, zones)

        verify(shippingZoneDao).updateZones(
            localSiteId = localSiteId,
            zones = listOf(
                zoneEntity(id = 1L, name = "US", sortOrder = 3),
                zoneEntity(id = 0L, name = "Rest", sortOrder = 0)
            ),
            methods = listOf(
                methodEntity(instanceId = 5L, zoneId = 1L, title = "2-Day", sortOrder = 2, cost = "35"),
                methodEntity(instanceId = 6L, zoneId = 0L, methodId = "local_pickup", title = "Pickup")
            )
        )
    }

    @Test
    fun `given a saved method, when getting it by instance id, then it is returned`() = runTest {
        whenever(shippingZoneDao.getZoneMethod(localSiteId, 5L)).doReturn(
            methodEntity(instanceId = 5L, zoneId = 1L, title = "2-Day", cost = "35")
        )

        val method = sut.getShippingZoneMethod(site, 5L)

        assertThat(method).isEqualTo(zoneMethod(instanceId = 5L, zoneId = 1L, title = "2-Day", cost = "35"))
    }

    @Test
    fun `given no saved method, when getting it by instance id, then null is returned`() = runTest {
        whenever(shippingZoneDao.getZoneMethod(localSiteId, 5L)).doReturn(null)

        assertThat(sut.getShippingZoneMethod(site, 5L)).isNull()
    }

    private fun zone(id: Long, name: String, vararg methods: WCShippingZoneMethod, order: Int = 0) =
        WCShippingZone(id = id, name = name, order = order, methods = methods.toList())

    private fun zoneMethod(
        instanceId: Long,
        zoneId: Long,
        methodId: String = "flat_rate",
        title: String = "Flat rate",
        order: Int = 0,
        cost: String? = null
    ) = WCShippingZoneMethod(
        instanceId = instanceId,
        zoneId = zoneId,
        methodId = methodId,
        title = title,
        order = order,
        cost = cost
    )

    private fun zoneEntity(id: Long, name: String = "Zone $id", sortOrder: Int = 0) = ShippingZoneEntity(
        localSiteId = localSiteId,
        id = id,
        name = name,
        sortOrder = sortOrder
    )

    private fun methodEntity(
        instanceId: Long,
        zoneId: Long,
        methodId: String = "flat_rate",
        title: String = "Flat rate",
        sortOrder: Int = 0,
        cost: String? = null
    ) = ShippingZoneMethodEntity(
        localSiteId = localSiteId,
        instanceId = instanceId,
        zoneId = zoneId,
        methodId = methodId,
        title = title,
        sortOrder = sortOrder,
        cost = cost
    )

    private suspend fun givenZones(vararg zones: ShippingZoneDto) {
        whenever(restClient.fetchZones(site)).doReturn(WooPayload(zones.toList()))
    }

    private suspend fun givenMethods(zoneId: Long, vararg methods: ShippingZoneMethodDto) {
        whenever(restClient.fetchZoneMethods(site, zoneId)).doReturn(WooPayload(methods.toList()))
    }

    private fun methodDto(
        instanceId: Long,
        title: String = "Flat rate",
        order: Int = 0,
        enabled: Boolean = true,
        methodId: String = "flat_rate",
        settings: String? = null
    ) = ShippingZoneMethodDto(
        instanceId = instanceId,
        title = title,
        order = order,
        enabled = enabled,
        methodId = methodId,
        settings = settings?.let { JsonParser.parseString(it) }
    )

    private companion object {
        const val COST_35_SETTINGS = """{"title":{"value":"2-Day"},"cost":{"id":"cost","value":"35"}}"""
    }
}
