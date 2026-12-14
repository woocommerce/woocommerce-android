package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshShippingPickerOptionsTest : BaseUnitTest() {
    private val refreshShippingMethods: RefreshShippingMethods = mock()
    private val refreshShippingZones: RefreshShippingZones = mock()

    private val sut = RefreshShippingPickerOptions(refreshShippingMethods, refreshShippingZones)

    private val zones =
        listOf(ShippingZone(id = 1L, name = "US", methods = listOf(ShippingMethod("flat_rate", "2-Day", "3"))))

    @Test
    fun `when both refreshes succeed, then the methods result is success and has zones is true`() = testBlocking {
        givenRefreshes(methods = Result.success(emptyList()), zones = Result.success(zones))

        val result = sut.invoke()

        assertThat(result.methods.isSuccess).isTrue()
        assertThat(result.hasZones).isTrue()
    }

    @Test
    fun `when the method types refresh fails, then the methods result is failure`() = testBlocking {
        givenRefreshes(methods = Result.failure(Exception()), zones = Result.success(zones))

        val result = sut.invoke()

        assertThat(result.methods.isFailure).isTrue()
    }

    @Test
    fun `when only the zones refresh fails, then the methods result is success and has zones is false`() =
        testBlocking {
            givenRefreshes(methods = Result.success(emptyList()), zones = Result.failure(Exception()))

            val result = sut.invoke()

            assertThat(result.methods.isSuccess).isTrue()
            assertThat(result.hasZones).isFalse()
        }

    @Test
    fun `when the zones refresh finds no zones, then has zones is false`() = testBlocking {
        givenRefreshes(methods = Result.success(emptyList()), zones = Result.success(emptyList()))

        val result = sut.invoke()

        assertThat(result.hasZones).isFalse()
    }

    private suspend fun givenRefreshes(methods: Result<List<ShippingMethod>>, zones: Result<List<ShippingZone>>) {
        whenever(refreshShippingMethods.invoke()).doReturn(methods)
        whenever(refreshShippingZones.invoke()).doReturn(zones)
    }
}
