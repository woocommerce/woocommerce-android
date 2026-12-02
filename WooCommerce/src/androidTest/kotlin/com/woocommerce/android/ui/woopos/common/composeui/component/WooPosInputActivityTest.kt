package com.woocommerce.android.ui.woopos.common.composeui.component

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wordpress.android.fluxc.model.settings.CurrencyPosition
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
class WooPosInputActivityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun textEditsReportActivityWithoutAnActivityWindowTouch() {
        var interactions = 0
        composeTestRule.setContent {
            val activity = remember {
                object : Activity() {
                    override fun onUserInteraction() { interactions++ }
                }
            }
            var value by remember { mutableStateOf("") }
            WooPosTheme {
                CompositionLocalProvider(LocalActivity provides activity) {
                    WooPosInputField(
                        value = value,
                        onValueChange = { value = it },
                        textColor = MaterialTheme.colorScheme.onSurface,
                        fillWidth = true,
                    )
                }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.runOnIdle { interactions = 0 }

        composeTestRule.onNode(hasSetTextAction()).performTextInput("Refund reason")

        composeTestRule.runOnIdle { assertThat(interactions).isGreaterThan(0) }
    }

    @Test
    fun moneyEditsReportActivityWithoutAnActivityWindowTouch() {
        var interactions = 0
        composeTestRule.setContent {
            val activity = remember {
                object : Activity() {
                    override fun onUserInteraction() { interactions++ }
                }
            }
            var value by remember { mutableStateOf<BigDecimal?>(null) }
            WooPosTheme {
                CompositionLocalProvider(LocalActivity provides activity) {
                    WooPosMoneyInputField(
                        value = value,
                        onValueChange = { value = it },
                        currencySymbol = "$",
                        currencyPosition = CurrencyPosition.LEFT,
                        decimalSeparator = ".",
                        numberOfDecimals = 2,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        fillWidth = true,
                    )
                }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.runOnIdle { interactions = 0 }

        composeTestRule.onNode(hasSetTextAction()).performTextInput("1")

        composeTestRule.runOnIdle { assertThat(interactions).isGreaterThan(0) }
    }
}
