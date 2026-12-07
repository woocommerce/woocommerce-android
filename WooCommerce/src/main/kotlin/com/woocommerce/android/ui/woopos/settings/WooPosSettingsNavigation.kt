package com.woocommerce.android.ui.woopos.settings

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WEBVIEW_DESTINATION
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.root.navigation.navigateOnce

const val SETTINGS_ROUTE = "$HOME_ROUTE/settings"
internal const val KEEP_BEHIND_LOCK_KEY = "woo_pos_settings_keep_behind_lock"

fun NavController.navigateToSettingsScreen() {
    navigateOnce(SETTINGS_ROUTE)
}

internal fun NavController.closeSettingsOnLock() {
    val entry = currentBackStackEntry ?: return
    val shouldClose = when (entry.destination.route) {
        SETTINGS_ROUTE -> entry.savedStateHandle.get<Boolean>(KEEP_BEHIND_LOCK_KEY) != true
        WEBVIEW_DESTINATION -> previousBackStackEntry?.destination?.route == SETTINGS_ROUTE
        else -> false
    }
    if (shouldClose) popBackStack(SETTINGS_ROUTE, inclusive = true)
}

fun NavGraphBuilder.settingsScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    composable(
        route = SETTINGS_ROUTE,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
            )
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
            )
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
            )
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { fullWidth -> fullWidth },
            )
        },
    ) { entry ->
        WooPosSettingsScreen(
            onNavigationEvent = onNavigationEvent,
            onKeepBehindLockChanged = { entry.savedStateHandle[KEEP_BEHIND_LOCK_KEY] = it },
        )
    }
}
