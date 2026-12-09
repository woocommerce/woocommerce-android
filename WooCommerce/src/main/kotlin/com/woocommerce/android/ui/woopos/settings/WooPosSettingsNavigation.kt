package com.woocommerce.android.ui.woopos.settings

import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WEBVIEW_DESTINATION
import com.woocommerce.android.ui.woopos.home.HOME_ROUTE
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategory

internal const val SETTINGS_CATEGORY_KEY = "category"
private const val SETTINGS_PATH = "$HOME_ROUTE/settings"
internal const val SETTINGS_ROUTE = "$SETTINGS_PATH?$SETTINGS_CATEGORY_KEY={$SETTINGS_CATEGORY_KEY}"

fun NavController.navigateToSettingsScreen(category: WooPosSettingsCategory? = null) {
    if (currentDestination?.route == SETTINGS_ROUTE) return
    navigate(category?.let { "$SETTINGS_PATH?$SETTINGS_CATEGORY_KEY=${it.name}" } ?: SETTINGS_PATH)
}

internal fun NavController.closeSettingsWebPageOnLock() {
    if (currentDestination?.route == WEBVIEW_DESTINATION &&
        previousBackStackEntry?.destination?.route == SETTINGS_ROUTE
    ) {
        popBackStack()
    }
}

fun NavGraphBuilder.settingsScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    composable(
        route = SETTINGS_ROUTE,
        arguments = listOf(
            navArgument(SETTINGS_CATEGORY_KEY) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        ),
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
    ) {
        WooPosSettingsScreen(onNavigationEvent = onNavigationEvent)
    }
}
