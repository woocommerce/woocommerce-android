package com.woocommerce.android.ui.dashboard.analytics

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.data.DashboardAnalyticsCustomDateRangeDataStore
import com.woocommerce.android.ui.dashboard.domain.GetSelectedDateRange
import com.woocommerce.android.util.CalendarHelper
import com.woocommerce.android.util.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class GetSelectedRangeForDashboardAnalytics @Inject constructor(
    private val rangeRepository: DashboardAnalyticsRangeRepository,
    appPrefs: AppPrefsWrapper,
    customDateRangeDataStore: DashboardAnalyticsCustomDateRangeDataStore,
    dateUtils: DateUtils,
    calendarHelper: CalendarHelper
) {
    private val delegate = object : GetSelectedDateRange(
        appPrefs,
        customDateRangeDataStore,
        dateUtils,
        calendarHelper
    ) {
        override fun getSelectedRange(): SelectionType = rangeRepository.getSelectionType()
    }

    operator fun invoke(): Flow<StatsTimeRangeSelection> = flow {
        rangeRepository.seedIfNeeded()
        emitAll(delegate())
    }
}
