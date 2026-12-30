package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test

class WooPosInputFieldTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun whenFirstLetterIsTyped_thenFieldHasRoomForTheCursor() {
        composeTestRule.setContent {
            WooPosTheme {
                var value by remember { mutableStateOf("") }
                WooPosInputField(value = value, onValueChange = { value = it }, textColor = Color.Black)
            }
        }

        composeTestRule.onNode(hasSetTextAction()).performTextInput("w")

        val field = composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        field.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val cursorWidth = with(field.layoutInfo.density) { 2.dp.roundToPx() }
        val cursorRight = layouts.single().getCursorRect(1).left + cursorWidth
        assertThat(field.size.width.toFloat()).isGreaterThanOrEqualTo(cursorRight)
    }
}
