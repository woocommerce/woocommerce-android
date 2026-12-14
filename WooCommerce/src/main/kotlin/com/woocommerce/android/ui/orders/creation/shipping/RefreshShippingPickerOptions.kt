package com.woocommerce.android.ui.orders.creation.shipping

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class RefreshShippingPickerOptions @Inject constructor(
    private val refreshShippingMethods: RefreshShippingMethods,
    private val refreshShippingZones: RefreshShippingZones
) {
    suspend operator fun invoke(): ShippingPickerRefreshResult = coroutineScope {
        val zones = async { refreshShippingZones() }
        val methods = refreshShippingMethods().map { }
        ShippingPickerRefreshResult(
            methods = methods,
            hasZones = zones.await().getOrNull().isNullOrEmpty().not()
        )
    }
}

data class ShippingPickerRefreshResult(
    val methods: Result<Unit>,
    val hasZones: Boolean
)
