package com.woocommerce.android.ui.products.inventory

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import com.woocommerce.android.ui.compose.theme.WooTheme
import com.woocommerce.android.ui.products.inventory.ScanToUpdateInventoryViewModel.ProductInfo
import com.woocommerce.android.ui.products.inventory.ScanToUpdateInventoryViewModel.ViewState
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import java.time.Duration
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuickInventoryUpdateOverlayTest {
    @Test
    fun `given an open inventory sheet, when typing a SKU and Enter, then forward each key once`() {
        // GIVEN
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val keys = StringBuilder()
            val product = ProductInfo(1L, "Product", "", "123", 4, isStockManaged = true)
            val state = mutableStateOf<ViewState>(ViewState.QuickInventoryBottomSheetHidden)
            activity.setContent {
                WooTheme {
                    QuickInventoryUpdateOverlay(
                        viewState = state,
                        onScannerKeyDown = { character, isEditing ->
                            assertThat(isEditing).isFalse()
                            keys.append(character.toChar())
                            true
                        },
                        onBottomSheetDismissed = { error("Scan dismissed the sheet") },
                        onIncrementQuantityClicked = {},
                        onUpdateQuantityClicked = {},
                        onViewProductDetailsClicked = {},
                        onManualQuantityEntered = {},
                        onManageStockClicked = {},
                    )
                }
            }
            shadowOf(Looper.getMainLooper()).idleFor(500, TimeUnit.MILLISECONDS)
            state.value = ViewState.QuickInventoryBottomSheetVisible(product)
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)

            // WHEN
            val dialog = checkNotNull(ShadowDialog.getLatestDialog())
            listOf(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_ENTER).forEach {
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it))
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
            }

            // THEN
            assertThat(keys.toString()).isEqualTo("456\n")
        }
    }
}
