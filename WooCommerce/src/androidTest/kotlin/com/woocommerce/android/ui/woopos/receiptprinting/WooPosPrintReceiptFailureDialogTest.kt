package com.woocommerce.android.ui.woopos.receiptprinting

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosPrintReceiptFailureDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val retry = InstrumentationRegistry.getInstrumentation().targetContext
        .getString(R.string.woopos_print_receipt_failure_retry_button)

    @Test
    fun dialogSlidesInWhenItAppears() {
        // GIVEN
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            WooPosTheme {
                WooPosPrintReceiptFailureDialog(
                    failure = WooPosPrintReceiptFailure.PaperEmpty,
                    onActionSelected = {},
                    onDismiss = {},
                )
            }
        }

        // WHEN
        composeTestRule.mainClock.advanceTimeBy(100)
        val enteringTop = composeTestRule.onNodeWithText(retry).getUnclippedBoundsInRoot().top
        composeTestRule.mainClock.advanceTimeBy(1_000)

        // THEN
        val settledTop = composeTestRule.onNodeWithText(retry).assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertThat(enteringTop.value).isGreaterThan(settledTop.value)
    }
}
