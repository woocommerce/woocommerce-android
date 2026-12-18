package com.woocommerce.android.ui.woopos.root.navigation

import androidx.navigation.NavHostController
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.home.items.customamount.CUSTOM_AMOUNT_ROUTE
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartSnapshot
import com.woocommerce.android.ui.woopos.paymentsuccess.PaymentSuccessSource
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions

class WooPosNavigationEventHandlerTest {
    private val controller: NavHostController = mock()

    @Test
    fun `given a locked POS, when a delayed web request arrives, then it is dropped`() {
        // GIVEN
        val request = WooPosNavigationEvent.OpenWebView("https://example.com", "Receipt")

        // WHEN
        controller.handleNavigationEvent(request, isLocked = true) { error("Unexpected exit") }

        // THEN
        verifyNoInteractions(controller)
    }

    @Test
    fun `given a locked POS, when the Save cart screen is requested, then it is dropped`() {
        // GIVEN
        val request = WooPosNavigationEvent.OpenParkCart(
            WooPosParkCartRequest(
                items = emptyList(),
                snapshot = WooPosParkedCartSnapshot(rows = emptyList()),
                itemCount = 0,
                heldOrder = null,
                isCartEmpty = true,
                canPark = false,
            )
        )

        // WHEN
        controller.handleNavigationEvent(request, isLocked = true) { error("Unexpected exit") }

        // THEN
        verifyNoInteractions(controller)
    }

    @Test
    fun `given a locked POS, when the Saved carts screen is requested, then it is dropped`() {
        // WHEN
        controller.handleNavigationEvent(WooPosNavigationEvent.OpenParkedCarts(currentCart = null), isLocked = true) {
            error("Unexpected exit")
        }

        // THEN
        verifyNoInteractions(controller)
    }

    @Test
    fun `given a locked POS, when a sale result or form completion arrives, then it is still handled`() {
        // WHEN
        controller.handleNavigationEvent(
            WooPosNavigationEvent.OpenPaymentSuccess(42, PaymentSuccessSource.CARD_CHECKOUT),
            isLocked = true,
        ) { error("Unexpected exit") }
        controller.handleNavigationEvent(WooPosNavigationEvent.CloseCustomAmount, isLocked = true) {
            error("Unexpected exit")
        }

        // THEN
        verify(controller).navigate("$HOME_ROUTE/payment_success/42/CARD_CHECKOUT")
        verify(controller).popBackStack(CUSTOM_AMOUNT_ROUTE, inclusive = true)
    }
}
