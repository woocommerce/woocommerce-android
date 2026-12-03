package com.woocommerce.android.ui.woopos.roles.lock

data class WooPosLockPreferences(
    val locksInBackground: Boolean = true,
    val locksAfterSale: Boolean = false,
    val inactivityTimeout: WooPosInactivityLockTimeout = WooPosInactivityLockTimeout.FIVE_MINUTES,
)
