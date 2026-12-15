package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import javax.inject.Inject

class ObserveShippingPickerOptions @Inject constructor(
    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue,
    private val shippingZonesRepository: ShippingZonesRepository,
    private val featureFlagRepository: FeatureFlagRepository
) {
    operator fun invoke(): Flow<ShippingPickerOptions> {
        val methods = getShippingMethodsWithOtherValue()
            .withIndex()
            .filter { indexedMethods -> indexedMethods.index != 0 || indexedMethods.value.size != 2 }
            .map { it.value }

        val savedZones = if (featureFlagRepository.isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS)) {
            shippingZonesRepository.observeShippingZones()
        } else {
            flowOf(emptyList())
        }

        return methods.combine(savedZones) { methodTypes, zones ->
            ShippingPickerOptions(methods = methodTypes, zones = zones)
        }
    }
}

data class ShippingPickerOptions(
    val methods: List<ShippingMethod>,
    val zones: List<ShippingZone>
)
