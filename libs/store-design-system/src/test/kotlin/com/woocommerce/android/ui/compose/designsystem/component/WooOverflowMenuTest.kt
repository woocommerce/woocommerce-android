package com.woocommerce.android.ui.compose.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.pressBack
import androidx.test.espresso.matcher.RootMatchers.withDecorView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withClassName
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemTheme
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalArgumentException
import org.hamcrest.Matchers.endsWith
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

    @Test
    fun `given open menu, when rendered, then submenu row shows and its options are hidden`() {
        // GIVEN
        setSubmenuContent()

        // WHEN
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // THEN
        composeTestRule
            .onNode(hasClickAction() and hasText(SUBMENU) and hasText(SUBMENU_SUBTITLE))
            .assertExists()
        composeTestRule.onNodeWithText(FIRST_ITEM).assertExists()
        composeTestRule.onNodeWithText(FIRST_OPTION).assertDoesNotExist()
        composeTestRule.onNodeWithText(SECOND_OPTION).assertDoesNotExist()
    }

    @Test
    fun `given open menu, when the submenu row is clicked, then header and options show and siblings hide`() {
        // GIVEN
        setSubmenuContent()
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SUBMENU).performClick()

        // THEN
        composeTestRule.onNodeWithText(SUBMENU).assertExists()
        composeTestRule.onNodeWithText(SUBMENU_SUBTITLE).assertDoesNotExist()
        composeTestRule.onNode(hasClickAction() and hasText(FIRST_OPTION)).assertIsSelected()
        composeTestRule.onNode(hasClickAction() and hasText(SECOND_OPTION)).assertIsNotSelected()
        composeTestRule.onNodeWithText(FIRST_ITEM).assertDoesNotExist()
    }

    @Test
    fun `given open submenu, when rendered, then the header is a heading with no click action`() {
        // GIVEN
        setSubmenuContent()
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SUBMENU).performClick()

        // THEN
        composeTestRule
            .onNodeWithText(SUBMENU)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assert(hasClickAction().not())
    }

    @Test
    fun `given open submenu, when an option is clicked, then callback runs and the popup closes`() {
        // GIVEN
        var selected: String? = null
        setSubmenuContent(onOptionClick = { selected = it })
        composeTestRule.onNodeWithText(TRIGGER).performClick()
        composeTestRule.onNodeWithText(SUBMENU).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SECOND_OPTION).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(selected).isEqualTo(SECOND_OPTION) }
        composeTestRule.onNodeWithText(SECOND_OPTION).assertDoesNotExist()
        composeTestRule.onNodeWithText(SUBMENU).assertDoesNotExist()
    }

    @Test
    fun `given open submenu, when back is pressed and the menu is reopened, then the top level shows`() {
        // GIVEN
        setSubmenuContent()
        composeTestRule.onNodeWithText(TRIGGER).performClick()
        composeTestRule.onNodeWithText(SUBMENU).performClick()

        // WHEN
        pressBackOnPopup()
        composeTestRule.onNodeWithText(FIRST_OPTION).assertDoesNotExist()
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // THEN
        composeTestRule.onNodeWithText(SUBMENU_SUBTITLE).assertExists()
        composeTestRule.onNodeWithText(FIRST_ITEM).assertExists()
        composeTestRule.onNodeWithText(FIRST_OPTION).assertDoesNotExist()
    }

    @Test
    fun `given submenu row, when rendered, then its role is drop-down list`() {
        // GIVEN
        setSubmenuContent()

        // WHEN
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // THEN
        composeTestRule
            .onNode(hasClickAction() and hasText(SUBMENU))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
    }

    @Test
    fun `given blank submenu text, when rendered, then illegal argument is thrown`() {
        assertThatIllegalArgumentException().isThrownBy {
            composeTestRule.setContent {
                WooDesignSystemTheme {
                    WooOverflowSubmenuItem(text = " ") {}
                }
            }
        }
    }

    @Test
    fun `given two submenus, when the second is opened, then only its options show`() {
        // GIVEN
        setTwoSubmenuContent(secondSubmenuText = SECOND_SUBMENU)
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SECOND_SUBMENU).performClick()

        // THEN
        composeTestRule.onNodeWithText(SECOND_SUBMENU).assertExists()
        composeTestRule.onNodeWithText(THIRD_OPTION).assertExists()
        composeTestRule.onNodeWithText(FOURTH_OPTION).assertExists()
        composeTestRule.onNodeWithText(SUBMENU).assertDoesNotExist()
        composeTestRule.onNodeWithText(FIRST_OPTION).assertDoesNotExist()
        composeTestRule.onNodeWithText(SECOND_OPTION).assertDoesNotExist()
    }

    @Test
    fun `given two submenus with the same text and different keys, when one is opened, then only its options show`() {
        // GIVEN
        setTwoSubmenuContent(
            secondSubmenuText = SUBMENU,
            firstSubmenuKey = FIRST_SUBMENU_KEY,
            secondSubmenuKey = SECOND_SUBMENU_KEY,
        )
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // WHEN
        composeTestRule.onNodeWithText(SECOND_SUBMENU_SUBTITLE).performClick()

        // THEN
        composeTestRule.onAllNodesWithText(SUBMENU).assertCountEquals(1)
        composeTestRule.onNodeWithText(THIRD_OPTION).assertExists()
        composeTestRule.onNodeWithText(FOURTH_OPTION).assertExists()
        composeTestRule.onNodeWithText(FIRST_OPTION).assertDoesNotExist()
        composeTestRule.onNodeWithText(SECOND_OPTION).assertDoesNotExist()
    }

    @Test
    fun `given submenu nested in another submenu, when the outer submenu is opened, then illegal argument is thrown`() {
        // GIVEN
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenu(
                    trigger = { onClick ->
                        Text(text = TRIGGER, modifier = Modifier.clickable(onClick = onClick))
                    },
                ) {
                    WooOverflowSubmenuItem(text = SUBMENU) {
                        WooOverflowSubmenuItem(text = NESTED_SUBMENU) {}
                    }
                }
            }
        }
        composeTestRule.onNodeWithText(TRIGGER).performClick()

        // THEN
        assertThatIllegalArgumentException().isThrownBy {
            composeTestRule.onNodeWithText(SUBMENU).performClick()
            composeTestRule.waitForIdle()
        }.withMessage("WooOverflowSubmenuItem can't be nested in another submenu")
    }

    private fun pressBackOnPopup() {
        composeTestRule.waitForIdle()
        onView(isRoot())
            .inRoot(withDecorView(withClassName(endsWith("PopupLayout"))))
            .perform(pressBack())
    }

    private fun setSubmenuContent(onOptionClick: (String) -> Unit = {}) {
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenu(
                    trigger = { onClick ->
                        Text(text = TRIGGER, modifier = Modifier.clickable(onClick = onClick))
                    },
                ) { dismiss ->
                    WooOverflowSubmenuItem(text = SUBMENU, subtitle = SUBMENU_SUBTITLE) {
                        listOf(FIRST_OPTION, SECOND_OPTION).forEach { option ->
                            WooOverflowMenuItem(
                                text = option,
                                onClick = {
                                    dismiss()
                                    onOptionClick(option)
                                },
                                isSelected = option == FIRST_OPTION,
                            )
                        }
                    }
                    WooOverflowMenuItem(text = FIRST_ITEM, onClick = dismiss)
                }
            }
        }
    }

    private fun setTwoSubmenuContent(
        secondSubmenuText: String,
        firstSubmenuKey: String = SUBMENU,
        secondSubmenuKey: String = secondSubmenuText,
    ) {
        composeTestRule.setContent {
            WooDesignSystemTheme {
                WooOverflowMenu(
                    trigger = { onClick ->
                        Text(text = TRIGGER, modifier = Modifier.clickable(onClick = onClick))
                    },
                ) { dismiss ->
                    WooOverflowSubmenuItem(text = SUBMENU, subtitle = SUBMENU_SUBTITLE, key = firstSubmenuKey) {
                        listOf(FIRST_OPTION, SECOND_OPTION).forEach { option ->
                            WooOverflowMenuItem(text = option, onClick = dismiss)
                        }
                    }
                    WooOverflowSubmenuItem(
                        text = secondSubmenuText,
                        subtitle = SECOND_SUBMENU_SUBTITLE,
                        key = secondSubmenuKey,
                    ) {
                        listOf(THIRD_OPTION, FOURTH_OPTION).forEach { option ->
                            WooOverflowMenuItem(text = option, onClick = dismiss)
                        }
                    }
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
        const val SUBMENU = "Updates"
        const val SUBMENU_SUBTITLE = "How often data updates"
        const val FIRST_OPTION = "Scheduled"
        const val SECOND_OPTION = "Immediately"
        const val NESTED_SUBMENU = "Frequency"
        const val SECOND_SUBMENU = "Order date type"
        const val SECOND_SUBMENU_SUBTITLE = "What counts as order date"
        const val THIRD_OPTION = "Paid orders"
        const val FOURTH_OPTION = "Placed orders"
        const val FIRST_SUBMENU_KEY = "updates"
        const val SECOND_SUBMENU_KEY = "order_date_type"
    }
}
