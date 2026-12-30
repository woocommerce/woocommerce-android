package com.woocommerce.android.ui.woopos.home

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.barcodescanner.BarcodeInputDetector
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosHomeBarcodeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun paidReceiptAcceptsTheBarcodeThatStartsTheNextSale() {
        var received: WooPosHomeUIEvent? = null
        composeTestRule.setContent {
            WooPosTheme {
                Box(
                    modifier = Modifier.testTag(ROOT).wooPosHomeRootContainer(
                        state = WooPosHomeState(WooPosHomeState.ScreenPositionState.Checkout.Receipt),
                        onHomeUIEvent = { received = it },
                    )
                )
            }
        }

        sendBarcode()

        composeTestRule.runOnIdle {
            assertThat(received).isInstanceOf(WooPosHomeUIEvent.OnBarcodeEvent::class.java)
            val result = (received as WooPosHomeUIEvent.OnBarcodeEvent).result
            assertThat(result).isInstanceOf(BarcodeInputDetector.BarcodeResult.Success::class.java)
            assertThat(result.barcode).isEqualTo("123456")
        }
    }

    @Test
    fun productsRejectsBarcodeWhileReminderIsVisibleAndAcceptsItAfterDismissal() {
        val isReminderVisible = mutableStateOf(false)
        val received = mutableListOf<WooPosHomeUIEvent>()
        composeTestRule.setContent {
            WooPosTheme {
                CompositionLocalProvider(LocalWooPosHomeBarcodeInputBlocked provides isReminderVisible.value) {
                    Box(
                        modifier = Modifier.testTag(ROOT).wooPosHomeRootContainer(
                            state = WooPosHomeState(WooPosHomeState.ScreenPositionState.Products),
                            onHomeUIEvent = { received.add(it) },
                        )
                    )
                }
            }
        }

        composeTestRule.runOnIdle { isReminderVisible.value = true }
        sendBarcode()
        composeTestRule.runOnIdle {
            assertThat(received).isEmpty()
            isReminderVisible.value = false
        }

        sendBarcode()
        composeTestRule.runOnIdle {
            assertThat(received).hasSize(1)
            val event = received.single() as WooPosHomeUIEvent.OnBarcodeEvent
            assertThat(event.result).isInstanceOf(BarcodeInputDetector.BarcodeResult.Success::class.java)
        }
    }

    private fun sendBarcode() {
        composeTestRule.onNodeWithTag(ROOT).performKeyInput {
            pressKey(Key.One)
            pressKey(Key.Two)
            pressKey(Key.Three)
            pressKey(Key.Four)
            pressKey(Key.Five)
            pressKey(Key.Six)
            pressKey(Key.Enter)
        }
    }

    private companion object {
        const val ROOT = "Receipt barcode input"
    }
}
