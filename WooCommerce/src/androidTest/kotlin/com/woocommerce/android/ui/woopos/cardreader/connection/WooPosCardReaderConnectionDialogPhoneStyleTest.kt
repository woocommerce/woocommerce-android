package com.woocommerce.android.ui.woopos.cardreader.connection

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.cardreader.remote.WooPosDiscoveryTransport
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosPhoneModalStyle
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosCardReaderConnectionDialogPhoneStyleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun phone_scanning_showsTheStepTitleInTheHeaderOnlyAndCloseDismisses() {
        var dismissCount = 0
        showState(DpSize(400.dp, 800.dp), onDismiss = { dismissCount++ })

        assertSingleHeaderTitle(context.getString(R.string.woopos_card_reader_scanning_title))
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.woopos_card_reader_connection_dialog_background_content_description)
        ).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        assertThat(dismissCount).isEqualTo(1)
    }

    @Test
    fun tablet_scanning_showsTheStepTitleInTheHeaderOnly() {
        showState(DpSize(1280.dp, 800.dp))

        assertSingleHeaderTitle(context.getString(R.string.woopos_card_reader_scanning_title))
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.woopos_card_reader_connection_dialog_background_content_description)
        ).assertExists()
    }

    @Test
    fun phone_readerFound_showsActionsUnderHeaderTitle() {
        val reader = WooPosCardReaderConnectionState.FoundReader(
            id = "reader-id",
            name = "Reader",
            transport = WooPosDiscoveryTransport.Bluetooth,
            fingerprintSuffix = null,
            onConnectClicked = {},
        )
        showState(
            DpSize(400.dp, 600.dp),
            state = WooPosCardReaderConnectionState.ReaderFound(reader, {}, null),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.woopos_card_reader_connect_button))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_card_reader_keep_searching_button))
            .assertIsDisplayed()
        assertSingleHeaderTitle(context.getString(R.string.woopos_card_reader_found_title, "Reader"))
    }

    @Test
    fun phoneDialog_updateAvailable_showsTheStepTitleWithoutClose() {
        showState(
            DpSize(400.dp, 800.dp),
            state = WooPosCardReaderConnectionState.UpdateAvailable(progress = 0.5f, onCancelClicked = {}),
            phoneStyle = WooPosPhoneModalStyle.Dialog,
        )

        assertSingleHeaderTitle(context.getString(R.string.woopos_card_reader_updating_optional_title))
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertDoesNotExist()
    }

    private fun assertSingleHeaderTitle(title: String) {
        composeTestRule.onAllNodesWithText(title).assertCountEquals(1)
        composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertCountEquals(1)
            .onFirst()
            .assertTextEquals(title)
            .assertIsDisplayed()
    }

    private fun showState(
        size: DpSize,
        state: WooPosCardReaderConnectionState = WooPosCardReaderConnectionState.Scanning,
        onDismiss: () -> Unit = {},
        phoneStyle: WooPosPhoneModalStyle = WooPosPhoneModalStyle.FullScreen,
    ) {
        composeTestRule.setContent {
            val configuration = DeviceConfigurationOverride.ForcedSize(size) then
                DeviceConfigurationOverride.WindowSize(size) then
                DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED)
            DeviceConfigurationOverride(configuration) {
                WooPosTheme {
                    WooPosCardReaderConnectionDialogContent(
                        isVisible = true,
                        state = state,
                        phoneStyle = phoneStyle,
                        onBackPressed = {},
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }
}
