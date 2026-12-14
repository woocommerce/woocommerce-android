package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCShippingZone
import org.wordpress.android.fluxc.model.WCShippingZoneMethod
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCShippingZonesStore
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class ShippingZonesRepositoryTest : BaseUnitTest() {
    private val site = SiteModel()
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn site
    }
    private val shippingZonesStore: WCShippingZonesStore = mock()

    private val sut = ShippingZonesRepository(
        selectedSite = selectedSite,
        shippingZonesStore = shippingZonesStore,
        dispatchers = coroutinesTestRule.testDispatchers
    )

    private val flatRate = WCShippingZoneMethod(
        instanceId = 3L,
        zoneId = 1L,
        methodId = "flat_rate",
        title = "2-Day",
        order = 1,
        cost = "35.50"
    )
    private val perItem = flatRate.copy(instanceId = 4L, title = "Per item", order = 2, cost = "10 * [qty]")
    private val freeShipping = flatRate.copy(
        instanceId = 5L,
        methodId = "free_shipping",
        title = "Free Basic Shipping",
        order = 3,
        cost = null
    )
    private val zone = WCShippingZone(
        id = 1L,
        name = "US",
        order = 0,
        methods = listOf(flatRate, perItem, freeShipping)
    )

    @Test
    fun `when the zone fetch succeeds, then zones are saved and mapped`() = testBlocking {
        whenever(shippingZonesStore.fetchShippingZones(site)).doReturn(WooResult(listOf(zone)))

        val result = sut.fetchShippingZonesAndSaveResults()

        verify(shippingZonesStore).updateShippingZones(site, listOf(zone))
        assertThat(result.isError).isFalse()
        assertThat(result.model).containsExactly(
            ShippingZone(
                id = 1L,
                name = "US",
                methods = listOf(
                    ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3", cost = BigDecimal("35.50")),
                    ShippingMethod(id = "flat_rate", title = "Per item", instanceId = "4", cost = null),
                    ShippingMethod(
                        id = "free_shipping",
                        title = "Free Basic Shipping",
                        instanceId = "5",
                        cost = BigDecimal.ZERO
                    ),
                )
            )
        )
    }

    @Test
    fun `when the zone fetch fails, then an error is returned and nothing is saved`() = testBlocking {
        val error = WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)
        whenever(shippingZonesStore.fetchShippingZones(site)).doReturn(WooResult(error))

        val result = sut.fetchShippingZonesAndSaveResults()

        assertThat(result.isError).isTrue()
        verify(shippingZonesStore, never()).updateShippingZones(any(), any())
    }

    @Test
    fun `when the zone fetch returns no model, then an error is returned`() = testBlocking {
        whenever(shippingZonesStore.fetchShippingZones(site)).doReturn(WooResult<List<WCShippingZone>>())

        val result = sut.fetchShippingZonesAndSaveResults()

        assertThat(result.isError).isTrue()
        assertThat(result.model).isNull()
    }

    @Test
    fun `when zones are observed, then saved zones are mapped`() = testBlocking {
        whenever(shippingZonesStore.observeShippingZones(site)).doReturn(flowOf(listOf(zone)))

        val zones = sut.observeShippingZones().first()

        assertThat(zones.single().methods.map { it.instanceId }).containsExactly("3", "4", "5")
    }

    @Test
    fun `given a saved instance id, when the zone method is read, then it is mapped`() = testBlocking {
        whenever(shippingZonesStore.getShippingZoneMethod(site, 3L)).doReturn(flatRate)

        val method = sut.getShippingZoneMethod("3")

        assertThat(method)
            .isEqualTo(ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3", cost = BigDecimal("35.50")))
    }

    @Test
    fun `given an instance id that is not a number, when the zone method is read, then null is returned`() =
        testBlocking {
            val method = sut.getShippingZoneMethod("abc")

            assertThat(method).isNull()
            verifyNoInteractions(shippingZonesStore)
        }
}
