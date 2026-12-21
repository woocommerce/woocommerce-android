package com.woocommerce.android.ui.woopos.root

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeight
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockScreenState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosLockPresentationPolicyTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun lockDismissesOrdinaryPresentationsIncludingLateRequestsAndRetainsReaderPresentation() {
        val locked = mutableStateOf(false)
        val ordinaryVisible = mutableStateOf(true)
        var readerDismissals = 0
        compose.setContent {
            WooPosTheme {
                WooPosRootScreen(WooPosLockScreenState(isLocked = locked.value), onUIEvent = {}) {
                    WooPosDialogWrapper(
                        isVisible = ordinaryVisible.value,
                        dialogBackgroundContentDescription = "Ordinary presentation",
                        size = WooPosModalSize.Medium,
                        height = WooPosModalHeight.Hug,
                        header = WooPosModalHeader.Title("Title"),
                        onDismissRequest = { ordinaryVisible.value = false },
                    ) {}
                    WooPosDialogWrapper(
                        isVisible = true,
                        keepBehindLock = true,
                        dialogBackgroundContentDescription = "Reader presentation",
                        size = WooPosModalSize.Medium,
                        height = WooPosModalHeight.Hug,
                        header = WooPosModalHeader.Title("Title"),
                        onDismissRequest = { readerDismissals++ },
                    ) {}
                }
            }
        }
        compose.runOnIdle { locked.value = true }
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(ordinaryVisible.value).isFalse()
            assertThat(readerDismissals).isZero()
            ordinaryVisible.value = true
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(ordinaryVisible.value).isFalse()
            assertThat(readerDismissals).isZero()
            locked.value = false
        }
        compose.waitForIdle()
        compose.runOnIdle { assertThat(readerDismissals).isZero() }
    }
}
