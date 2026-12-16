package com.woocommerce.android.ui.woopos.root

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBottomSheet
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialog
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalDialog
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class WooPosRecentsWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var cover: WooPosRecentsCover

    @Test
    fun inactivityLockWaitsForPosToRegainTopPosition() {
        val locked = mutableStateOf(false)
        setProtectedContent {
            WooPosRootScreen(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {}) {}
        }

        setTopResumed(false)
        composeTestRule.runOnIdle { locked.value = true }

        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        setTopResumed(true)
        composeTestRule.onNode(isDialog()).assertExists()
    }

    @Test
    fun refundTotalThatArrivesWhileCoveredAppearsOnlyOnReturn() {
        val refundTotal = mutableStateOf<String?>(null)
        setProtectedContent {
            refundTotal.value?.let { total ->
                WooPosDialog(onDismissRequest = {}, dismissOnBackPress = true) {
                    WooPosText(total, style = WooPosTypography.Heading)
                }
            }
        }

        setTopResumed(false)
        composeTestRule.runOnIdle { refundTotal.value = "$12.00" }

        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        setTopResumed(true)
        composeTestRule.onNodeWithText("$12.00").assertExists()
    }

    @Test
    fun delayedApprovalDoesNotOpenAWindowOverTheCover() {
        val approval = mutableStateOf<WooPosApprovalState?>(null)
        val title = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.woopos_approval_required)
        setProtectedContent { WooPosApprovalDialog(approval.value, onUIEvent = {}) }

        setTopResumed(false)
        composeTestRule.runOnIdle {
            approval.value = WooPosApprovalState(WooPosApprovalAction.Exit, WooPosPINEntryStatus.Idle)
        }

        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        setTopResumed(true)
        composeTestRule.onNodeWithText(title).assertExists()
    }

    @Test
    fun closedSheetRequestedAgainWhileCoveredReopensOnlyOnReturn() {
        val visible = mutableStateOf(true)
        setProtectedContent {
            WooPosBottomSheet(isVisible = visible.value, onDismissRequest = {}) {
                WooPosText("Payment methods", style = WooPosTypography.Heading)
            }
        }
        val sheet = composeTestRule.onNodeWithText("Payment methods")
        sheet.assertExists()
        composeTestRule.runOnIdle { visible.value = false }
        sheet.assertDoesNotExist()

        setTopResumed(false)
        composeTestRule.runOnIdle { visible.value = true }

        sheet.assertDoesNotExist()
        setTopResumed(true)
        sheet.assertExists()
    }

    @Test
    fun coveringAnOpenDialogKeepsItsContentAlive() {
        var disposed = false
        setProtectedContent {
            WooPosDialog(onDismissRequest = {}, dismissOnBackPress = true) {
                DisposableEffect(Unit) { onDispose { disposed = true } }
                WooPosText("Video", style = WooPosTypography.Heading)
            }
        }
        composeTestRule.onNodeWithText("Video").assertExists()

        setTopResumed(false)
        composeTestRule.runOnIdle { assertThat(cover.isShowing).isTrue() }
        composeTestRule.onNodeWithText("Video").assertExists()
        setTopResumed(true)

        composeTestRule.onNodeWithText("Video").assertExists()
        assertThat(disposed).isFalse()
    }

    private fun setProtectedContent(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val activity = LocalActivity.current as ComponentActivity
            cover = remember {
                WooPosRecentsCover(activity) { true }.apply { onTopResumedActivityChanged(true) }
            }
            CompositionLocalProvider(LocalIsWooPosCovered provides cover::isShowing) {
                WooPosTheme { content() }
            }
        }
    }

    private fun setTopResumed(isTop: Boolean) {
        composeTestRule.runOnIdle { cover.onTopResumedActivityChanged(isTop) }
    }
}
