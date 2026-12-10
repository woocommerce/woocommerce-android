package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

class WooPosClearLocalPINData @Inject constructor(
    private val localPINStore: WooPosLocalPINStore,
    private val rateLimiter: WooPosLocalRateLimiter,
    private val lockSettings: WooPosLockSettings,
) {
    suspend operator fun invoke(
        canCommit: () -> Boolean = { true },
        invalidateSessions: Boolean = true,
    ) = withContext(NonCancellable) {
        if (invalidateSessions) rateLimiter.onLogout()
        val pins = localPINStore.clearAll(canCommit)
        if (pins.isFailure) {
            if (pins.exceptionOrNull() != WooPosPINError.StaleRequest) {
                WooLog.e(WooLog.T.POS, "Unable to clear local POS PINs")
            }
            return@withContext
        }
        rateLimiter.clearAllAttempts(canCommit).onFailure {
            WooLog.e(WooLog.T.POS, "Unable to clear local POS PIN attempts")
        }
        lockSettings.clear(canCommit)
    }
}
