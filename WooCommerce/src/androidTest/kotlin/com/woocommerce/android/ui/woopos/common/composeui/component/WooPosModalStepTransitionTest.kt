package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosModalStepTransitionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val step = mutableStateOf(FIRST)
    private val clicks = mutableListOf<String>()

    @Test
    fun stepChanges_bothStepsAreVisibleInTheMiddle() {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosModalStepTransition(step = step.value, label = "test", modifier = Modifier.testTag(TAG)) {
                    val color = if (it == FIRST) Color.Black else Color.Blue
                    Box(Modifier.size(WooPosComponentSize.Large.value).background(color))
                }
            }
        }
        composeTestRule.mainClock.autoAdvance = false

        for (target in listOf(SECOND, FIRST)) {
            step.value = target
            composeTestRule.mainClock.advanceTimeBy(MID_STEP_MS)

            val pixel = composeTestRule.onNodeWithTag(TAG).captureToImage().toPixelMap()[10, 10]
            assertThat(pixel.red).isLessThan(BLANK_THRESHOLD)
            composeTestRule.mainClock.advanceTimeBy(AFTER_STEP_MS)
        }
    }

    @Test
    fun leavingStep_ignoresTaps() {
        showButtons()
        val center = Offset(20f, 20f)
        composeTestRule.mainClock.autoAdvance = false

        step.value = SECOND
        composeTestRule.mainClock.advanceTimeBy(MID_STEP_MS)
        composeTestRule.onNodeWithTag(TAG).performTouchInput { click(center) }
        composeTestRule.mainClock.advanceTimeBy(AFTER_STEP_MS)

        assertThat(clicks).doesNotContain(FIRST)
    }

    @Test
    fun leavingStep_ignoresKeys() {
        showButtons()
        composeTestRule.onNodeWithText(FIRST).requestFocus()
        composeTestRule.mainClock.autoAdvance = false

        step.value = SECOND
        composeTestRule.mainClock.advanceTimeBy(MID_STEP_MS)
        composeTestRule.onNodeWithTag(TAG).performKeyInput { pressKey(Key.Enter) }
        composeTestRule.mainClock.advanceTimeBy(AFTER_STEP_MS)

        assertThat(clicks).doesNotContain(FIRST)
    }

    @Test
    fun goingBackDuringTheTransition_firstStepWorksAgain() {
        showButtons()
        composeTestRule.mainClock.autoAdvance = false
        step.value = SECOND
        composeTestRule.mainClock.advanceTimeBy(MID_STEP_MS)

        step.value = FIRST
        composeTestRule.mainClock.advanceTimeBy(AFTER_STEP_MS)
        composeTestRule.onNodeWithText(FIRST).performTouchInput { click() }
        composeTestRule.mainClock.advanceTimeBy(AFTER_STEP_MS)

        assertThat(clicks).containsExactly(FIRST)
    }

    private fun showButtons() {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosModalStepTransition(step = step.value, label = "test", modifier = Modifier.testTag(TAG)) {
                    Column {
                        if (it == SECOND) Box(Modifier.size(WooPosComponentSize.XXLarge.value))
                        WooPosButton(text = it, onClick = { clicks += it })
                    }
                }
            }
        }
    }

    private companion object {
        const val FIRST = "First"
        const val SECOND = "Second"
        const val TAG = "steps"
        const val MID_STEP_MS = 80L
        const val AFTER_STEP_MS = 1_000L
        const val BLANK_THRESHOLD = 0.5f
    }
}
