package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingZone
import javax.inject.Inject

class RefreshShippingZones @Inject constructor(
    private val shippingZonesRepository: ShippingZonesRepository
) {
    suspend operator fun invoke(): Result<List<ShippingZone>> {
        val result = shippingZonesRepository.fetchShippingZonesAndSaveResults()
        val zones = result.model
        return if (zones != null && result.isError.not()) {
            Result.success(zones)
        } else {
            Result.failure(Exception("Failure fetching shipping zones"))
        }
    }
}
