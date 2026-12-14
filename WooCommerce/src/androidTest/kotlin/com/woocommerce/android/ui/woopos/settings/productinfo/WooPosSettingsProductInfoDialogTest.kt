package com.woocommerce.android.ui.woopos.settings.productinfo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosSettingsProductInfoDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun tablet_showsTheTitleOnceInTheHeaderWithClose() {
        showDialog(DpSize(1280.dp, 800.dp))

        assertSingleHeading(context.getString(WooPosSettingsProductInfoDialogState.header))
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertIsDisplayed()
    }

    @Test
    fun phoneSheet_showsTheTitleOnceWithoutClose() {
        showDialog(DpSize(400.dp, 800.dp))

        assertSingleHeading(context.getString(WooPosSettingsProductInfoDialogState.header))
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertDoesNotExist()
    }

    @Test
    fun body_describesAllThreeMessagesWithoutTheTitle() {
        showDialog(DpSize(1280.dp, 800.dp))
        val state = WooPosSettingsProductInfoDialogState
        val body = composeTestRule.onNode(
            hasContentDescription(context.getString(state.primaryMessage), substring = true)
        ).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()

        assertThat(body)
            .contains(context.getString(state.primaryMessage))
            .contains(context.getString(state.secondaryMessage))
            .contains(context.getString(state.tertiaryMessage))
            .doesNotContain(context.getString(state.header))
    }

    private fun assertSingleHeading(title: String) {
        composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertCountEquals(1)
            .onFirst()
            .assertTextEquals(title)
            .assertIsDisplayed()
    }

    private fun showDialog(size: DpSize) {
        composeTestRule.setContent {
            val configuration = DeviceConfigurationOverride.ForcedSize(size) then
                DeviceConfigurationOverride.WindowSize(size)
            DeviceConfigurationOverride(configuration) {
                WooPosTheme {
                    WooPosSettingsProductInfoDialog(
                        state = WooPosSettingsProductInfoDialogState,
                        isVisible = true,
                        onDismissRequest = {},
                    )
                }
            }
        }
    }
}
