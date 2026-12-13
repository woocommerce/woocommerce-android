package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset.offset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosEmptyScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun actionIsPinnedToTheBottomAndMessageIsCenteredAboveIt() {
        composeTestRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 600.dp))) {
                WooPosTheme {
                    WooPosEmptyScreen(
                        modifier = Modifier.fillMaxSize().testTag(WINDOW),
                        title = "Empty list",
                        message = "There are no items",
                        contentDescription = "Empty list illustration",
                        actionLabel = ACTION,
                        onActionClicked = {},
                    )
                }
            }
        }

        // THEN
        val action = composeTestRule.onNodeWithText(ACTION).assertIsDisplayed().getUnclippedBoundsInRoot()
        val window = composeTestRule.onNodeWithTag(WINDOW).getUnclippedBoundsInRoot()
        val image = composeTestRule.onNodeWithContentDescription("Empty list illustration").getUnclippedBoundsInRoot()
        val message = composeTestRule.onNodeWithText("There are no items").getUnclippedBoundsInRoot()
        val gapBelowAction = (window.bottom - action.bottom).value
        val gapAboveAction = (action.top - message.bottom).value
        assertThat(gapBelowAction).isGreaterThanOrEqualTo(0f).isLessThan(gapAboveAction)
        val messageCenter = (image.top + message.bottom) / 2
        val spaceAboveActionCenter = (window.top + action.top) / 2
        assertThat(messageCenter.value).isCloseTo(spaceAboveActionCenter.value, offset(CENTER_TOLERANCE_DP))
        composeTestRule.onNodeWithText("Empty list")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun longMessageScrollsWhileActionStaysPinned() {
        composeTestRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 600.dp))) {
                WooPosTheme {
                    WooPosEmptyScreen(
                        modifier = Modifier.fillMaxSize().testTag(WINDOW),
                        title = "Empty list",
                        message = LONG_MESSAGE,
                        contentDescription = "Empty list illustration",
                        actionLabel = ACTION,
                        onActionClicked = {},
                    )
                }
            }
        }
        val actionBefore = composeTestRule.onNodeWithText(ACTION).assertIsDisplayed().getUnclippedBoundsInRoot()
        val titleBefore = composeTestRule.onNodeWithText("Empty list").getUnclippedBoundsInRoot()

        // WHEN
        composeTestRule.onNodeWithText(LONG_MESSAGE).performTouchInput { swipeUp() }

        // THEN
        val actionAfter = composeTestRule.onNodeWithText(ACTION).assertIsDisplayed().getUnclippedBoundsInRoot()
        val titleAfter = composeTestRule.onNodeWithText("Empty list").getUnclippedBoundsInRoot()
        assertThat(actionAfter).isEqualTo(actionBefore)
        assertThat(titleAfter.top.value).isLessThan(titleBefore.top.value)
    }

    private companion object {
        const val WINDOW = "Empty state window"
        const val ACTION = "Get started"
        const val CENTER_TOLERANCE_DP = 2f
        val LONG_MESSAGE = "There are no items in this list yet. ".repeat(40)
    }
}
