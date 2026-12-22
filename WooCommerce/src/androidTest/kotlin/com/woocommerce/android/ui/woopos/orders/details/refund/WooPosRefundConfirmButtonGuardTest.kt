package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosRefundConfirmButtonGuardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun givenConfirmStepWasLeft_whenItOpensAgain_thenTheButtonIsDisabledForTheGuardTimeAgain() {
        // GIVEN
        val isConfirmStep = mutableStateOf(true)
        val shown = mutableListOf<WooPosButtonState>()
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val buttonState by rememberConfirmButtonState(isConfirmStep.value)
            if (isConfirmStep.value) shown += buttonState
        }
        composeTestRule.mainClock.advanceTimeBy(600)
        assertThat(shown).containsExactly(WooPosButtonState.DISABLED, WooPosButtonState.ENABLED)
        composeTestRule.runOnUiThread { isConfirmStep.value = false }
        composeTestRule.mainClock.advanceTimeBy(100)
        shown.clear()

        // WHEN
        composeTestRule.runOnUiThread { isConfirmStep.value = true }
        composeTestRule.mainClock.advanceTimeBy(400)

        // THEN
        assertThat(shown).containsOnly(WooPosButtonState.DISABLED)
        composeTestRule.mainClock.advanceTimeBy(200)
        assertThat(shown.last()).isEqualTo(WooPosButtonState.ENABLED)
    }
}
