package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.root.navigation.navigateOnce

const val PARKED_CARTS_ROUTE = "$HOME_ROUTE/parked_carts"
private const val KEY_CURRENT_CART = "parked_carts_current_cart"

// The request is too large for a route argument, so it goes into the entry's saved state, which keeps it across
// configuration changes. After process death, POS starts again from the splash screen.
fun NavController.navigateToParkedCartsScreen(currentCart: WooPosParkCartRequest?) {
    navigateOnce(PARKED_CARTS_ROUTE)
    getBackStackEntry(PARKED_CARTS_ROUTE).savedStateHandle[KEY_CURRENT_CART] = currentCart
}

fun NavGraphBuilder.parkedCartsScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    composable(
        route = PARKED_CARTS_ROUTE,
        enterTransition = {
            slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth })
        },
        exitTransition = {
            slideOutHorizontally(targetOffsetX = { fullWidth -> -fullWidth })
        },
        popExitTransition = {
            slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth })
        },
    ) { backStackEntry ->
        WooPosParkedCartsScreen(
            currentCart = backStackEntry.savedStateHandle.get<WooPosParkCartRequest>(KEY_CURRENT_CART),
            onNavigationEvent = onNavigationEvent,
        )
    }
}
