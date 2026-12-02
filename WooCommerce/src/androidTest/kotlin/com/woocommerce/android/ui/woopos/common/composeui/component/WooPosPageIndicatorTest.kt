package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosPageIndicatorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun readsCurrentPageAndPageCount() {
        composeTestRule.setContent {
            WooPosTheme { WooPosPageIndicator(pageCount = 3, currentPage = 1, onPageSelected = {}) }
        }

        composeTestRule.onNodeWithContentDescription("Page")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 of 3"))
    }

    @Test
    fun readsPageNameWithPosition() {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosPageIndicator(pageCount = 3, currentPage = 0, onPageSelected = {}, pageName = { "Welcome" })
            }
        }

        composeTestRule.onNodeWithContentDescription("Page")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Welcome, 1 of 3"))
    }

    @Test
    fun adjustingMovesOnePageInThatDirection() {
        val selectedPages = mutableListOf<Int>()
        composeTestRule.setContent {
            WooPosTheme {
                WooPosPageIndicator(pageCount = 2, currentPage = 0, onPageSelected = { selectedPages += it })
            }
        }

        composeTestRule.onNodeWithContentDescription("Page")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.05f) }

        assertThat(selectedPages).containsExactly(1)
    }

    @Test
    fun adjustingPastTheLastPageDoesNothing() {
        val selectedPages = mutableListOf<Int>()
        composeTestRule.setContent {
            WooPosTheme {
                WooPosPageIndicator(pageCount = 3, currentPage = 2, onPageSelected = { selectedPages += it })
            }
        }

        composeTestRule.onNodeWithContentDescription("Page")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }

        assertThat(selectedPages).isEmpty()
    }

    @Test
    fun dotsKeepTheExistingCompactSize() {
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box { WooPosPageIndicator(pageCount = 3, currentPage = 0, onPageSelected = {}) }
                }
            }
        }

        val bounds = composeTestRule.onNodeWithContentDescription("Page").getUnclippedBoundsInRoot()
        assertThat(bounds.right - bounds.left).isEqualTo(40.dp)
        assertThat(bounds.bottom - bounds.top).isEqualTo(8.dp)
    }

    @Test
    fun dotsKeepTheirSizeWhenTheAccessibleControlChangesThePage() {
        val page = mutableIntStateOf(0)
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box {
                        WooPosPageIndicator(
                            pageCount = 3,
                            currentPage = page.intValue,
                            onPageSelected = { page.intValue = it },
                        )
                    }
                }
            }
        }
        val indicator = composeTestRule.onNodeWithContentDescription("Page")
        val originalBounds = indicator.getUnclippedBoundsInRoot()
        assertThat(originalBounds.right - originalBounds.left).isEqualTo(40.dp)

        indicator.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }

        indicator.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 of 3"))
        assertThat(indicator.getUnclippedBoundsInRoot()).isEqualTo(originalBounds)
    }
}
