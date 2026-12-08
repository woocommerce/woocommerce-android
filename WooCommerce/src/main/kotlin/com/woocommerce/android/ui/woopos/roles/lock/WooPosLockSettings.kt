package com.woocommerce.android.ui.woopos.roles.lock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.woocommerce.android.datastore.DataStoreQualifier
import com.woocommerce.android.datastore.DataStoreType
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.LockSettingChanged
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.analyticsProperties
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject

/** Logout clears these preferences with the POS data store. */
class WooPosLockSettings @Inject constructor(
    @DataStoreQualifier(DataStoreType.WOO_POS) private val dataStore: DataStore<Preferences>,
    private val analytics: WooPosRolesAnalyticsTracker,
    private val selectedSite: SelectedSite,
) {
    fun preferences(localSiteId: Int): Flow<WooPosLockPreferences> = dataStore.data
        .map { it.lockPreferences(localSiteId) }
        .retryWhen { error, attempt ->
            if (error !is IOException) return@retryWhen false
            if (attempt == 0L) WooLog.e(WooLog.T.POS, "Unable to read POS lock settings")
            emit(WooPosLockPreferences(locksAfterSale = true))
            delay(READ_RETRY_DELAY_MS)
            true
        }
        .distinctUntilChanged()

    suspend fun update(
        localSiteId: Int,
        change: (WooPosLockPreferences) -> WooPosLockPreferences,
    ): Boolean = try {
        var changes: Map<String, Any> = emptyMap()
        dataStore.edit {
            val previous = it.lockPreferences(localSiteId)
            val saved = change(previous)
            val previousProperties = previous.analyticsProperties
            changes = saved.analyticsProperties.filter { (key, value) -> previousProperties[key] != value }
            it[locksInBackgroundKey(localSiteId)] = saved.locksInBackground
            it[locksAfterSaleKey(localSiteId)] = saved.locksAfterSale
            it[inactivityTimeoutKey(localSiteId)] = saved.inactivityTimeout.minutes
        }
        if (selectedSite.getOrNull()?.id == localSiteId) {
            changes.forEach { (setting, value) -> analytics.track(LockSettingChanged(setting, value.toString())) }
        }
        true
    } catch (e: IOException) {
        WooLog.e(WooLog.T.POS, "Unable to save POS lock settings: ${e.javaClass.simpleName}")
        false
    }

    private fun Preferences.lockPreferences(localSiteId: Int): WooPosLockPreferences {
        val defaults = WooPosLockPreferences()
        val timeout = this[inactivityTimeoutKey(localSiteId)]
        return WooPosLockPreferences(
            locksInBackground = this[locksInBackgroundKey(localSiteId)] ?: defaults.locksInBackground,
            locksAfterSale = this[locksAfterSaleKey(localSiteId)] ?: defaults.locksAfterSale,
            inactivityTimeout = WooPosInactivityLockTimeout.entries.firstOrNull { it.minutes == timeout }
                ?: defaults.inactivityTimeout,
        )
    }

    private companion object {
        const val READ_RETRY_DELAY_MS = 1_000L

        fun locksInBackgroundKey(localSiteId: Int) = booleanPreferencesKey("${localSiteId}_pos_locks_in_background")
        fun locksAfterSaleKey(localSiteId: Int) = booleanPreferencesKey("${localSiteId}_pos_locks_after_sale")
        fun inactivityTimeoutKey(localSiteId: Int) = intPreferencesKey("${localSiteId}_pos_inactivity_lock_minutes")
    }
}
