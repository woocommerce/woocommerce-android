package com.woocommerce.android.ui.woopos.cardreader.connection

import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    fun phone_scanning_showsOnlyStepTitleAndCloseDismisses() {
        var dismissCount = 0
        showState(DpSize(400.dp, 800.dp), onDismiss = { dismissCount++ })

        composeTestRule.onNodeWithText(context.getString(R.string.woopos_card_reader_scanning_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_payment_method_card_reader_label))
            .assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.woopos_card_reader_connection_dialog_background_content_description)
        ).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        assertThat(dismissCount).isEqualTo(1)
    }

    @Test
    fun tablet_scanning_showsScanningContentWithoutPhoneTitle() {
        showState(DpSize(1280.dp, 800.dp))

        composeTestRule.onNodeWithText(context.getString(R.string.woopos_card_reader_scanning_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.woopos_card_reader_connection_dialog_background_content_description)
        ).assertExists()
    }

    @Test
    fun phone_readerFound_showsActionsWithoutGenericTitle() {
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
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_payment_method_card_reader_label))
            .assertDoesNotExist()
    }

    @Test
    fun shortPhone_updateRunningInCenteredDialog_cancelIsReachable() {
        var cancelCount = 0
        showState(
            DpSize(400.dp, 420.dp),
            state = WooPosCardReaderConnectionState.UpdateRequired(
                progress = 0.5f,
                onCancelClicked = { cancelCount++ },
            ),
            phoneStyle = WooPosPhoneModalStyle.Dialog,
        )

        composeTestRule.onNodeWithText(context.getString(R.string.woopos_card_reader_cancel_anyway_button))
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
            .performClick()

        assertThat(cancelCount).isEqualTo(1)
    }

    private fun showState(
        size: DpSize,
        state: WooPosCardReaderConnectionState = WooPosCardReaderConnectionState.Scanning,
        phoneStyle: WooPosPhoneModalStyle = cardReaderConnectionPhoneStyle,
        onDismiss: () -> Unit = {},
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
