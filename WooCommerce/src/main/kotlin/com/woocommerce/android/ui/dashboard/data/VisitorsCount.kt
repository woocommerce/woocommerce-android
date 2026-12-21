package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.ui.analytics.ranges.NotSupportedGranularity
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.sumsVisitorsByInterval
import com.woocommerce.android.ui.analytics.ranges.visitorStatsGranularity
import com.woocommerce.android.ui.analytics.ranges.visitorSummaryStatsGranularity

internal suspend fun StatsRepository.fetchVisitorsCount(
    rangeSelection: StatsTimeRangeSelection,
    forced: Boolean
): Result<Int> = if (rangeSelection.sumsVisitorsByInterval) {
    fetchVisitorStats(
        range = rangeSelection.currentRange,
        granularity = rangeSelection.visitorStatsGranularity,
        forced = forced
    ).map { it.totalVisitors() }
} else {
    try {
        fetchTotalVisitorStats(
            date = rangeSelection.currentRange.end,
            granularity = rangeSelection.visitorSummaryStatsGranularity,
            forced = forced
        )
    } catch (e: NotSupportedGranularity) {
        Result.failure(e)
    }
}

internal fun Map<String, Int>.totalVisitors(): Int = values.sum()
