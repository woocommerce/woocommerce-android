package com.woocommerce.android.ui.woopos.root.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent.NavigationEvent
import com.woocommerce.android.ui.woopos.home.WooPosHomeViewModel
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.ConfirmExitFromHome
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenCashPayment
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenCustomAmount
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenEmailReceipt
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenMarkOrderAsPaid
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenOrders
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenParkCart
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenParkedCarts
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenScanToPay
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.OpenSettings
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent.ReturnHomeFromCashPayment

@Composable
fun WooPosRootHost(
    modifier: Modifier = Modifier,
    rootController: NavHostController,
    homeViewModel: WooPosHomeViewModel,
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    LaunchedEffect(Unit) {
        homeViewModel.navigationEvent.collect {
            when (it) {
                is NavigationEvent.ToCashPayment -> onNavigationEvent(OpenCashPayment(it.orderId))
                is NavigationEvent.ToMarkOrderAsPaid -> onNavigationEvent(OpenMarkOrderAsPaid(it.orderId))
                is NavigationEvent.ToScanToPay -> onNavigationEvent(OpenScanToPay(it.orderId))
                is NavigationEvent.ToEmailReceipt -> onNavigationEvent(OpenEmailReceipt(it.orderId))
                is NavigationEvent.ToCustomAmount -> onNavigationEvent(OpenCustomAmount(it.mode))
                NavigationEvent.ExitConfirmed -> onNavigationEvent(ConfirmExitFromHome)
                NavigationEvent.ReturnHomeFromCashWhenCardPaymentStarted -> onNavigationEvent(ReturnHomeFromCashPayment)
                NavigationEvent.ToSettings -> onNavigationEvent(OpenSettings)
                NavigationEvent.ToOrders -> onNavigationEvent(OpenOrders)
                is NavigationEvent.ToParkCart -> onNavigationEvent(OpenParkCart(it.request))
                is NavigationEvent.ToParkedCarts -> onNavigationEvent(OpenParkedCarts(it.currentCart))
            }
        }
    }
    NavHost(
        modifier = modifier,
        navController = rootController,
        startDestination = MAIN_GRAPH_ROUTE,
    ) {
        mainGraph(
            onNavigationEvent = onNavigationEvent,
            homeViewModel = homeViewModel
        )
    }
}
