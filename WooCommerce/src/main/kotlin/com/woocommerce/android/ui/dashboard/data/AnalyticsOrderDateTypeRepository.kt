package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsOrderDateTypeRepository @Inject constructor(
    private val statsRepository: StatsRepository,
    private val selectedSite: SelectedSite,
    private val analyticsUpdateDataStore: AnalyticsUpdateDataStore
) {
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
        return statsRepository.fetchAnalyticsOrderDateType()
            .onSuccess { save(siteId, it) }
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
}

internal fun String.withOrderDateType(orderDateType: WCAnalyticsOrderDateType?): String =
    orderDateType?.let { "$this-${it.value}" } ?: this
