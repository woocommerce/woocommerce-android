package com.woocommerce.android.ui.woopos.receiptprinting

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.receiptprinter.ReceiptPrinterDevice
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosReceiptPrinterSetupDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val connectedDevices = mutableListOf<ReceiptPrinterDevice>()

    @Test
    fun givenOnePrinterFound_whenShown_thenTitleIsHeadingAndConnectNamesThePrinter() {
        setDialog(WooPosReceiptPrinterConnectionState.FoundOne(MC_PRINT3))

        val title = context.getString(R.string.woopos_receipt_printer_setup_found_title, "Star mC-Print3 · 73F0")
        composeTestRule
            .onNodeWithText(title)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val connectDescription = context.getString(
            R.string.woopos_receipt_printer_setup_connect_to_found_printer_content_description,
            "Star mC-Print3 73F0",
        )
        composeTestRule
            .onNodeWithContentDescription(connectDescription)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()

        assertThat(connectedDevices).containsExactly(MC_PRINT3)
    }

    @Test
    fun givenSeveralPrintersFound_whenShown_thenTitleIsHeadingAndEachRowNamesItsPrinter() {
        setDialog(WooPosReceiptPrinterConnectionState.FoundMultiple(listOf(MC_PRINT3, TSP100)))

        composeTestRule
            .onNodeWithText(context.getString(R.string.woopos_receipt_printer_setup_multiple_found_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeTestRule
            .onNodeWithContentDescription(connectDescription("Star mC-Print3 73F0"))
            .assertHasClickAction()
        composeTestRule
            .onNodeWithContentDescription(connectDescription("TSP100IV-D0029 08C7"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .performClick()

        assertThat(connectedDevices).containsExactly(TSP100)
    }

    @Test
    fun givenNoPrintersFound_whenShown_thenTitleIsHeading() {
        setDialog(WooPosReceiptPrinterConnectionState.NoPrintersFound)

        composeTestRule
            .onNodeWithText(context.getString(R.string.woopos_receipt_printer_setup_no_printers_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    private fun connectDescription(printer: String) =
        context.getString(R.string.woopos_receipt_printer_setup_connect_to_printer_content_description, printer)

    private fun setDialog(state: WooPosReceiptPrinterConnectionState) {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosReceiptPrinterSetupDialogContent(
                    state = state,
                    keepBehindLock = false,
                    onDismiss = {},
                    onGrantPermissionClicked = {},
                    onOpenAppSettingsClicked = {},
                    onEnableBluetoothClicked = {},
                    onConnectClicked = { connectedDevices += it },
                    onKeepSearchingClicked = {},
                    onSearchAgainClicked = {},
                    onOpenBluetoothSettingsClicked = {},
                )
            }
        }
    }

    private companion object {
        val MC_PRINT3 = ReceiptPrinterDevice(id = "00:11:62:4C:73:F0", name = "Star mC-Print3")
        val TSP100 = ReceiptPrinterDevice(id = "00:11:62:61:08:C7", name = "TSP100IV-D0029")
    }
}
