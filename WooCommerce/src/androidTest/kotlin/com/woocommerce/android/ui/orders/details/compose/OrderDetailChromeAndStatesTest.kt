package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.orders.details.OrderDetailToolbarUiState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OrderDetailChromeAndStatesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun givenNavigationIconShown_whenBackClicked_thenBackCallbackInvoked() {
        var backClicks = 0
        setToolbar(showNavigationIcon = true, onBack = { backClicks++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

        assertThat(backClicks).isEqualTo(1)
    }

    @Test
    fun givenTwoPaneMode_whenToolbarRendered_thenBackButtonHidden() {
        setToolbar(showNavigationIcon = false)

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.TOOLBAR)
            .assertCountEquals(1)
        composeTestRule.onAllNodes(hasContentDescription(context.getString(R.string.back)))
            .assertCountEquals(0)
    }

    @Test
    fun givenPreviousOrderEnabled_whenClicked_thenPreviousCallbackInvoked() {
        var previousClicks = 0
        setToolbar(onPrevious = { previousClicks++ })

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_PREVIOUS_ORDER, useUnmergedTree = true)
            .assertIsEnabled()
            .performClick()

        assertThat(previousClicks).isEqualTo(1)
    }

    @Test
    fun givenNextOrderEnabled_whenClicked_thenNextCallbackInvoked() {
        var nextClicks = 0
        setToolbar(onNext = { nextClicks++ })

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_NEXT_ORDER, useUnmergedTree = true)
            .performClick()

        assertThat(nextClicks).isEqualTo(1)
    }

    @Test
    fun givenOrderNavigationHidden_whenToolbarRendered_thenNavigationActionsHidden() {
        setToolbar(isOrderNavigationVisible = false)

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.TOOLBAR_PREVIOUS_ORDER, useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.TOOLBAR_NEXT_ORDER, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun givenEditEnabled_whenClicked_thenEditCallbackInvoked() {
        var editClicks = 0
        setToolbar(onEdit = { editClicks++ })

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_EDIT, useUnmergedTree = true)
            .assertIsEnabled()
            .performClick()

        assertThat(editClicks).isEqualTo(1)
    }

    @Test
    fun givenEditDisabled_whenToolbarRendered_thenEditActionIsNotEnabled() {
        setToolbar(isEditEnabled = false)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.TOOLBAR_EDIT, useUnmergedTree = true)
            .assertIsNotEnabled()
    }

    @Test
    fun givenToolbarWithTitle_whenRendered_thenTitleIsDisplayed() {
        setToolbar()

        composeTestRule.onNodeWithText(TOOLBAR_TITLE).assertIsDisplayed()
    }

    @Test
    fun givenLoadingState_whenDelayPasses_thenSkeletonAnnouncedPolitely() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailLoadingState()
            }
        }

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.LOADING).assertCountEquals(0)

        composeTestRule.mainClock.advanceTimeBy(LOADING_DELAY_TEST_MS)

        composeTestRule.onNodeWithTag(OrderDetailTestTags.LOADING)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun givenEmptyState_whenRendered_thenHeadingAndMessageShown() {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailEmptyState()
            }
        }

        composeTestRule.onNodeWithTag(OrderDetailTestTags.EMPTY).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_order_detail_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeTestRule.onNodeWithText(context.getString(R.string.empty_order_detail_message)).assertIsDisplayed()
    }

    @Test
    fun givenNoneState_whenRendered_thenBlankNodeExists() {
        composeTestRule.setContent {
            WooDesignSystemThemeWithBackground {
                OrderDetailNoOrderState()
            }
        }

        composeTestRule.onAllNodesWithTag(OrderDetailTestTags.NO_ORDER).assertCountEquals(1)
    }

    private fun setToolbar(
        showNavigationIcon: Boolean = true,
        isOrderNavigationVisible: Boolean = true,
        isEditEnabled: Boolean = true,
        onBack: () -> Unit = {},
        onPrevious: () -> Unit = {},
        onNext: () -> Unit = {},
        onEdit: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            ToolbarUnderTest(
                showNavigationIcon = showNavigationIcon,
                isOrderNavigationVisible = isOrderNavigationVisible,
                isEditEnabled = isEditEnabled,
                onBack = onBack,
                onPrevious = onPrevious,
                onNext = onNext,
                onEdit = onEdit,
            )
        }
    }

    @Composable
    private fun ToolbarUnderTest(
        showNavigationIcon: Boolean,
        isOrderNavigationVisible: Boolean,
        isEditEnabled: Boolean,
        onBack: () -> Unit,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
        onEdit: () -> Unit,
    ) {
        WooDesignSystemThemeWithBackground {
            OrderDetailTopAppBar(
                state = OrderDetailToolbarUiState(
                    title = TOOLBAR_TITLE,
                    isEditEnabled = isEditEnabled,
                    isOrderNavigationVisible = isOrderNavigationVisible,
                    isPreviousOrderEnabled = true,
                    isNextOrderEnabled = true,
                ),
                showNavigationIcon = showNavigationIcon,
                showDivider = false,
                callbacks = OrderDetailToolbarCallbacks(
                    onBackClicked = onBack,
                    onPreviousOrderClicked = onPrevious,
                    onNextOrderClicked = onNext,
                    onEditClicked = onEdit,
                ),
            )
        }
    }

    private companion object {
        const val TOOLBAR_TITLE = "Order #1234"
        const val LOADING_DELAY_TEST_MS = 1_000L
    }
}
