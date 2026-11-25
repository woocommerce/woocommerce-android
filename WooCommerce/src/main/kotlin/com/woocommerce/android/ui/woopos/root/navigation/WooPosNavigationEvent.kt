package com.woocommerce.android.ui.woopos.root.navigation

import com.woocommerce.android.ui.woopos.home.items.customamount.WooPosCustomAmountFormState
import com.woocommerce.android.ui.woopos.paymentsuccess.PaymentSuccessSource
import com.woocommerce.android.ui.woopos.tab.WooPosLaunchability

sealed class WooPosNavigationEvent {
    val canNavigateWhileLocked: Boolean
        get() = when (this) {
            OpenSplashScreen, OpenHomeFromSplash, is OpenEligibilityScreenFromSplash,
            is OpenCardPayment, is OpenCashPayment, is OpenMarkOrderAsPaid, is OpenScanToPay,
            is NavigateToCashPayment, is OpenPaymentSuccess, OpenHomeFromCashPaymentAfterSuccessfulPayment,
            ReturnHomeFromCashPayment, GoBack -> true
            else -> false
        }

    data object OpenSplashScreen : WooPosNavigationEvent()
    sealed class Exit : WooPosNavigationEvent()
    data object ExitPosClicked : Exit()
    data object BackFromSplashClicked : Exit()
    data object RequestExitFromHome : Exit()
    data object ConfirmExitFromHome : Exit()
    data object OpenHomeFromSplash : WooPosNavigationEvent()
    data class OpenCashPayment(val orderId: Long) : WooPosNavigationEvent()
    data class OpenMarkOrderAsPaid(val orderId: Long) : WooPosNavigationEvent()
    data class OpenScanToPay(val orderId: Long) : WooPosNavigationEvent()
    data class OpenCardPayment(
        val orderId: Long,
        val showCashPaymentButton: Boolean = false,
    ) : WooPosNavigationEvent()
    data class OpenEmailReceipt(
        val orderId: Long,
        val receiptAlreadySent: Boolean = false,
    ) : WooPosNavigationEvent()
    data class OpenRefundReason(val orderId: Long, val initialReason: String = "") : WooPosNavigationEvent()
    data object GoBack : WooPosNavigationEvent()
    data class GoBackWithResult(val key: String, val value: Any) : WooPosNavigationEvent()
    data object OpenHomeFromCashPaymentAfterSuccessfulPayment : WooPosNavigationEvent()
    data object ReturnHomeFromCashPayment : WooPosNavigationEvent()
    data class OpenEligibilityScreenFromSplash(
        val reason: WooPosLaunchability.NonLaunchabilityReason
    ) : WooPosNavigationEvent()
    data object OpenSettings : WooPosNavigationEvent()
    data class OpenCustomAmount(val mode: WooPosCustomAmountFormState.Mode) : WooPosNavigationEvent()
    data object CloseCustomAmount : WooPosNavigationEvent()
    data object OpenOrders : WooPosNavigationEvent()
    data class OpenOrderDetails(val orderId: Long) : WooPosNavigationEvent()
    data class NavigateToCashPayment(val orderId: Long) : WooPosNavigationEvent()
    data class OpenPaymentSuccess(
        val orderId: Long,
        val source: PaymentSuccessSource,
    ) : WooPosNavigationEvent()
    data class OpenWebView(
        val url: String,
        val title: String = "",
    ) : WooPosNavigationEvent()
}
