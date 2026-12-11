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
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.SecurityOpenSource

internal const val SETTINGS_CATEGORY_KEY = "category"
internal const val SETTINGS_SECURITY_SOURCE_KEY = "security_source"
private const val SETTINGS_PATH = "$HOME_ROUTE/settings"
internal const val SETTINGS_ROUTE =
    "$SETTINGS_PATH?$SETTINGS_CATEGORY_KEY={$SETTINGS_CATEGORY_KEY}" +
        "&$SETTINGS_SECURITY_SOURCE_KEY={$SETTINGS_SECURITY_SOURCE_KEY}"

fun NavController.navigateToSettingsScreen(
    category: WooPosSettingsCategory? = null,
    securitySource: SecurityOpenSource = SecurityOpenSource.SETTINGS,
) {
    if (currentDestination?.route == SETTINGS_ROUTE) return
    navigate(
        category?.let {
            "$SETTINGS_PATH?$SETTINGS_CATEGORY_KEY=${it.name}&$SETTINGS_SECURITY_SOURCE_KEY=${securitySource.name}"
        } ?: SETTINGS_PATH
    )
}

internal fun NavController.closeWebPageOnLock() {
    if (currentDestination?.route == WEBVIEW_DESTINATION) popBackStack()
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
            },
            navArgument(SETTINGS_SECURITY_SOURCE_KEY) {
                type = NavType.StringType
                defaultValue = SecurityOpenSource.SETTINGS.name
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
        WooPosSettingsScreen(
            onNavigationEvent = onNavigationEvent,
        )
    }
}
