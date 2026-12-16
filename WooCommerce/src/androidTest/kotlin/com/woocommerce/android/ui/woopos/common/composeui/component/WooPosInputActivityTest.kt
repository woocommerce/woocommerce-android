package com.woocommerce.android.ui.woopos.common.composeui.component

import android.app.Activity
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.modifier.LocalWooPosUserActivity
import kotlinx.coroutines.awaitCancellation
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

    private var activityReports = 0

    @Test
    fun searchEditsReportActivityWithoutAnotherTouch() {
        val query = mutableStateOf("")
        val field = showSearch(query)

        field.performTextInput("cap")

        composeTestRule.runOnIdle {
            assertThat(query.value).isEqualTo("cap")
            assertThat(activityReports).isEqualTo(1)
        }
    }

    @Test
    fun clearingSearchFromStateDoesNotReportActivity() {
        val query = mutableStateOf("cap")
        showSearch(query)

        composeTestRule.runOnIdle { query.value = "" }

        composeTestRule.runOnIdle { assertThat(activityReports).isZero() }
    }

    @Test
    fun searchKeyboardActionReportsActivityWithoutChangingTheQuery() {
        val events = mutableListOf<WooPosSearchUIEvent.Search>()
        val field = showSearch(mutableStateOf("cap")) { events.add(it) }

        field.performImeAction()

        composeTestRule.runOnIdle {
            assertThat(activityReports).isEqualTo(1)
            assertThat(events).containsExactly(WooPosSearchUIEvent.Search("cap", 3))
        }
    }

    private fun showSearch(
        query: MutableState<String>,
        onSearch: (WooPosSearchUIEvent.Search) -> Unit = { query.value = it.query },
    ): SemanticsNodeInteraction {
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides { activityReports++ }) {
                    WooPosSearchInput(
                        state = WooPosSearchInputState.Open(
                            input = WooPosSearchInputState.Open.Input.Query(query.value, query.value.length),
                            isLoading = false,
                        ),
                        onEvent = { if (it is WooPosSearchUIEvent.Search) onSearch(it) },
                    )
                }
            }
        }
        return composeTestRule.onNode(hasSetTextAction()).performClick()
    }

    @Test
    fun searchSelectionDoesNotRestartTheTimer() {
        val field = showSearch(mutableStateOf("cap"))

        field.performTextInputSelection(TextRange(0, 2))

        composeTestRule.runOnIdle { assertThat(activityReports).isZero() }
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
                strategy = SimpleTextEditorStrategy.SEND_RESULT_ON_NAVIGATE_BACK,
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
        composeTestRule.runOnIdle { activityReports = 0 }

        field.performTextInput(input)

        val reportsAfterEdit = composeTestRule.runOnIdle {
            assertThat(value).isEqualTo(input)
            assertThat(activityReports).isGreaterThan(0)
            activityReports
        }
        field.performTextInputSelection(TextRange(0, 2))

        composeTestRule.runOnIdle { assertThat(activityReports).isEqualTo(reportsAfterEdit) }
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
    fun couponSearchReportsDoneAndRunsTheCustomAction() {
        var doneCount = 0
        showCouponContent {
            WCSearchField(
                value = "sale",
                onValueChange = {},
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { doneCount++ }),
            )
        }

        composeTestRule.onNode(hasSetTextAction()).performClick().performImeAction()

        composeTestRule.runOnIdle {
            assertThat(activityReports).isEqualTo(1)
            assertThat(doneCount).isEqualTo(1)
        }
    }

    @Test
    fun dialogReportsTouchesWithoutConsumingTheClick() {
        checkWindowTouch { content ->
            WooPosDialog(onDismissRequest = {}, dismissOnBackPress = true, content = content)
        }
    }

    @Test
    fun dropdownReportsTouchesWithoutConsumingTheClick() {
        checkWindowTouch { content ->
            WooPosDropdownMenu(expanded = true, onDismissRequest = {}) { content() }
        }
    }

    private fun checkWindowTouch(window: @Composable (@Composable () -> Unit) -> Unit) {
        var clicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosUserActivity provides { activityReports++ }) {
                    window { WooPosButton(text = "target") { clicks++ } }
                }
            }
        }
        composeTestRule.runOnIdle { assertThat(activityReports).isZero() }

        composeTestRule.onNodeWithText("target").performTouchInput { click() }

        composeTestRule.runOnIdle {
            assertThat(activityReports).isEqualTo(1)
            assertThat(clicks).isEqualTo(1)
        }
    }

    @Test
    fun couponExpiryDialogReportsTouches() {
        var dismissals = 0
        showCouponContent { LocalDatePickerDialog(null, {}, { dismissals++ }) }
        val cancel = InstrumentationRegistry.getInstrumentation().targetContext.getString(android.R.string.cancel)

        composeTestRule.onNodeWithText(cancel, ignoreCase = true).performTouchInput { click() }

        composeTestRule.runOnIdle {
            assertThat(activityReports).isEqualTo(1)
            assertThat(dismissals).isEqualTo(1)
        }
    }

    @Test
    fun tappingOutsideCouponExpiryReportsActivityAndDismisses() {
        var dismissals = 0
        showCouponContent { LocalDatePickerDialog(null, {}, { dismissals++ }) }
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val width = device.displayWidth
        val height = device.displayHeight
        composeTestRule.waitForIdle()

        if (width > height) device.click(width / 10, height / 2) else device.click(width / 2, height / 10)

        composeTestRule.runOnIdle {
            assertThat(dismissals).isEqualTo(1)
            assertThat(activityReports).isEqualTo(1)
        }
    }

    @Test
    fun couponExpiryReportsPartialDateAndDoneButNotSelection() {
        val keyboard = showDateKeyboard()
        val field = composeTestRule.onNode(hasSetTextAction())

        composeTestRule.runOnIdle {
            keyboard.commitText("1", 1)
        }
        field.assertTextContains("1", substring = true)
        assertInteraction()

        composeTestRule.runOnIdle { keyboard.setSelection(0, 0) }
        assertInteraction()

        composeTestRule.runOnIdle {
            activityReports = 0
            keyboard.performEditorAction(EditorInfo.IME_ACTION_DONE)
        }
        assertInteraction()
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun couponExpiryReportsAttributedEditsAndReplacementOnceEach() {
        val keyboard = showDateKeyboard()

        composeTestRule.runOnIdle {
            assertThat(keyboard.setComposingText("1", 1, null)).isTrue()
            assertThat(activityReports).isEqualTo(1)
            assertThat(keyboard.commitText("1", 1, null)).isTrue()
            assertThat(activityReports).isEqualTo(2)
            assertThat(keyboard.replaceText(0, 1, "2", 1, null)).isTrue()
            assertThat(activityReports).isEqualTo(3)
        }
        composeTestRule.onNode(hasSetTextAction()).assertTextContains("2", substring = true)
    }

    private fun showDateKeyboard(): InputConnection {
        lateinit var keyboard: InputConnection
        showCouponContent {
            InterceptPlatformTextInput(
                interceptor = { request, _ ->
                    keyboard = request.createInputConnection(EditorInfo())
                    awaitCancellation()
                }
            ) {
                LocalDatePickerDialog(null, {}, {})
            }
        }
        composeTestRule.runOnIdle { assertThat(activityReports).isZero() }
        focusDateInput()
        return composeTestRule.runOnIdle {
            activityReports = 0
            keyboard
        }
    }

    @Test
    fun couponExpiryReportsNavigationKeysWithoutEditingTheDate() {
        showCouponContent { LocalDatePickerDialog(null, {}, {}) }
        val field = focusDateInput()
        composeTestRule.runOnIdle { activityReports = 0 }

        field.performKeyInput { pressKey(Key.DirectionLeft) }

        assertInteraction()
    }

    private fun focusDateInput(): SemanticsNodeInteraction {
        val toggle = InstrumentationRegistry.getInstrumentation().targetContext.getString(
            androidx.compose.material3.R.string.m3c_date_picker_switch_to_input_mode
        )
        composeTestRule.onNodeWithContentDescription(toggle).performClick()
        return composeTestRule.onNode(hasSetTextAction()).performClick()
    }

    private fun showCouponContent(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val host = remember {
                object : Activity(), UserInteractionListener {
                    override fun onUserInteraction() {
                        activityReports++
                    }
                }
            }
            CompositionLocalProvider(LocalActivity provides host) {
                LegacyWooThemeWithBackground { content() }
            }
        }
    }

    private fun assertInteraction() {
        composeTestRule.runOnIdle { assertThat(activityReports).isEqualTo(1) }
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
        composeTestRule.runOnIdle { activityReports = 0 }

        field.performTextInput(input)

        return composeTestRule.runOnIdle {
            assertThat(activityReports).isGreaterThan(0)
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
