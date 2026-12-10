package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import javax.inject.Inject

class WooPosShouldReopenPOS @Inject constructor(
    private val selectedSite: SelectedSite,
    private val lockSettings: WooPosLockSettings,
    private val rateLimiter: WooPosLocalRateLimiter,
) {
    fun mayReopen(): Boolean =
        lockSettings.mayReopenPOS(selectedSite.getSelectedSiteId())

    suspend operator fun invoke(): Boolean {
        while (true) {
            val id = selectedSite.getOrNull()?.id ?: return false
            val reopen = lockSettings.shouldReopenPOS(id) && rateLimiter.isProtectionEnabled(id).getOrDefault(true)
            if (selectedSite.getOrNull()?.id == id) return reopen
        }
    }
}
