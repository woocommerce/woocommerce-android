package com.woocommerce.android.ui.woopos.root.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry

internal fun NavBackStackEntry.whenResumed(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
): (WooPosNavigationEvent) -> Unit = { event ->
    if (lifecycle.currentState == Lifecycle.State.RESUMED) onNavigationEvent(event)
}
