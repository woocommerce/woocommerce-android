package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.CoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCShippingZonesStore
import javax.inject.Inject

class ShippingZonesRepository @Inject constructor(
    private val selectedSite: SelectedSite,
    private val shippingZonesStore: WCShippingZonesStore,
    private val dispatchers: CoroutineDispatchers
) {
    suspend fun fetchShippingZonesAndSaveResults(): WooResult<List<ShippingZone>> {
        val site = selectedSite.get()
        return withContext(dispatchers.io) {
            val result = shippingZonesStore.fetchShippingZones(site)
            val zones = result.model
            when {
                result.isError -> WooResult(result.error)
                zones != null -> {
                    shippingZonesStore.updateShippingZones(site, zones)
                    WooResult(zones.map { it.toAppModel() })
                }
                else -> WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN))
            }
        }
    }

    fun observeShippingZones(): Flow<List<ShippingZone>> =
        shippingZonesStore.observeShippingZones(selectedSite.get()).map { zones -> zones.map { it.toAppModel() } }

    suspend fun getShippingZoneMethod(instanceId: String): ShippingMethod? {
        val id = instanceId.toLongOrNull() ?: return null
        return shippingZonesStore.getShippingZoneMethod(selectedSite.get(), id)?.toAppModel()
    }

    companion object {
        const val NO_INSTANCE_ID = "0"
    }
}
