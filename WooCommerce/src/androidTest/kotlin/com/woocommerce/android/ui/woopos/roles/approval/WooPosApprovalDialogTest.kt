package com.woocommerce.android.ui.woopos.roles.approval

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.pressBack
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosApprovalDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = mutableStateOf<WooPosApprovalState?>(approval(WooPosPINEntryStatus.Idle))
    private val events = mutableListOf<WooPosApprovalUIEvent>()

    @Test
    fun phone_showsTheSecurityPromptInASheet() {
        setContent(PHONE_SIZE)

        composeTestRule.onNode(hasText("Enter the Admin PIN") and isInsideSheet).assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Turning off PIN protection removes the PINs for this store on this device.") and isInsideSheet
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Approval required").assertDoesNotExist()
    }

    @Test
    fun shortPhoneWindow_showsTheSecurityPromptWithoutASheet() {
        setContent(SHORT_PHONE_SIZE)

        composeTestRule.onNodeWithText("Enter the Admin PIN").assertIsDisplayed()
        composeTestRule.onNode(isInsideSheet and hasText("Enter the Admin PIN")).assertDoesNotExist()
    }

    @Test
    fun keyReleasedWhileTheSheetCloses_isIgnored() {
        setContent(PHONE_SIZE)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithText("4").performTouchInput { down(center) }

        startClosing()
        composeTestRule.onNodeWithText("4").performTouchInput { up() }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertThat(events).containsExactly(WooPosApprovalUIEvent.DismissRequested)
    }

    @Test
    fun accessibilityClickWhileTheSheetCloses_isIgnored() {
        setContent(PHONE_SIZE)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        startClosing()
        composeTestRule.onNodeWithText("4").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertThat(events).containsExactly(WooPosApprovalUIEvent.DismissRequested)
    }

    @Test
    fun checkingStartedWhileTheSheetCloses_bringsTheSheetBack() {
        setContent(PHONE_SIZE)
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        startClosing()
        state.value = approval(WooPosPINEntryStatus.Checking)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        state.value = approval(WooPosPINEntryStatus.Incorrect)
        composeTestRule.waitForIdle()

        assertThat(events).isEmpty()
        composeTestRule.onNodeWithText("4").assertIsDisplayed()
    }

    private fun startClosing() {
        onView(isRoot()).inRoot(isDialog()).perform(pressBack())
        composeTestRule.mainClock.advanceTimeBy(HIDE_STARTED_MS)
        assertThat(events).isEmpty()
    }

    private fun approval(status: WooPosPINEntryStatus) =
        WooPosApprovalState(WooPosApprovalAction.DisablePINProtection, status)

    private fun setContent(size: DpSize) {
        val window = DeviceConfigurationOverride.ForcedSize(size) then
            DeviceConfigurationOverride.WindowSize(size) then
            DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED)
        composeTestRule.setContent {
            DeviceConfigurationOverride(window) {
                WooPosTheme {
                    WooPosApprovalDialog(state.value) {
                        events += it
                        if (it == WooPosApprovalUIEvent.DismissRequested) state.value = null
                    }
                }
            }
        }
    }

    private companion object {
        val isInsideSheet = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val PHONE_SIZE = DpSize(400.dp, 800.dp)
        val SHORT_PHONE_SIZE = DpSize(800.dp, 320.dp)
        const val HIDE_STARTED_MS = 64L
    }
}
