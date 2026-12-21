package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class RefreshShippingPickerOptions @Inject constructor(
    private val refreshShippingMethods: RefreshShippingMethods,
    private val refreshShippingZones: RefreshShippingZones,
    private val featureFlagRepository: FeatureFlagRepository
) {
    suspend operator fun invoke(): ShippingPickerRefreshResult = coroutineScope {
        val zones = if (featureFlagRepository.isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS)) {
            async { refreshShippingZones() }
        } else {
            null
        }
        val methods = refreshShippingMethods().map { }
        ShippingPickerRefreshResult(
            methods = methods,
            hasZones = zones?.await()?.getOrNull().isNullOrEmpty().not()
        )
    }
}

data class ShippingPickerRefreshResult(
    val methods: Result<Unit>,
    val hasZones: Boolean
)
