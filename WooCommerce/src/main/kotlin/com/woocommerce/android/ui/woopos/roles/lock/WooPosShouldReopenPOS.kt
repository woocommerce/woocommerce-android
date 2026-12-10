package com.woocommerce.android.ui.woopos.roles.lock

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import javax.inject.Inject

class WooPosShouldReopenPOS @Inject constructor(
    private val featureFlags: FeatureFlagRepository,
    private val selectedSite: SelectedSite,
    private val lockSettings: WooPosLockSettings,
    private val rateLimiter: WooPosLocalRateLimiter,
) {
    fun mayReopen(): Boolean =
        (!featureFlags.areRemoteFlagsLoaded || featureFlags.isEnabled(FeatureFlag.WOO_POS_ROLES)) &&
            lockSettings.mayReopenPOS(selectedSite.getSelectedSiteId())

    suspend operator fun invoke(): Boolean {
        if (!featureFlags.areRemoteFlagsLoaded) {
            if (selectedSite.getOrNull() == null) return false
            featureFlags.awaitRemoteFlagsLoaded()
        }
        if (!featureFlags.isEnabled(FeatureFlag.WOO_POS_ROLES)) return false
        while (true) {
            val id = selectedSite.getOrNull()?.id ?: return false
            val reopen = lockSettings.shouldReopenPOS(id) && rateLimiter.isProtectionEnabled(id).getOrDefault(true)
            if (selectedSite.getOrNull()?.id == id) return reopen
        }
    }
}
