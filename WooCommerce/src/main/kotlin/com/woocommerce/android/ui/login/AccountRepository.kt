package com.woocommerce.android.ui.login

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.woocommerce.android.AppPrefs
import com.woocommerce.android.OnChangedException
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.config.LoggedOutFeatureFlagsFetcher
import com.woocommerce.android.config.WPComRemoteFeatureFlagRepository
import com.woocommerce.android.datastore.DataStoreQualifier
import com.woocommerce.android.datastore.DataStoreType
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.notifications.push.PushNotificationRepository
import com.woocommerce.android.notifications.push.RegisterDevice
import com.woocommerce.android.support.zendesk.ZendeskSettings
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.common.webview.ClearWebViewData
import com.woocommerce.android.ui.sitepicker.sitevisibility.VisibleWooSitesDataStore
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.pin.WooPosClearLocalPINData
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T.LOGIN
import com.woocommerce.android.util.dispatchAndAwait
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.generated.AccountActionBuilder
import org.wordpress.android.fluxc.generated.SiteActionBuilder
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.SiteCookieJar
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsStore
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.AccountStore.OnAccountChanged
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.account.CloseAccountStore
import org.wordpress.android.fluxc.store.account.CloseAccountStore.CloseAccountErrorType
import javax.inject.Inject

class AccountRepository @Inject constructor(
    private val accountStore: AccountStore,
    private val siteStore: SiteStore,
    private val closeAccountStore: CloseAccountStore,
    private val selectedSite: SelectedSite,
    private val dispatcher: Dispatcher,
    private val zendeskSettings: ZendeskSettings,
    private val prefs: AppPrefs,
    @AppCoroutineScope private val appCoroutineScope: CoroutineScope,
    private val siteVisibilityDataStore: VisibleWooSitesDataStore,
    private val dispatchers: CoroutineDispatchers,
    private val pushNotificationRepository: PushNotificationRepository,
    private val registerDevice: RegisterDevice,
    @DataStoreQualifier(DataStoreType.WOO_POS) private val posDataStore: DataStore<Preferences>,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    private val clearLocalPINData: WooPosClearLocalPINData,
    private val remoteFeatureFlagRepository: WPComRemoteFeatureFlagRepository,
    private val loggedOutFeatureFlagsFetcher: LoggedOutFeatureFlagsFetcher,
    private val notificationMessageHandler: NotificationMessageHandler,
    private val applicationPasswordsStore: ApplicationPasswordsStore,
    private val clearWebViewData: ClearWebViewData,
    private val siteCookieJar: SiteCookieJar,
) {
    fun getUserAccount(): AccountModel? = accountStore.account.takeIf { it.userId != 0L }

    suspend fun fetchUserAccount(): Result<Unit> {
        val event: OnAccountChanged = dispatcher.dispatchAndAwait(AccountActionBuilder.newFetchAccountAction())

        return when {
            event.isError -> Result.failure(OnChangedException(event.error))
            else -> Result.success(Unit)
        }
    }

    fun isUserLoggedIn(): Boolean {
        return accountStore.hasAccessToken() ||
            (selectedSite.connectionType == SiteConnectionType.ApplicationPasswords)
    }

    fun getCurrentSessionLabel(): String? {
        return when {
            accountStore.hasAccessToken() -> {
                getUserAccount()?.let { account ->
                    account.email?.trim()?.takeIf { it.isNotEmpty() }
                        ?: account.userName?.trim()?.takeIf { it.isNotEmpty() }?.let { "@$it" }
                } ?: selectedSite.getOrNull()?.displayHostOrName()
            }
            selectedSite.connectionType == SiteConnectionType.ApplicationPasswords ->
                selectedSite.getOrNull()?.displayHostOrName()
            else -> null
        }
    }

    private fun SiteModel.displayHostOrName(): String? =
        url?.trim()?.toHttpUrlOrNull()?.host
            ?: url?.trim()?.takeIf { it.isNotEmpty() }
            ?: name?.trim()?.takeIf { it.isNotEmpty() }

    suspend fun logout(): Boolean {
        if (!isUserLoggedIn()) {
            withContext(NonCancellable) {
                clearLocalPINData()
                siteCookieJar.clear()
                clearWebViewData()
            }
            return true
        }

        // Capture the site before the suspension points below, it may be reset while we are suspended.
        val applicationPasswordSite = selectedSite.getOrNull()

        registerDevice.cancelInProgressRegistration()
        pushNotificationRepository.unregisterDeviceFromPushNotifications()

        return if (accountStore.hasAccessToken()) {
            logoutWpComAccount()
        } else {
            logoutApplicationPasswordAccount(applicationPasswordSite)
        }
    }

    suspend fun logoutInvoluntarily(reason: InvoluntaryLogoutReason): Boolean {
        if (!isUserLoggedIn()) return logout()

        analyticsTracker.track(
            AnalyticsEvent.ACCOUNT_INVOLUNTARY_LOGOUT,
            mapOf(AnalyticsTracker.KEY_REASON to reason.trackingValue)
        )
        return logout()
    }

    suspend fun closeAccount(): CloseAccountResult {
        val result = closeAccountStore.closeAccount()
        return if (result.isError) {
            when (result.error.type) {
                CloseAccountErrorType.EXISTING_ATOMIC_SITES -> CloseAccountResult.Error(hasActiveStores = true)
                CloseAccountErrorType.GENERIC_ERROR -> CloseAccountResult.Error(hasActiveStores = false)
            }
        } else {
            withContext(NonCancellable) {
                val event: OnAccountChanged = dispatcher.dispatchAndAwait(AccountActionBuilder.newSignOutAction())
                if (event.isError) {
                    WooLog.d(LOGIN, "Error while trying to log out after successfully closing the account")
                    CloseAccountResult.Error(hasActiveStores = false)
                } else {
                    cleanup()
                    CloseAccountResult.Success
                }
            }
        }
    }

    private suspend fun cleanup() {
        val pinsCleared = clearLocalPINData()
        siteCookieJar.clear()
        clearWebViewData()

        // Reset analytics
        AnalyticsTracker.flush()
        AnalyticsTracker.clearAllData()
        zendeskSettings.clearIdentity()

        // Wipe user-specific preferences and data stores
        appCoroutineScope.launch {
            prefs.resetUserPreferences()
            siteVisibilityDataStore.clearAll()
            posDataStore.edit {
                if (pinsCleared) it.clear() else WooPosLockSettings.retainProtection(it)
            }
        }

        selectedSite.reset()
        notificationMessageHandler.removeAllNotificationsFromSystemsBar()

        // Launched separately so logout doesn't wait for an in-flight flags fetch to release the cache lock.
        appCoroutineScope.launch {
            remoteFeatureFlagRepository.clearCachedFeatureFlags()
            loggedOutFeatureFlagsFetcher.fetchInBackground()
        }

        // Delete sites
        dispatcher.dispatch(SiteActionBuilder.newRemoveAllSitesAction())
    }

    private suspend fun logoutWpComAccount(): Boolean = withContext(NonCancellable) {
        val event: OnAccountChanged = dispatcher.dispatchAndAwait(AccountActionBuilder.newSignOutAction())
        if (event.isError) {
            WooLog.e(
                LOGIN,
                "Account error [type = ${event.causeOfChange}] : " +
                    "${event.error.type} > ${event.error.message}"
            )
            return@withContext false
        }

        deleteApplicationPasswordsOfUserSites()
        completeLogout()
        true
    }

    private suspend fun logoutApplicationPasswordAccount(site: SiteModel?): Boolean = withContext(NonCancellable) {
        if (site != null) {
            // Wait for the deletion before the cleanup resets the selected site, which can kill the process.
            withTimeoutOrNull(APP_PASSWORD_DELETION_TIMEOUT_MS) { deleteApplicationPassword(site).join() }
                ?: WooLog.w(LOGIN, "Application password deletion is taking too long, continuing with logout")
            // The server may have refused the revocation, so drop the local copy regardless.
            applicationPasswordsStore.deleteCredentials(site)
        } else {
            WooLog.w(LOGIN, "Skipping application password deletion, the selected site is not available")
        }
        completeLogout()
        true
    }

    private suspend fun completeLogout() {
        AnalyticsTracker.track(AnalyticsEvent.ACCOUNT_LOGOUT)
        cleanup()
    }

    private suspend fun deleteApplicationPasswordsOfUserSites() {
        val sites = withContext(dispatchers.io) {
            siteStore.sitesAccessedViaWPComRest
        }

        // Start deleting passwords asynchronously in the background
        sites.forEach { site ->
            deleteApplicationPassword(site)
        }
    }

    private fun deleteApplicationPassword(site: SiteModel): Job {
        return appCoroutineScope.launch {
            val result = siteStore.deleteApplicationPassword(site)
            val siteId = site.siteId.takeIf { it != 0L }
            if (result.isError) {
                WooLog.e(
                    LOGIN,
                    "Error deleting application password: ${siteId?.let { "Site Id: $it - " }.orEmpty()}" +
                        "${result.error.errorCode} > ${result.error.message}"
                )
            } else {
                WooLog.i(LOGIN, "Application password deleted${siteId?.let { " for site Id: $it" }.orEmpty()}")
            }
        }
    }

    sealed class CloseAccountResult {
        object Success : CloseAccountResult()
        data class Error(val hasActiveStores: Boolean) : CloseAccountResult()
    }

    companion object {
        private const val APP_PASSWORD_DELETION_TIMEOUT_MS = 5_000L
    }
}

enum class InvoluntaryLogoutReason(val trackingValue: String) {
    INVALID_TOKEN("invalid_token"),
    APPLICATION_PASSWORDS_DISABLED("application_passwords_disabled"),
    APPLICATION_PASSWORD_UNAUTHORIZED("application_password_unauthorized"),
    SITE_CREDENTIALS_REJECTED("site_credentials_rejected"),
    WOOCOMMERCE_NOT_AVAILABLE("woocommerce_not_available")
}
