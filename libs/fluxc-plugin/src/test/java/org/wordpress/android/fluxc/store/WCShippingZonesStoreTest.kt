package org.wordpress.android.fluxc.store

import com.google.gson.JsonParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.wordpress.android.fluxc.utils.initCoroutineEngine

@ExperimentalCoroutinesApi
class WCShippingZonesStoreTest {
    private lateinit var sut: WCShippingZonesStore
    private val restClient: ShippingZonesRestClient = mock()
    private val coroutineEngine = initCoroutineEngine()
    private val site = SiteModel().apply { siteId = 1L }

    @Before
    fun setup() {
        sut = WCShippingZonesStore(
            restClient = restClient,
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
