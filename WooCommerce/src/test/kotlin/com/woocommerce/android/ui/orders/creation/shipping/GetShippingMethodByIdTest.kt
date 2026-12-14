package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCShippingMethod
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCShippingMethodsStore

@OptIn(ExperimentalCoroutinesApi::class)
class GetShippingMethodByIdTest : BaseUnitTest() {
    private val siteModel = SiteModel()
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn siteModel
    }
    private val resourceProvider: ResourceProvider = mock()
    private val shippingMethodsStore: WCShippingMethodsStore = mock()

    private val shippingMethodsRepository = ShippingMethodsRepository(
        selectedSite = selectedSite,
        dispatchers = coroutinesTestRule.testDispatchers,
        resourceProvider = resourceProvider,
        shippingMethodsStore = shippingMethodsStore
    )

    private val shippingZonesRepository: ShippingZonesRepository = mock()

    private val featureFlagRepository: FeatureFlagRepository = mock()

    private val zoneMethod = ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3")

    val sut = GetShippingMethodById(shippingMethodsRepository, shippingZonesRepository, featureFlagRepository)

    private fun enableZoneMethods() {
        whenever(featureFlagRepository.isEnabled(FeatureFlag.ORDER_CREATION_SHIPPING_ZONE_METHODS)).doReturn(true)
    }

    @Test
    fun `when the method is in the result, then return is the expected`() = testBlocking {
        val methodId = "id1"
        val fetchResult = WCShippingMethod(
            id = methodId,
            title = "title1",
        )

        whenever(shippingMethodsStore.fetchShippingMethod(siteModel, methodId)).doReturn(WooResult(fetchResult))

        val result = sut.invoke(methodId)
        assertThat(result).isNotNull
        assertThat(result.id).isEqualTo(methodId)
    }

    @Test
    fun `when the method id is other, then return is the expected`() = testBlocking {
        whenever(resourceProvider.getString(any())).doReturn("Other")

        val result = sut.invoke(ShippingMethodsRepository.OTHER_ID)

        // If is other doesn't need to fetch the values from the API
        verify(shippingMethodsStore, never()).fetchShippingMethod(
            siteModel,
            ShippingMethodsRepository.OTHER_ID
        )
        assertThat(result).isNotNull
        assertThat(result.id).isEqualTo(ShippingMethodsRepository.OTHER_ID)
    }

    @Test
    fun `when the method id is empty, then return is the expected`() = testBlocking {
        whenever(resourceProvider.getString(any())).doReturn("N/A")

        val result = sut.invoke(ShippingMethodsRepository.NA_ID)

        // If is empty doesn't need to fetch the values from the API
        verify(shippingMethodsStore, never()).fetchShippingMethod(
            siteModel,
            ShippingMethodsRepository.NA_ID
        )
        assertThat(result).isNotNull
        assertThat(result.id).isEqualTo(ShippingMethodsRepository.NA_ID)
    }

    @Test
    fun `when fetching shipping methods fail, then return other`() = testBlocking {
        val methodId = "id8"
        val fetchResult = WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)
        whenever(shippingMethodsStore.fetchShippingMethod(siteModel, methodId)).doReturn(WooResult(fetchResult))
        whenever(resourceProvider.getString(any())).doReturn("Other")

        val result = sut.invoke(methodId)
        assertThat(result).isNotNull
        assertThat(result.id).isEqualTo(ShippingMethodsRepository.OTHER_ID)
    }

    @Test
    fun `given flag on and the zone method is saved, when getting by instance id, then return it without fetching`() =
        testBlocking {
            enableZoneMethods()
            whenever(shippingZonesRepository.getShippingZoneMethod("3")).doReturn(zoneMethod)

            val result = sut.invoke("flat_rate", "3")

            assertThat(result).isEqualTo(zoneMethod)
            verify(shippingZonesRepository, never()).fetchShippingZonesAndSaveResults()
            verifyNoInteractions(shippingMethodsStore)
        }

    @Test
    fun `given flag on and the zone method is not saved, when getting by instance id, then fetch zones and read again`() =
        testBlocking {
            enableZoneMethods()
            whenever(shippingZonesRepository.getShippingZoneMethod("3")).doReturn(null, zoneMethod)
            whenever(shippingZonesRepository.fetchShippingZonesAndSaveResults()).doReturn(WooResult(emptyList()))

            val result = sut.invoke("flat_rate", "3")

            assertThat(result).isEqualTo(zoneMethod)
            verify(shippingZonesRepository).fetchShippingZonesAndSaveResults()
            verify(shippingZonesRepository, times(2)).getShippingZoneMethod("3")
        }

    @Test
    fun `given flag on and the zone method is missing after fetching, when getting by instance id, then look up the method type`() =
        testBlocking {
            enableZoneMethods()
            whenever(shippingZonesRepository.fetchShippingZonesAndSaveResults()).doReturn(WooResult(emptyList()))
            whenever(shippingMethodsStore.fetchShippingMethod(siteModel, "flat_rate"))
                .doReturn(WooResult(WCShippingMethod(id = "flat_rate", title = "Flat rate")))

            val result = sut.invoke("flat_rate", "3")

            assertThat(result.id).isEqualTo("flat_rate")
            assertThat(result.instanceId).isNull()
            verify(shippingZonesRepository).fetchShippingZonesAndSaveResults()
        }

    @Test
    fun `given flag on and the zone fetch fails, when getting by instance id, then look up the method type`() =
        testBlocking {
            enableZoneMethods()
            whenever(shippingZonesRepository.fetchShippingZonesAndSaveResults()).doReturn(
                WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN))
            )
            whenever(shippingMethodsStore.fetchShippingMethod(siteModel, "flat_rate"))
                .doReturn(WooResult(WCShippingMethod(id = "flat_rate", title = "Flat rate")))

            val result = sut.invoke("flat_rate", "3")

            assertThat(result.id).isEqualTo("flat_rate")
            verify(shippingZonesRepository, times(1)).getShippingZoneMethod("3")
        }

    @Test
    fun `given flag off, when getting by instance id, then the instance id is ignored`() = testBlocking {
        whenever(shippingMethodsStore.fetchShippingMethod(siteModel, "flat_rate"))
            .doReturn(WooResult(WCShippingMethod(id = "flat_rate", title = "Flat rate")))

        val result = sut.invoke("flat_rate", "3")

        assertThat(result.id).isEqualTo("flat_rate")
        verifyNoInteractions(shippingZonesRepository)
    }

    @Test
    fun `given flag on and the instance id is 0, when getting the method, then zones are not read`() = testBlocking {
        enableZoneMethods()
        whenever(shippingMethodsStore.fetchShippingMethod(siteModel, "flat_rate"))
            .doReturn(WooResult(WCShippingMethod(id = "flat_rate", title = "Flat rate")))

        val result = sut.invoke("flat_rate", ShippingZonesRepository.NO_INSTANCE_ID)

        assertThat(result.id).isEqualTo("flat_rate")
        verify(shippingZonesRepository, never()).getShippingZoneMethod(any())
        verify(shippingZonesRepository, never()).fetchShippingZonesAndSaveResults()
    }
}
