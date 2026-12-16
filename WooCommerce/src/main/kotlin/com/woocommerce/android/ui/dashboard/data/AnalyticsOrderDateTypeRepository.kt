package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsOrderDateTypeRepository @Inject constructor(
    private val statsRepository: StatsRepository,
    private val selectedSite: SelectedSite,
    private val analyticsUpdateDataStore: AnalyticsUpdateDataStore,
    @AppCoroutineScope private val appCoroutineScope: CoroutineScope
) {
    private val fetchMutex = Mutex()
    private var inFlightFetch: InFlightFetch? = null

    // Null when the type is not known, so requests let the server use the store setting.
    suspend fun get(): WCAnalyticsOrderDateType? {
        if (selectedSite.getIfExists() == null) return null
        return getCached() ?: fetch().getOrNull()
    }

    suspend fun getCached(): WCAnalyticsOrderDateType? {
        if (selectedSite.getIfExists() == null) return null
        return analyticsUpdateDataStore.getOrderDateType()
    }

    suspend fun fetch(): Result<WCAnalyticsOrderDateType> {
        val siteId = selectedSite.getIfExists()?.id
        val request = fetchMutex.withLock {
            inFlightFetch?.takeIf { it.siteId == siteId && it.request.isActive }?.request
                ?: appCoroutineScope.async {
                    statsRepository.fetchAnalyticsOrderDateType()
                        .onSuccess { save(siteId, it) }
                }.also { inFlightFetch = InFlightFetch(siteId, it) }
        }
        return request.await()
    }

    suspend fun update(orderDateType: WCAnalyticsOrderDateType): Result<WCAnalyticsOrderDateType> {
        val siteId = selectedSite.getIfExists()?.id
        return statsRepository.updateAnalyticsOrderDateType(orderDateType)
            .onSuccess { save(siteId, it) }
    }

    private suspend fun save(siteId: Int?, orderDateType: WCAnalyticsOrderDateType) {
        if (siteId != null && selectedSite.getIfExists()?.id == siteId) {
            analyticsUpdateDataStore.saveOrderDateType(orderDateType)
        }
    }

    private class InFlightFetch(
        val siteId: Int?,
        val request: Deferred<Result<WCAnalyticsOrderDateType>>
    )
}

internal fun String.withOrderDateType(orderDateType: WCAnalyticsOrderDateType?): String =
    orderDateType?.let { "$this-${it.value}" } ?: this
