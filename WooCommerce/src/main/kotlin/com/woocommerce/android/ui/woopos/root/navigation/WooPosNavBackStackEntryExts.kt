package com.woocommerce.android.ui.woopos.root.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry

/** Drops events from a screen that is sliding in or out, so a second tap can't pop the screen below it. */
internal fun NavBackStackEntry.whenResumed(
    onNavigationEvent: (WooPosNavigationEvent) -> Unit,
): (WooPosNavigationEvent) -> Unit = { event ->
    if (lifecycle.currentState == Lifecycle.State.RESUMED) onNavigationEvent(event)
}
