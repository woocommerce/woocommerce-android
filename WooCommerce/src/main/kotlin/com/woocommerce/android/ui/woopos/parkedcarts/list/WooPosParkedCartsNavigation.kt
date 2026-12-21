package com.woocommerce.android.ui.woopos.parkedcarts.list

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.root.navigation.navigateOnce

const val PARKED_CARTS_ROUTE = "$HOME_ROUTE/parked_carts"

fun NavController.navigateToParkedCartsScreen() {
    navigateOnce(PARKED_CARTS_ROUTE)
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
    ) {
        WooPosParkedCartsScreen(onNavigationEvent = onNavigationEvent)
    }
}
