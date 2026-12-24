package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OrderDetailChromeAndStatesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `given loading state, when the delay passes, then the skeleton appears and is announced politely`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailLoadingState()
            }
        }
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.LOADING).assertCountEquals(0)

        composeTestRule.mainClock.advanceTimeBy(1_000L)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.LOADING)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}
