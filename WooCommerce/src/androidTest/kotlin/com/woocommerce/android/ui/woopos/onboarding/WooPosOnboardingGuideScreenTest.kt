package com.woocommerce.android.ui.woopos.onboarding

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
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
    private var videoClicks = 0
    private var activityReports = 0
    private val viewedSteps = mutableListOf<WooPosOnboardingGuideStep>()

    private fun setContent(initialPage: Int = 0) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWooPosUserActivity provides { activityReports++ }) {
                WooPosTheme {
                    WooPosOnboardingGuideScreen(
                        initialPage = initialPage,
                        onStartSellingClicked = { startSellingClicks++ },
                        onExitPosClicked = { exitPosClicks++ },
                        onVideoClicked = { videoClicks++ },
                        onStepViewed = { viewedSteps += it },
                    )
                }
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
    fun theVideoIsNotShownOnTheLastStep() {
        setContent(initialPage = WooPosOnboardingGuideStep.entries.lastIndex)

        composeTestRule.onNodeWithContentDescription(SEE_HOW_IT_WORKS).assertDoesNotExist()
        composeTestRule.onNodeWithTag(VIDEO_THUMBNAIL_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun seeHowItWorksCallsTheVideoCallback() {
        setContent()

        composeTestRule.onNodeWithContentDescription(SEE_HOW_IT_WORKS).performClick()

        assertThat(videoClicks).isEqualTo(1)
    }

    @Test
    fun theThumbnailCallsTheVideoCallbackAndOpensTheVideo() {
        setContent()

        composeTestRule.onNodeWithTag(VIDEO_THUMBNAIL_TEST_TAG).performTouchInput { click() }

        composeTestRule.onNodeWithContentDescription(CLOSE).assertExists()
        assertThat(videoClicks).isEqualTo(1)
    }

    @Test
    fun seeHowItWorksOpensTheVideoAndCloseReportsActivityAndClosesIt() {
        setContent()

        composeTestRule.onNodeWithContentDescription(SEE_HOW_IT_WORKS).performClick()
        composeTestRule.onNodeWithContentDescription(CLOSE).performTouchInput { click() }

        composeTestRule.runOnIdle { assertThat(activityReports).isEqualTo(1) }
        composeTestRule.onNodeWithContentDescription(CLOSE).assertDoesNotExist()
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

    @Test
    fun theFirstStepIsReportedAsViewed() {
        setContent()

        composeTestRule.waitForIdle()

        assertThat(viewedSteps).containsExactly(WooPosOnboardingGuideStep.SellInPerson)
    }

    @Test
    fun movingToTheNextStepReportsItAsViewed() {
        setContent()

        composeTestRule.onNodeWithContentDescription("Page")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        composeTestRule.waitForIdle()

        assertThat(viewedSteps).containsExactly(
            WooPosOnboardingGuideStep.SellInPerson,
            WooPosOnboardingGuideStep.SameStore,
        )
    }

    private companion object {
        const val SEE_HOW_IT_WORKS = "See how it works: watch a video of a sale"
        const val CLOSE = "Close"
    }
}
