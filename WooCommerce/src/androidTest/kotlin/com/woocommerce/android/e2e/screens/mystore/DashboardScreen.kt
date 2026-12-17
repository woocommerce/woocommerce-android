package com.woocommerce.android.e2e.screens.mystore

import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.Espresso
import androidx.test.espresso.assertion.ViewAssertions
import androidx.test.espresso.matcher.ViewMatchers
import com.woocommerce.android.R
import com.woocommerce.android.e2e.helpers.util.Screen
import com.woocommerce.android.e2e.helpers.util.StatsSummaryData
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsTestTags
import org.hamcrest.Matcher
import org.hamcrest.Matchers
import org.json.JSONArray

class DashboardScreen : Screen(R.id.dashboard_container) {
    val stats = StatsComponent()
    val topPerformers = TopPerformersComponent()

    fun tapChartMiddle(): DashboardScreen {
        scrollTo(R.id.chart)
        clickOn(R.id.chart)
        return this
    }

    fun assertStatsSummary(summary: StatsSummaryData): DashboardScreen {
        val statsRowView = Espresso.onView(
            Matchers.allOf(
                // Assert there's a Stats container element
                ViewMatchers.withId(R.id.stats_view_row),

                ViewMatchers.hasDescendant(displayedValue(R.id.totalRevenueTextView, summary.revenue)),

                ViewMatchers.hasDescendant(
                    Matchers.allOf(
                        ViewMatchers.withId(R.id.orders_layout),
                        ViewMatchers.hasDescendant(
                            Matchers.allOf(
                                ViewMatchers.withId(R.id.ordersLabel),
                                ViewMatchers.withText(R.string.dashboard_stats_paid_orders),
                                ViewMatchers.isDisplayed()
                            )
                        ),
                        ViewMatchers.hasDescendant(displayedValue(R.id.ordersValueTextView, summary.orders))
                    )
                ),

                // Same as above but for Visitors
                ViewMatchers.hasDescendant(
                    Matchers.allOf(
                        ViewMatchers.withId(R.id.visitorsLabelTextview),
                        ViewMatchers.withText(R.string.dashboard_stats_visitors),
                        ViewMatchers.hasSibling(displayedValue(R.id.visitorsValueTextview, summary.visitors))
                    )
                ),

                // Same as above but for Conversion
                ViewMatchers.hasDescendant(
                    Matchers.allOf(
                        ViewMatchers.withId(R.id.conversionLabelTextView),
                        ViewMatchers.withText(R.string.dashboard_stats_conversion),
                        ViewMatchers.hasSibling(displayedValue(R.id.conversionValueTextView, summary.conversion))
                    )
                ),
            )
        )
        // Espresso polls until the selected tab's values settle, instead of relying on Compose idling
        waitForElementToBeDisplayed(statsRowView)
        statsRowView.check(ViewAssertions.matches(ViewMatchers.isDisplayed()))

        return this
    }

    private fun displayedValue(valueId: Int, value: String): Matcher<View> = Matchers.allOf(
        ViewMatchers.withId(valueId),
        ViewMatchers.withText(value),
        ViewMatchers.isDisplayed()
    )

    fun assertTopPerformers(
        topPerformersJSONArray: JSONArray,
        composeTestRule: ComposeTestRule
    ): DashboardScreen {
        composeTestRule.onNodeWithTag(DashboardStatsTestTags.DASHBOARD_TOP_PERFORMERS_CARD)
            .assertIsDisplayed()

        for (i in 0 until topPerformersJSONArray.length()) {
            val innerArray = topPerformersJSONArray.getJSONArray(i)
            val topPerformerName = innerArray.getJSONObject(0).getString("value")
            val topPerformerSales = innerArray.getJSONObject(2).getString("value")

            composeTestRule.assertTextIsDisplayed(topPerformerName)
            composeTestRule.assertTextIsDisplayed("Net sales: $$topPerformerSales.00")
        }

        return this
    }

    private fun ComposeTestRule.assertTextIsDisplayed(text: String) {
        waitUntil(timeoutMillis = 10_000) {
            onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        scrollToNodeThatMatches(hasText(text), requireFullVisibility = false)
        onNodeWithText(text).assertIsDisplayed()
    }
}
