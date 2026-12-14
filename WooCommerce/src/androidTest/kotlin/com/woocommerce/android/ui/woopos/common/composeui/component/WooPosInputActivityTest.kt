package com.woocommerce.android.ui.woopos.common.composeui.component

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.R
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.coupons.edit.EditCouponScreen
import com.woocommerce.android.ui.coupons.edit.EditCouponTestTags
import com.woocommerce.android.ui.coupons.edit.EditCouponViewModel
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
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
    fun searchEditsReportActivityWithoutAnotherTouch() {
        var reports = 0
        val query = mutableStateOf("")
        val field = showSearch(query, onActivity = { reports++ })

        field.performTextInput("cap")

        composeTestRule.runOnIdle {
            assertThat(query.value).isEqualTo("cap")
            assertThat(reports).isEqualTo(1)
        }
    }

    @Test
    fun clearingSearchFromStateDoesNotReportActivity() {
        var reports = 0
        val query = mutableStateOf("cap")
        showSearch(query, onActivity = { reports++ })

        composeTestRule.runOnIdle { query.value = "" }

        composeTestRule.runOnIdle { assertThat(reports).isZero() }
    }

    @Test
    fun searchKeyboardActionReportsActivityWithoutChangingTheQuery() {
        var reports = 0
        val field = showSearch(mutableStateOf("cap"), onActivity = { reports++ })

        field.performImeAction()

        composeTestRule.runOnIdle { assertThat(reports).isEqualTo(1) }
    }

    private fun showSearch(query: MutableState<String>, onActivity: () -> Unit): SemanticsNodeInteraction {
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides onActivity) {
                    WooPosSearchInput(
                        state = WooPosSearchInputState.Open(
                            input = WooPosSearchInputState.Open.Input.Query(query.value, query.value.length),
                            isLoading = false,
                        ),
                        onEvent = { if (it is WooPosSearchUIEvent.Search) query.value = it.query },
                    )
                }
            }
        }
        return composeTestRule.onNode(hasSetTextAction()).performClick()
    }

    @Test
    fun couponCodeEditsReachTheHostingActivity() {
        verifyCouponInput(EditCouponTestTags.CODE_INPUT, "sale")
    }

    @Test
    fun couponAmountEditsReachTheHostingActivity() {
        verifyCouponInput(EditCouponTestTags.AMOUNT_INPUT, "5")
    }

    private fun verifyCouponInput(tag: String, input: String) {
        var reports = 0
        composeTestRule.setContent {
            val host = remember {
                object : Activity() {
                    override fun onUserInteraction() {
                        reports++
                    }
                }
            }
            CompositionLocalProvider(LocalActivity provides host) {
                LegacyWooThemeWithBackground {
                    EditCouponScreen(
                        viewState = EditCouponViewModel.ViewState(
                            couponDraft = Coupon.EMPTY,
                            amountUnit = "%",
                            hasChanges = false,
                            isSaving = false,
                            saveButtonText = R.string.coupon_edit_save_button,
                            screenTitle = stringResource(R.string.coupon_type_percent),
                        )
                    )
                }
            }
        }
        val field = composeTestRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))
        field.performClick()
        composeTestRule.runOnIdle { reports = 0 }

        field.performTextInput(input)

        composeTestRule.runOnIdle { assertThat(reports).isEqualTo(1) }
    }

    @Test
    fun textEditsReportActivityWithoutAnActivityWindowTouch() {
        var interactions = 0
        composeTestRule.setContent {
            var value by remember { mutableStateOf("") }
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides { interactions++ }) {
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
            var value by remember { mutableStateOf<BigDecimal?>(null) }
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides { interactions++ }) {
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
