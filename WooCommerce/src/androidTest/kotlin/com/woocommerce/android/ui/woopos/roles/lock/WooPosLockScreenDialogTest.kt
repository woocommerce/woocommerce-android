package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialog
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosLockScreenDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val lockTitle: String
        get() = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.woopos_lock_enter_pin)

    @Test
    fun lockCoversOpenDialogAndConsumesBack() {
        val locked = mutableStateOf(false)
        var protectedDialogDismissed = false
        composeTestRule.setContent {
            WooPosTheme {
                AlertDialog(
                    onDismissRequest = { protectedDialogDismissed = true },
                    confirmButton = {},
                    title = { WooPosText(PROTECTED_TITLE, style = WooPosTypography.Heading) },
                )
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {})
            }
        }
        composeTestRule.waitForIdle()

        // WHEN
        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.waitForIdle()
        device.pressBack()
        device.pressBack()
        composeTestRule.waitForIdle()

        // THEN
        assertThat(device.findObject(By.text(lockTitle))).describedAs("Lock title: %s", lockTitle).isNotNull()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
        assertThat(protectedDialogDismissed).isFalse()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun lockCoversOpenBottomSheetAndConsumesBack() {
        val locked = mutableStateOf(false)
        var protectedSheetDismissed = false
        composeTestRule.setContent {
            WooPosTheme {
                ModalBottomSheet(onDismissRequest = { protectedSheetDismissed = true }) {
                    WooPosText(PROTECTED_TITLE, style = WooPosTypography.Heading)
                }
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {})
            }
        }
        composeTestRule.waitForIdle()

        // WHEN
        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.waitForIdle()
        device.pressBack()
        composeTestRule.waitForIdle()

        // THEN
        assertThat(device.findObject(By.text(lockTitle))).describedAs("Lock title: %s", lockTitle).isNotNull()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
        assertThat(protectedSheetDismissed).isFalse()
    }

    @Test
    fun lockCoversDialogCreatedByLateCallback() {
        val showDialog = mutableStateOf(false)
        val locked = mutableStateOf(true)
        var dismissals = 0
        var contentCreations = 0
        var nativeClicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosLocked provides locked.value) {
                    if (showDialog.value) {
                        WooPosDialog(onDismissRequest = { dismissals++ }, properties = DialogProperties()) {
                            remember { contentCreations++ }
                            WooPosText(
                                PROTECTED_TITLE,
                                style = WooPosTypography.Heading,
                                modifier = Modifier.clickable { nativeClicks++ },
                            )
                        }
                    }
                }
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {})
            }
        }
        composeTestRule.runOnIdle { showDialog.value = true }
        composeTestRule.waitForIdle()

        assertThat(device.findObject(By.text(lockTitle))).isNotNull()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
        assertThat(dismissals).isZero()
        assertThat(contentCreations).isEqualTo(1)
        composeTestRule.runOnIdle { locked.value = false }
        composeTestRule.waitForIdle()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNotNull()
        assertThat(dismissals).isZero()
        assertThat(contentCreations).isEqualTo(1)
        requireNotNull(device.findObject(By.text(PROTECTED_TITLE))).click()
        composeTestRule.runOnIdle { assertThat(nativeClicks).isEqualTo(1) }
    }

    @Test
    fun scannerKeysCannotEnterPINOrActivateFocusedKey() {
        var digits = 0
        composeTestRule.setContent {
            WooPosTheme {
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = true)) { event ->
                    if (event is WooPosLockScreenUIEvent.DigitTapped) digits++
                }
            }
        }
        composeTestRule.waitForIdle()
        device.pressKeyCode(KeyEvent.KEYCODE_TAB)
        listOf(
            KeyEvent.KEYCODE_1,
            KeyEvent.KEYCODE_2,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_CENTER,
        ).forEach(device::pressKeyCode)
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertThat(digits).isZero() }
        requireNotNull(device.findObject(By.text("1"))).click()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertThat(digits).isEqualTo(1) }
    }

    companion object {
        private const val PROTECTED_TITLE = "Protected POS content"
    }
}
