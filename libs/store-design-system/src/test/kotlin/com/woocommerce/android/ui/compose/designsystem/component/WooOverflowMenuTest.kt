package com.woocommerce.android.ui.compose.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemTheme
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalArgumentException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WooOverflowMenuTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `given collapsed menu, when trigger is clicked, then content is shown`() {
        // GIVEN
        setMenuContent()
        composeTestRule.onNodeWithText(FIRST_ITEM).assertDoesNotExist()

        // WHEN
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // THEN
        composeTestRule.onNodeWithText(FIRST_ITEM).assertExists()
        composeTestRule.onNodeWithText(SECOND_ITEM).assertExists()
    }

    @Test
    fun `given expanded menu, when item is clicked, then callback runs and menu is dismissed`() {
        // GIVEN
        var selected: String? = null
        setMenuContent(onItemClick = { selected = it })
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SECOND_ITEM).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(selected).isEqualTo(SECOND_ITEM) }
        composeTestRule.onNodeWithText(SECOND_ITEM).assertDoesNotExist()
    }

    @Test
    fun `given disabled item, when rendered, then it is not enabled`() {
        // GIVEN
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenuItem(
                    text = FIRST_ITEM,
                    onClick = {},
                    enabled = false,
                )
            }
        }

        // THEN
        composeTestRule.onNodeWithText(FIRST_ITEM).assertIsNotEnabled()
    }

    @Test
    fun `given item with trailing icon, when rendered, then trailing content is shown`() {
        // GIVEN
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenuItem(
                    text = FIRST_ITEM,
                    onClick = {},
                    trailingIcon = { Text(text = TRAILING_CONTENT) },
                )
            }
        }

        // THEN
        composeTestRule.onNodeWithText(FIRST_ITEM).assertExists()
        composeTestRule.onNodeWithText(TRAILING_CONTENT).assertExists()
    }

    @Test
    fun `given blank item text, when rendered, then illegal argument is thrown`() {
        assertThatIllegalArgumentException().isThrownBy {
            composeTestRule.setContent {
                WooDesignSystemTheme {
                    WooOverflowMenuItem(text = " ", onClick = {})
                }
            }
        }
    }

    @Test
    fun `given item with subtitle, when rendered, then the clickable node holds label and subtitle`() {
        // GIVEN
        setItemContent(subtitle = SUBTITLE)

        // THEN
        composeTestRule
            .onNode(hasClickAction() and hasText(FIRST_ITEM) and hasText(SUBTITLE))
            .assertExists()
    }

    @Test
    fun `given selected item, when rendered, then it is a selected radio button`() {
        // GIVEN
        setItemContent(isSelected = true)

        // THEN
        composeTestRule
            .onNode(hasClickAction() and hasText(FIRST_ITEM))
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
    }

    @Test
    fun `given unselected choice item, when rendered, then it is not selected`() {
        // GIVEN
        setItemContent(isSelected = false)

        // THEN
        composeTestRule.onNode(hasClickAction() and hasText(FIRST_ITEM)).assertIsNotSelected()
    }

    @Test
    fun `given plain item, when rendered, then it has no selected state`() {
        // GIVEN
        setItemContent()

        // THEN
        composeTestRule
            .onNode(hasClickAction() and hasText(FIRST_ITEM))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    @Test
    fun `given blank subtitle, when rendered, then illegal argument is thrown`() {
        assertThatIllegalArgumentException().isThrownBy {
            setItemContent(subtitle = " ")
        }
    }

    @Test
    fun `given selected item with trailing icon, when rendered, then illegal argument is thrown`() {
        assertThatIllegalArgumentException().isThrownBy {
            composeTestRule.setContent {
                WooDesignSystemTheme {
                    WooOverflowMenuItem(
                        text = FIRST_ITEM,
                        onClick = {},
                        isSelected = true,
                        trailingIcon = { Text(text = TRAILING_CONTENT) },
                    )
                }
            }
        }
    }

    private fun setItemContent(subtitle: String? = null, isSelected: Boolean? = null) {
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenuItem(
                    text = FIRST_ITEM,
                    onClick = {},
                    subtitle = subtitle,
                    isSelected = isSelected,
                )
            }
        }
    }

    private fun setMenuContent(onItemClick: (String) -> Unit = {}) {
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenu(
                    trigger = { onClick ->
                        Text(text = TRIGGER, modifier = Modifier.clickable(onClick = onClick))
                    },
                ) { dismiss ->
                    listOf(FIRST_ITEM, SECOND_ITEM).forEach { item ->
                        WooOverflowMenuItem(
                            text = item,
                            onClick = {
                                dismiss()
                                onItemClick(item)
                            },
                            isDestructive = item == SECOND_ITEM,
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val TRIGGER = "More"
        const val FIRST_ITEM = "Duplicate"
        const val SECOND_ITEM = "Delete"
        const val TRAILING_CONTENT = "Selected"
        const val SUBTITLE = "Copies the product"
    }
}
