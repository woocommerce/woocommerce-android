package com.woocommerce.android.e2e.screens.mystore

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.woocommerce.android.R
import com.woocommerce.android.e2e.helpers.util.Screen
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsTestTags

class TopPerformersComponent : Screen(R.id.dashboard_container) {
    override fun recover() {
        super.recover()
        clickOn(R.id.dashboard)
    }

    fun switchToStatsDashboardTodayTab(composeTestRule: ComposeTestRule): DashboardScreen {
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag(DashboardStatsTestTags.DASHBOARD_TOP_PERFORMERS_CARD)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithTag(DashboardStatsTestTags.DASHBOARD_TOP_PERFORMERS_CARD)
            .performScrollTo()

        switchToStatsDateRange(
            rootTag = DashboardStatsTestTags.DASHBOARD_TOP_PERFORMERS_CARD,
            dateRangeName = R.string.today,
            composeTestRule = composeTestRule
        )

        return DashboardScreen()
    }
}
