package com.woocommerce.android.ui.woopos.parkedcarts.park

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.root.navigation.navigateOnce

const val PARK_CART_ROUTE = "$HOME_ROUTE/park_cart"
private const val KEY_PARK_CART_REQUEST = "park_cart_request"

// The request is too large for a route argument, so it goes into the entry's saved state, which keeps it across
// configuration changes. After process death, POS starts again from the splash screen.
fun NavController.navigateToParkCartScreen(request: WooPosParkCartRequest) {
    navigateOnce(PARK_CART_ROUTE)
    getBackStackEntry(PARK_CART_ROUTE).savedStateHandle[KEY_PARK_CART_REQUEST] = request
}

fun NavGraphBuilder.parkCartScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    composable(
        route = PARK_CART_ROUTE,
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
        val request = backStackEntry.savedStateHandle.get<WooPosParkCartRequest>(KEY_PARK_CART_REQUEST)
        if (request == null) {
            LaunchedEffect(Unit) { onNavigationEvent(WooPosNavigationEvent.GoBack) }
        } else {
            WooPosParkCartScreen(
                request = request,
                onNavigationEvent = onNavigationEvent,
            )
        }
    }
}
