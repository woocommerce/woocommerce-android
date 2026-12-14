package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import javax.inject.Inject

class ObserveShippingPickerOptions @Inject constructor(
    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue,
    private val shippingZonesRepository: ShippingZonesRepository
) {
    operator fun invoke(): Flow<ShippingPickerOptions> {
        val methods = getShippingMethodsWithOtherValue()
            .withIndex()
            .filter { indexedMethods -> indexedMethods.index != 0 || indexedMethods.value.size != 2 }
            .map { it.value }

        return methods.combine(shippingZonesRepository.observeShippingZones()) { methodTypes, zones ->
            ShippingPickerOptions(methods = methodTypes, zones = zones)
        }
    }
}

data class ShippingPickerOptions(
    val methods: List<ShippingMethod>,
    val zones: List<ShippingZone>
)
