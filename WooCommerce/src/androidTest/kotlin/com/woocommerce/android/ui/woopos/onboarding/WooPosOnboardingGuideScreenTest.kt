package com.woocommerce.android.ui.woopos.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosOnboardingGuideScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var startSellingClicks = 0
    private var exitPosClicks = 0

    private fun setContent() {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosOnboardingGuideScreen(
                    onStartSellingClicked = { startSellingClicks++ },
                    onExitPosClicked = { exitPosClicks++ },
                )
            }
        }
    }

    @Test
    fun startSellingButtonCallsItsCallback() {
        setContent()

        composeTestRule.onNodeWithText("Start selling in person").performClick()

        assertThat(startSellingClicks).isEqualTo(1)
        assertThat(exitPosClicks).isEqualTo(0)
    }

    @Test
    fun exitPosButtonCallsItsCallback() {
        setContent()

        composeTestRule.onNodeWithText("Exit POS").performClick()

        assertThat(exitPosClicks).isEqualTo(1)
        assertThat(startSellingClicks).isEqualTo(0)
    }

    @Test
    fun pageIndicatorReadsTheStepTitle() {
        setContent()

        composeTestRule.onNodeWithContentDescription("Page")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Sell in person with Point of Sale, 1 of 3"
                )
            )
    }

    @Test
    fun adjustingThePageIndicatorShowsTheNextStep() {
        setContent()

        composeTestRule.onNodeWithContentDescription("Page")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }

        composeTestRule.onNodeWithContentDescription("Page")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "Same store, more ways to sell, 2 of 3"
                )
            )
    }
}
