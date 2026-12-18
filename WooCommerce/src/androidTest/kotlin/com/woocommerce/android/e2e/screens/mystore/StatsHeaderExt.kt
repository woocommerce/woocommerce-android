package com.woocommerce.android.e2e.screens.mystore

import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.woocommerce.android.e2e.helpers.util.Screen
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsTestTags

fun Screen.switchToStatsDateRange(
    rootTag: String,
    dateRangeName: Int,
    composeTestRule: ComposeTestRule
) {
    val dropdownButtonMatcher = hasTestTag(DashboardStatsTestTags.STATS_RANGE_DROPDOWN_BUTTON) and
        hasAnyAncestor(hasTestTag(rootTag))

    composeTestRule.waitUntil(timeoutMillis = 10_000) {
        composeTestRule.onAllNodes(dropdownButtonMatcher).fetchSemanticsNodes().isNotEmpty()
    }

    composeTestRule.onNode(dropdownButtonMatcher)
        .performScrollTo()
        .performClick()

    composeTestRule.waitUntil(
        timeoutMillis = 5000,
        condition = {
            composeTestRule.onNodeWithTag(DashboardStatsTestTags.STATS_RANGE_DROPDOWN_MENU)
                .isDisplayed()
        }
    )

    composeTestRule.onNodeWithTag(DashboardStatsTestTags.STATS_RANGE_DROPDOWN_MENU)
        .onChildren()
        .filterToOne(
            hasText(getTranslatedString(dateRangeName))
        )
        .performClick()
}
