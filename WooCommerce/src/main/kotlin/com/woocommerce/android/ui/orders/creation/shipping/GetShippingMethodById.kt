package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import javax.inject.Inject

class GetShippingMethodById @Inject constructor(
    private val shippingMethodsRepository: ShippingMethodsRepository,
    private val shippingZonesRepository: ShippingZonesRepository,
    private val featureFlagRepository: FeatureFlagRepository
) {
    suspend operator fun invoke(shippingMethodId: String?, instanceId: String? = null): ShippingMethod {
        getZoneMethod(instanceId)?.let { return it }
        return when {
            shippingMethodId.isNullOrEmpty() -> shippingMethodsRepository.getNAShippingMethod()
            shippingMethodId == ShippingMethodsRepository.OTHER_ID -> shippingMethodsRepository.getOtherShippingMethod()
            else -> {
                val result = shippingMethodsRepository.getShippingMethodById(shippingMethodId)
                    ?: shippingMethodsRepository.fetchShippingMethodByIdAndSaveResult(shippingMethodId).model
                result ?: shippingMethodsRepository.getOtherShippingMethod()
            }
        }
    }

    private suspend fun getZoneMethod(instanceId: String?): ShippingMethod? {
        if (instanceId.isNullOrEmpty() || instanceId == ShippingZonesRepository.NO_INSTANCE_ID) return null
        if (!featureFlagRepository.isEnabled(FeatureFlag.ORDER_CREATION_SHIPPING_ZONE_METHODS)) return null

        return shippingZonesRepository.getShippingZoneMethod(instanceId)
            ?: shippingZonesRepository.fetchShippingZonesAndSaveResults()
                .takeUnless { it.isError }
                ?.let { shippingZonesRepository.getShippingZoneMethod(instanceId) }
    }
}
