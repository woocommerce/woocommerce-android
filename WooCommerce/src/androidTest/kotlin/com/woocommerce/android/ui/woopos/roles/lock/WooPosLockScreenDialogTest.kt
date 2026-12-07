package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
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
    fun lockCoversExpandedMenuAndBlocksItsTouchesAndKeys() {
        val locked = mutableStateOf(false)
        var itemClicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                Box {
                    DropdownMenu(expanded = true, onDismissRequest = {}) {
                        DropdownMenuItem(
                            text = { WooPosText(PROTECTED_TITLE, style = WooPosTypography.BodyMedium) },
                            onClick = { itemClicks++ },
                        )
                    }
                }
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {})
            }
        }
        composeTestRule.waitForIdle()
        val item = requireNotNull(device.findObject(By.text(PROTECTED_TITLE))).visibleBounds

        // WHEN
        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.waitForIdle()
        device.click(item.centerX(), item.centerY())
        device.pressKeyCode(KeyEvent.KEYCODE_ENTER)
        device.pressKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
        composeTestRule.waitForIdle()

        // THEN
        assertThat(device.findObject(By.text(lockTitle))).isNotNull()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
        composeTestRule.runOnIdle { assertThat(itemClicks).isZero() }
    }

    @Test
    fun lockCoversRetiredRefundDialogWithoutPassingTouches() {
        val locked = mutableStateOf(false)
        var refundOpen by mutableStateOf(true)
        var refundClicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                // Mirrors the refund host, which retires its approved refund on any access-scope change.
                LaunchedEffect(locked.value) { if (locked.value) refundOpen = false }
                if (refundOpen) {
                    Dialog(
                        onDismissRequest = {},
                        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                    ) {
                        WooPosText(
                            PROTECTED_TITLE,
                            style = WooPosTypography.Heading,
                            modifier = Modifier.clickable { refundClicks++ },
                        )
                    }
                }
                WooPosLockScreenDialog(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {})
            }
        }
        composeTestRule.waitForIdle()
        val refund = requireNotNull(device.findObject(By.text(PROTECTED_TITLE))).visibleBounds

        // WHEN
        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.waitForIdle()
        device.click(refund.centerX(), refund.centerY())
        composeTestRule.waitForIdle()

        // THEN
        assertThat(device.findObject(By.text(lockTitle))).isNotNull()
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
        composeTestRule.runOnIdle { assertThat(refundClicks).isZero() }

        // WHEN
        composeTestRule.runOnIdle { locked.value = false }
        composeTestRule.waitForIdle()

        // THEN the retired refund does not reappear for the next operator.
        assertThat(device.findObject(By.text(PROTECTED_TITLE))).isNull()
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
