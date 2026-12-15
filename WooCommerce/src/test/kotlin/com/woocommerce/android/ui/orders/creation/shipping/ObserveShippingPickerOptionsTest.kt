package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveShippingPickerOptionsTest : BaseUnitTest() {
    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue = mock()
    private val shippingZonesRepository: ShippingZonesRepository = mock()
    private val featureFlagRepository: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS) } doReturn true
    }

    private val sut = ObserveShippingPickerOptions(
        getShippingMethodsWithOtherValue,
        shippingZonesRepository,
        featureFlagRepository
    )

    private val notApplicable = ShippingMethod(id = ShippingMethodsRepository.NA_ID, title = "N/A")
    private val other = ShippingMethod(id = ShippingMethodsRepository.OTHER_ID, title = "Other")
    private val flatRate = ShippingMethod(id = "flat_rate", title = "Flat rate")

    private val savedZones = listOf(
        ShippingZone(
            id = 1L,
            name = "US",
            methods = listOf(ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3"))
        )
    )

    @Test
    fun `when methods and zones are saved, then they are returned together`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(listOf(notApplicable, flatRate, other)))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))

        val options = sut.invoke().first()

        assertThat(options.methods).containsExactly(notApplicable, flatRate, other)
        assertThat(options.zones).isEqualTo(savedZones)
    }

    @Test
    fun `given no saved method types yet, when observed, then the first placeholder-only list is skipped`() =
        testBlocking {
            whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(
                flowOf(listOf(notApplicable, other), listOf(notApplicable, flatRate, other))
            )
            whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(emptyList()))

            val options = sut.invoke().first()

            assertThat(options.methods).containsExactly(notApplicable, flatRate, other)
        }

    @Test
    fun `when the saved zones change, then new options are emitted`() = testBlocking {
        val zonesFlow = MutableStateFlow(savedZones)
        val updatedZones = listOf(savedZones.first().copy(name = "United States"))
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(listOf(notApplicable, flatRate, other)))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(zonesFlow)

        val emissions = mutableListOf<ShippingPickerOptions>()
        val job = launch { sut.invoke().take(2).toList(emissions) }
        zonesFlow.value = updatedZones
        job.join()

        assertThat(emissions.map { it.zones }).containsExactly(savedZones, updatedZones)
    }

    @Test
    fun `given the zone methods flag is off, when observed, then zones are empty and not read`() = testBlocking {
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS)).doReturn(false)
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(listOf(notApplicable, flatRate, other)))

        val options = sut.invoke().first()

        assertThat(options.methods).containsExactly(notApplicable, flatRate, other)
        assertThat(options.zones).isEmpty()
        verify(shippingZonesRepository, never()).observeShippingZones()
    }
}
