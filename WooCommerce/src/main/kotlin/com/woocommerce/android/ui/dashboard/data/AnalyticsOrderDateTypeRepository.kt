package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsOrderDateTypeRepository @Inject constructor(
    private val statsRepository: StatsRepository,
    private val selectedSite: SelectedSite
) {
    private val cachedTypes = MutableStateFlow<Map<Int, WCAnalyticsOrderDateType>>(emptyMap())

    fun observe(): Flow<WCAnalyticsOrderDateType?> =
        combine(selectedSite.observe(), cachedTypes) { site, types ->
            site?.let { types[it.id] }
        }.distinctUntilChanged()

    suspend fun fetch(): Result<WCAnalyticsOrderDateType> {
        val siteId = selectedSite.getIfExists()?.id
        return statsRepository.fetchAnalyticsOrderDateType()
            .onSuccess { cache(siteId, it) }
    }

    suspend fun update(orderDateType: WCAnalyticsOrderDateType): Result<WCAnalyticsOrderDateType> {
        val siteId = selectedSite.getIfExists()?.id
        return statsRepository.updateAnalyticsOrderDateType(orderDateType)
            .onSuccess { cache(siteId, it) }
    }

    private fun cache(siteId: Int?, orderDateType: WCAnalyticsOrderDateType) {
        if (siteId == null) return
        cachedTypes.update { it + (siteId to orderDateType) }
    }
}
