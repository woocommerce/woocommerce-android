package com.woocommerce.android.ui.woopos.settings.details.localcatalog

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosSyncErrorDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun syncError_showsItsTitleOnceInTheHeaderWithItsMessage() {
        showDialog(isServerPermissionsError = false)

        assertSingleHeading(context.getString(R.string.woopos_settings_local_catalog_sync_error_dialog_title))
        composeTestRule.onNodeWithText(
            context.getString(R.string.woopos_settings_local_catalog_sync_error_dialog_message)
        ).assertIsDisplayed()
    }

    @Test
    fun serverPermissionsError_showsTheBlockedTitleOnceInTheHeaderWithItsMessage() {
        showDialog(isServerPermissionsError = true)

        assertSingleHeading(context.getString(R.string.woopos_settings_local_catalog_sync_error_blocked_title))
        composeTestRule.onNodeWithText(
            context.getString(R.string.woopos_settings_local_catalog_sync_error_blocked_message)
        ).assertIsDisplayed()
    }

    private fun assertSingleHeading(title: String) {
        composeTestRule.onAllNodesWithText(title).assertCountEquals(1)
        composeTestRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertCountEquals(1)
            .onFirst()
            .assertTextEquals(title)
            .assertIsDisplayed()
    }

    private fun showDialog(isServerPermissionsError: Boolean) {
        composeTestRule.setContent {
            WooPosTheme {
                WooPosSyncErrorDialog(
                    isVisible = true,
                    isServerPermissionsError = isServerPermissionsError,
                    onRetry = {},
                    onDismissRequest = {},
                )
            }
        }
    }
}
