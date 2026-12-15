package com.woocommerce.android.ui.woopos.common.composeui.component

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.model.Coupon
import com.woocommerce.android.ui.common.texteditor.SimpleTextEditorScreen
import com.woocommerce.android.ui.common.texteditor.SimpleTextEditorStrategy
import com.woocommerce.android.ui.compose.component.LocalDatePickerDialog
import com.woocommerce.android.ui.compose.component.UserInteractionListener
import com.woocommerce.android.ui.compose.component.WCSearchField
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.coupons.edit.EditCouponScreen
import com.woocommerce.android.ui.coupons.edit.EditCouponTestTags
import com.woocommerce.android.ui.coupons.edit.EditCouponViewModel
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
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
    fun searchSelectionDoesNotRestartTheTimer() {
        var reports = 0
        val field = showSearch(mutableStateOf("cap"), onActivity = { reports++ })

        field.performTextInputSelection(TextRange(0, 2))

        composeTestRule.runOnIdle { assertThat(reports).isZero() }
    }

    @Test
    fun couponCodeEditsReachTheHostingActivity() {
        val coupon = editCoupon(EditCouponTestTags.CODE_INPUT, "SALE")

        assertThat(coupon.code).isEqualTo("sale")
    }

    @Test
    fun couponAmountEditsReachTheHostingActivity() {
        val coupon = editCoupon(EditCouponTestTags.AMOUNT_INPUT, "5")

        assertThat(coupon.amount).isEqualByComparingTo(BigDecimal("5"))
    }

    @Test
    fun couponDescriptionEditsReachTheHostingActivity() {
        checkCouponEdit("discount") { value, onChange ->
            SimpleTextEditorScreen(
                screenTitle = "",
                text = value,
                hint = "",
                strategy = SimpleTextEditorStrategy.SEND_RESULT_ON_CONFIRMATION,
                onTextChanged = onChange,
                onDonePressed = {},
                onBackPressed = {},
            )
        }
    }

    @Test
    fun couponCategorySearchEditsReachTheHostingActivity() {
        checkCouponEdit("sale") { value, onChange ->
            WCSearchField(value = value, onValueChange = onChange)
        }
    }

    private fun checkCouponEdit(
        input: String,
        content: @Composable (String, (String) -> Unit) -> Unit,
    ) {
        var value by mutableStateOf("")
        showCouponContent { content(value) { value = it } }
        val field = composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.runOnIdle { couponInteractions = 0 }

        field.performTextInput(input)

        val reportsAfterEdit = composeTestRule.runOnIdle {
            assertThat(value).isEqualTo(input)
            assertThat(couponInteractions).isGreaterThan(0)
            couponInteractions
        }
        field.performTextInputSelection(TextRange(0, 2))

        composeTestRule.runOnIdle { assertThat(couponInteractions).isEqualTo(reportsAfterEdit) }
    }

    @Test
    fun couponSearchReportsImeDoneWithoutAnEdit() {
        showCouponContent {
            WCSearchField(
                value = "sale",
                onValueChange = {},
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }

        composeTestRule.onNode(hasSetTextAction()).performClick().performImeAction()

        assertInteraction()
    }

    @Test
    fun dialogReportsTouchesWithoutConsumingTheClick() {
        checkWindowTouch { content -> WooPosDialog(onDismissRequest = {}, content = content) }
    }

    @Test
    fun dropdownReportsTouchesWithoutConsumingTheClick() {
        checkWindowTouch { content ->
            WooPosDropdownMenu(expanded = true, onDismissRequest = {}) { content() }
        }
    }

    @Test
    fun bottomSheetReportsTouchesWithoutConsumingTheClick() {
        checkWindowTouch { content ->
            WooPosBottomSheet(isVisible = true, onDismissRequest = {}) { content() }
        }
    }

    private fun checkWindowTouch(window: @Composable (@Composable () -> Unit) -> Unit) {
        var reports = 0
        var clicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides { reports++ }) {
                    window {
                        Box(Modifier.size(WooPosSpacing.XLarge.value).testTag("target").clickable { clicks++ })
                    }
                }
            }
        }
        composeTestRule.runOnIdle { assertThat(reports).isZero() }

        composeTestRule.onNode(hasTestTag("target")).performTouchInput { click() }

        composeTestRule.runOnIdle {
            assertThat(reports).isEqualTo(1)
            assertThat(clicks).isEqualTo(1)
        }
    }

    @Test
    fun couponExpiryDialogReportsTouches() {
        showCouponContent { LocalDatePickerDialog(null, {}, {}) }
        val cancel = InstrumentationRegistry.getInstrumentation().targetContext.getString(android.R.string.cancel)

        composeTestRule.onNodeWithText(cancel, ignoreCase = true).performTouchInput { click() }

        assertInteraction()
    }

    private var couponInteractions = 0

    private fun showCouponContent(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val host = remember {
                object : Activity(), UserInteractionListener {
                    override fun onUserInteraction() {
                        couponInteractions++
                    }
                }
            }
            CompositionLocalProvider(LocalActivity provides host) {
                LegacyWooThemeWithBackground { content() }
            }
        }
    }

    private fun assertInteraction() {
        composeTestRule.runOnIdle { assertThat(couponInteractions).isEqualTo(1) }
    }

    private fun editCoupon(tag: String, input: String): Coupon {
        var draft by mutableStateOf(Coupon.EMPTY)
        showCouponContent {
            EditCouponScreen(
                viewState = EditCouponViewModel.ViewState(
                    couponDraft = draft,
                    amountUnit = "%",
                    hasChanges = false,
                    isSaving = false,
                    saveButtonText = R.string.coupon_edit_save_button,
                    screenTitle = stringResource(R.string.coupon_type_percent),
                ),
                onCouponCodeChanged = { draft = draft.copy(code = it) },
                onAmountChanged = { draft = draft.copy(amount = it) },
            )
        }
        val field = composeTestRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))
        field.performClick()
        composeTestRule.runOnIdle { couponInteractions = 0 }

        field.performTextInput(input)

        return composeTestRule.runOnIdle {
            assertThat(couponInteractions).isGreaterThan(0)
            draft
        }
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
