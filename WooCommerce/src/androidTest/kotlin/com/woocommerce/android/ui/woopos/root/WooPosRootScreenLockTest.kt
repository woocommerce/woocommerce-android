package com.woocommerce.android.ui.woopos.root

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.window.Dialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector.BarcodeResult
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector.FailureReason
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWindow
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosExitConfirmationDialog
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.home.WooPosHomeState
import com.woocommerce.android.ui.woopos.home.WooPosHomeUIEvent
import com.woocommerce.android.ui.woopos.home.wooPosHomeRootContainer
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalDialog
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalState
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalUIEvent
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosRootScreenLockTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun activityHidesProtectedPixelsWhileLockedAndKeepsItsContent() {
        val locked = mutableStateOf(false)
        var contentCreations = 0
        var background = Color.Unspecified
        composeTestRule.setContent {
            WooPosTheme {
                background = MaterialTheme.colorScheme.surfaceBright
                WooPosRootScreen(
                    state = WooPosLockScreenState(isLocked = locked.value),
                    onUIEvent = {},
                    modifier = Modifier.testTag(ROOT),
                ) {
                    remember { contentCreations++ }
                    Box(Modifier.fillMaxSize().background(Color.Red))
                }
            }
        }
        assertThat(activityPixel()).isEqualTo(Color.Red)

        // WHEN
        composeTestRule.runOnIdle { locked.value = true }

        // THEN the Activity window itself is opaque, independently of the dialog window.
        assertThat(activityPixel()).isEqualTo(background)
        assertThat(contentCreations).isEqualTo(1)

        // WHEN
        composeTestRule.runOnIdle { locked.value = false }

        // THEN
        assertThat(activityPixel()).isEqualTo(Color.Red)
        assertThat(contentCreations).isEqualTo(1)
    }

    private fun activityPixel(): Color {
        val pixels = composeTestRule.onNodeWithTag(ROOT).captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }

    @Test
    fun lockedRootRemovesUnderlyingAccessibilityActionsAndRestoresTheSameContent() {
        val locked = mutableStateOf(false)
        var clicks = 0
        composeTestRule.setContent {
            WooPosTheme {
                WooPosRootScreen(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {}) {
                    WooPosText(
                        text = PROTECTED,
                        style = WooPosTypography.BodyLarge,
                        modifier = Modifier.clickable { clicks++ },
                    )
                }
            }
        }
        composeTestRule.onNodeWithText(PROTECTED).performTouchInput { click() }
        composeTestRule.runOnIdle { locked.value = true }
        composeTestRule.onNodeWithText(PROTECTED).assertDoesNotExist()
        composeTestRule.runOnIdle { locked.value = false }
        composeTestRule.onNodeWithText(PROTECTED).assertExists().performTouchInput { click() }
        composeTestRule.runOnIdle {
            assertThat(clicks).isEqualTo(2)
        }
    }

    @Test
    fun lockDiscardsBufferedScannerInputAndFreshScansWorkAfterUnlock() {
        val locked = mutableStateOf(false)
        val scans = mutableListOf<BarcodeResult>()
        composeTestRule.setContent {
            WooPosTheme {
                WooPosRootScreen(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {}) {
                    Box(
                        Modifier.testTag(ROOT).wooPosHomeRootContainer(
                            state = WooPosHomeState(WooPosHomeState.ScreenPositionState.Products),
                            onHomeUIEvent = { if (it is WooPosHomeUIEvent.OnBarcodeEvent) scans += it.result },
                        )
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false
        scan(Key.One)
        composeTestRule.runOnIdle { assertThat(scans.map { it.successfulBarcode() }).containsExactly("111111") }

        scan(Key.Two, terminate = false)
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.runOnIdle {
            assertThat(scans).hasSize(2)
            val timeout = scans.removeAt(1) as BarcodeResult.Error
            assertThat(timeout.barcode).isEqualTo("222222")
            assertThat(timeout.failureReason).isEqualTo(FailureReason.NO_TERMINATOR)
        }

        scan(Key.Two, terminate = false)
        composeTestRule.runOnIdle { assertThat(scans).hasSize(1) }
        composeTestRule.runOnUiThread { locked.value = true }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertThat(scans).hasSize(1) }
        composeTestRule.runOnUiThread { locked.value = false }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(ROOT).performKeyInput { pressKey(Key.Enter) }
        composeTestRule.runOnIdle { assertThat(scans).hasSize(1) }

        scan(Key.Three)
        composeTestRule.runOnIdle {
            assertThat(scans.map { it.successfulBarcode() }).containsExactly("111111", "333333")
        }
    }

    @Test
    fun approvalWindowKeepsHardwareKeysOutOfHome() {
        val scans = mutableListOf<BarcodeResult>()
        val approval = mutableStateOf<WooPosApprovalState?>(null)
        composeTestRule.setContent {
            WooPosTheme {
                Box(
                    Modifier.testTag(ROOT).wooPosHomeRootContainer(
                        state = WooPosHomeState(WooPosHomeState.ScreenPositionState.Products),
                        onHomeUIEvent = { if (it is WooPosHomeUIEvent.OnBarcodeEvent) scans += it.result },
                    )
                )
                WooPosApprovalDialog(approval.value) { approval.value = null }
            }
        }
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        composeTestRule.runOnIdle {
            approval.value = WooPosApprovalState(WooPosApprovalAction.Exit, WooPosPINEntryStatus.Idle)
        }
        composeTestRule.waitForIdle()
        repeat(6) { device.pressKeyCode(KeyEvent.KEYCODE_1) }
        device.pressEnter()
        device.pressKeyCode(KeyEvent.KEYCODE_2)
        device.pressBack()
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.runOnIdle {
            assertThat(approval.value).isNull()
            assertThat(scans).isEmpty()
        }
        scan(Key.Three)
        composeTestRule.runOnIdle { assertThat(scans.map { it.successfulBarcode() }).containsExactly("333333") }
    }

    @Test
    fun backDismissesOnlyApprovalAboveAnotherWindow() {
        val approval = mutableStateOf<WooPosApprovalState?>(null)
        var underlyingBack = false
        composeTestRule.setContent {
            WooPosTheme {
                Dialog(onDismissRequest = { underlyingBack = true }) {
                    Box(Modifier.fillMaxSize())
                }
                BackHandler { underlyingBack = true }
                WooPosApprovalDialog(approval.value) {
                    if (it == WooPosApprovalUIEvent.DismissRequested) approval.value = null
                }
            }
        }
        composeTestRule.runOnIdle {
            approval.value = WooPosApprovalState(WooPosApprovalAction.Exit, WooPosPINEntryStatus.Idle)
        }
        composeTestRule.onNodeWithText("1").assertExists()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        composeTestRule.runOnIdle {
            assertThat(approval.value).isNull()
            assertThat(underlyingBack).isFalse()
        }
        composeTestRule.onNodeWithText("1").assertDoesNotExist()
    }

    @Test
    fun backDismissesOnlyExitAboveAnotherWindow() {
        val exit = mutableStateOf(false)
        var underlyingBack = false
        composeTestRule.setContent {
            WooPosTheme {
                Dialog(onDismissRequest = { underlyingBack = true }) {
                    Box(Modifier.fillMaxSize())
                }
                if (exit.value) {
                    WooPosDialogWindow(onDismissRequest = { exit.value = false }) {
                        WooPosExitConfirmationDialog(
                            isVisible = true,
                            title = "Exit POS?",
                            message = "Discard sale?",
                            dismissButtonText = "Exit",
                            onDismissRequest = { exit.value = false },
                            onExit = { error("Unexpected exit") },
                        )
                    }
                }
                BackHandler { underlyingBack = true }
            }
        }
        composeTestRule.runOnIdle { exit.value = true }
        composeTestRule.onNodeWithText("Exit POS?").assertExists()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        composeTestRule.runOnIdle {
            assertThat(exit.value).isFalse()
            assertThat(underlyingBack).isFalse()
        }
    }

    private fun scan(digit: Key, terminate: Boolean = true) = composeTestRule.onNodeWithTag(ROOT).performKeyInput {
        repeat(6) { pressKey(digit) }
        if (terminate) pressKey(Key.Enter)
    }

    private fun BarcodeResult.successfulBarcode() = (this as? BarcodeResult.Success)?.barcode

    private companion object {
        const val ROOT = "POS activity content"
        const val PROTECTED = "Protected sale action"
    }
}
