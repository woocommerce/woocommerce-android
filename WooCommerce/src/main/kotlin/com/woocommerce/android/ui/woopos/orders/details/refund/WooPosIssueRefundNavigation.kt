package com.woocommerce.android.ui.woopos.orders.details.refund

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosListDetailTransitions
import com.woocommerce.android.ui.woopos.orders.ORDERS_ROUTE
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.root.navigation.navigateOnce

const val CLOSED_REFUND_ORDER_ID_KEY = "closed_refund_order_id"
private const val ISSUE_REFUND_ROUTE_ORDER_ID_KEY = "orderId"
private const val ISSUE_REFUND_ROUTE = "$ORDERS_ROUTE/issue_refund/{$ISSUE_REFUND_ROUTE_ORDER_ID_KEY}"

fun NavController.navigateToIssueRefundScreen(orderId: Long) {
    navigateOnce(ISSUE_REFUND_ROUTE.replace("{$ISSUE_REFUND_ROUTE_ORDER_ID_KEY}", orderId.toString()))
}

fun NavController.closeIssueRefundScreen(orderId: Long) {
    if (popBackStack(ISSUE_REFUND_ROUTE, inclusive = true)) {
        currentBackStackEntry?.savedStateHandle?.set(CLOSED_REFUND_ORDER_ID_KEY, orderId)
    }
}

fun NavGraphBuilder.issueRefundScreen(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit
) {
    composable(
        route = ISSUE_REFUND_ROUTE,
        arguments = listOf(navArgument(ISSUE_REFUND_ROUTE_ORDER_ID_KEY) { type = NavType.LongType }),
        enterTransition = { WooPosListDetailTransitions.forwardEnter },
        exitTransition = { WooPosListDetailTransitions.forwardExit },
        popEnterTransition = { WooPosListDetailTransitions.backEnter },
        popExitTransition = { WooPosListDetailTransitions.backExit },
    ) { backStackEntry ->
        WooPosIssueRefundScreen(
            orderId = requireNotNull(backStackEntry.arguments).getLong(ISSUE_REFUND_ROUTE_ORDER_ID_KEY),
            backStackEntry = backStackEntry,
            onNavigationEvent = onNavigationEvent,
        )
    }
}
