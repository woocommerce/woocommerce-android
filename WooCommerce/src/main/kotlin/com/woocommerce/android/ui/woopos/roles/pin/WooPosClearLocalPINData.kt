package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.util.WooLog
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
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
    ): Boolean = withContext(NonCancellable) {
        if (invalidateSessions) rateLimiter.onLogout()
        localPINStore.clearAll(canCommit).onFailure {
            if (it != WooPosPINError.StaleRequest) WooLog.e(WooLog.T.POS, "Unable to clear local POS PINs")
            return@withContext false
        }
        rateLimiter.clearAllAttempts(canCommit).onFailure {
            WooLog.e(WooLog.T.POS, "Unable to clear local POS PIN attempts")
        }
        if (!invalidateSessions) lockSettings.clear(canCommit)
        true
    }
}

internal fun WooPosClearLocalPINData.clearOnStartup(scope: CoroutineScope, account: Lazy<AccountRepository>) {
    fun isAuthenticated() = runCatching { account.get().isUserLoggedIn() }.onFailure {
        WooLog.e(WooLog.T.POS, "Unable to read startup authentication: ${it.javaClass.simpleName}")
    }.getOrDefault(false)

    scope.launch {
        if (!isAuthenticated()) invoke(canCommit = { !isAuthenticated() }, invalidateSessions = false)
    }
}
