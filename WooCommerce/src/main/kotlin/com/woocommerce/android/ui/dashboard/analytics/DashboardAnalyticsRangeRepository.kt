package com.woocommerce.android.ui.dashboard.analytics

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.data.DashboardAnalyticsCustomDateRangeDataStore
import com.woocommerce.android.ui.dashboard.data.StatsCustomDateRangeDataStore
import com.woocommerce.commons.stats.StatsTimeRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DashboardAnalyticsRangeRepository @Inject constructor(
    private val appPrefs: AppPrefsWrapper,
    private val customDateRangeDataStore: DashboardAnalyticsCustomDateRangeDataStore,
    private val performanceCustomDateRangeDataStore: StatsCustomDateRangeDataStore
) {
    private val mutex = Mutex()

    fun getSelectionType(): SelectionType =
        runCatching {
            SelectionType.valueOf(appPrefs.getActiveDashboardAnalyticsRange())
        }.getOrDefault(SelectionType.TODAY)

    suspend fun seedIfNeeded() = mutex.withLock {
        if (appPrefs.getActiveDashboardAnalyticsRange().isNotEmpty()) return@withLock

        val performanceType = runCatching {
            SelectionType.valueOf(appPrefs.getActiveStoreStatsTab())
        }.getOrDefault(SelectionType.TODAY)

        val seededType = if (performanceType == SelectionType.CUSTOM) {
            val performanceRange = performanceCustomDateRangeDataStore.dateRange.first()
            if (performanceRange != null) {
                customDateRangeDataStore.updateDateRange(performanceRange)
                SelectionType.CUSTOM
            } else {
                SelectionType.TODAY
            }
        } else {
            performanceType
        }
        appPrefs.setActiveDashboardAnalyticsRange(seededType.name)
    }

    suspend fun setSelectionType(selectionType: SelectionType) = mutex.withLock {
        appPrefs.setActiveDashboardAnalyticsRange(selectionType.name)
    }

    suspend fun setCustomRange(range: StatsTimeRange) = mutex.withLock {
        customDateRangeDataStore.updateDateRange(range)
        appPrefs.setActiveDashboardAnalyticsRange(SelectionType.CUSTOM.name)
    }
}
