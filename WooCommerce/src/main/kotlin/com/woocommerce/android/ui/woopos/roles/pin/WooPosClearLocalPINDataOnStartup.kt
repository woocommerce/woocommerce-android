package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.util.WooLog
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

class WooPosClearLocalPINDataOnStartup @Inject constructor(
    private val accountRepository: Lazy<AccountRepository>,
    private val clearLocalPINData: WooPosClearLocalPINData,
    @AppCoroutineScope private val appCoroutineScope: CoroutineScope,
) {
    operator fun invoke() {
        appCoroutineScope.launch {
            if (!isAuthenticated()) {
                clearLocalPINData(canCommit = { !isAuthenticated() }, invalidateSessions = false)
            }
        }
    }

    private fun isAuthenticated(): Boolean = runCatching {
        accountRepository.get().isUserLoggedIn()
    }.onFailure {
        WooLog.e(WooLog.T.POS, "Unable to read startup authentication: ${it.javaClass.simpleName}")
    }.getOrDefault(false)
}
