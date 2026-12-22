package com.woocommerce.android.background

import com.woocommerce.android.ui.dashboard.analytics.GetSelectedRangeForDashboardAnalytics
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class UpdateDashboardAnalyticsOnBackground @Inject constructor(
    private val featureFlagRepository: FeatureFlagRepository,
    private val updateAnalyticsDashboardRangeSelections: UpdateAnalyticsDashboardRangeSelections,
    private val getSelectedRangeForDashboardAnalytics: GetSelectedRangeForDashboardAnalytics,
    private val updateAnalyticsData: UpdateAnalyticsDataByRangeSelection
) {
    suspend operator fun invoke(): Result<Unit> {
        featureFlagRepository.awaitRemoteFlagsLoaded()
        if (!featureFlagRepository.isEnabled(FeatureFlag.ANALYTICS_CARDS_REDESIGN)) {
            return updateAnalyticsDashboardRangeSelections()
        }
        return updateAnalyticsData(
            selectedRange = getSelectedRangeForDashboardAnalytics().first(),
            forceCardUpdates = UpdateAnalyticsDataByRangeSelection.DASHBOARD_CARDS
        )
    }
}
