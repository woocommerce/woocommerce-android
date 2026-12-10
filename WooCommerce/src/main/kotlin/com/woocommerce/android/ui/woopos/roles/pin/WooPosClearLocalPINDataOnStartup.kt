package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.tools.connectionType
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsStore
import org.wordpress.android.fluxc.store.AccountStore
import javax.inject.Inject

class WooPosClearLocalPINDataOnStartup @Inject constructor(
    private val accountStore: AccountStore,
    private val selectedSite: SelectedSite,
    private val applicationPasswordsStore: ApplicationPasswordsStore,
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
        accountStore.hasAccessToken() || selectedSite.getOrNull()?.let { site ->
            val hasSiteCredentials = !site.username.isNullOrEmpty() && !site.password.isNullOrEmpty()
            site.connectionType == SiteConnectionType.ApplicationPasswords &&
                (hasSiteCredentials || applicationPasswordsStore.hasCredentials(site))
        } == true
    }.onFailure {
        WooLog.e(WooLog.T.POS, "Unable to read startup authentication: ${it.javaClass.simpleName}")
    }.getOrDefault(false)
}
