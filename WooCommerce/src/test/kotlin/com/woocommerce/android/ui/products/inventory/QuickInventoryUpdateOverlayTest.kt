package com.woocommerce.android.ui.products.inventory

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.woocommerce.android.ui.barcodescanner.HardwareBarcodeScanner
import com.woocommerce.android.ui.compose.theme.WooTheme
import com.woocommerce.android.ui.orders.creation.ScanningSource
import com.woocommerce.android.ui.products.inventory.ScanToUpdateInventoryViewModel.ProductInfo
import com.woocommerce.android.ui.products.inventory.ScanToUpdateInventoryViewModel.ViewState
import com.woocommerce.android.util.CoroutineDispatchers
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import java.time.Duration
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuickInventoryUpdateOverlayTest {
    @Test
    fun `given an open inventory sheet, when a scanner types a SKU and Enter, then deliver one scan`() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use { controller ->
            val activity = controller.get()
            val scanner = HardwareBarcodeScanner(
                activity.lifecycleScope,
                CoroutineDispatchers(),
                CurrentTimeProvider(),
                mock()
            )
            val scans = mutableListOf<String>()
            scanner.startListening(ScanningSource.PRODUCT_LIST) { scans.add(it.code) }
            val product = ProductInfo(1L, "Product", "", "123", 4, isStockManaged = true)
            val state = mutableStateOf<ViewState>(ViewState.QuickInventoryBottomSheetHidden)
            activity.setContent {
                WooTheme {
                    QuickInventoryUpdateOverlay(
                        viewState = state,
                        onScannerKeyDown = scanner::onKeyDown,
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

            val dialog = checkNotNull(ShadowDialog.getLatestDialog())
            listOf(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_ENTER).forEach {
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it))
                dialog.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
            }

            assertThat(scans).containsExactly("456")
        }
    }
}
