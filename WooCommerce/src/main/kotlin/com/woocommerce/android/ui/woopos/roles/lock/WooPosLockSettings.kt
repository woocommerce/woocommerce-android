package com.woocommerce.android.ui.woopos.roles.lock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.woocommerce.android.datastore.DataStoreQualifier
import com.woocommerce.android.datastore.DataStoreType
import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Logout retains protection settings if PIN erasure fails; logged-out startup retries cleanup. */
@Singleton
class WooPosLockSettings @Inject constructor(
    @DataStoreQualifier(DataStoreType.WOO_POS) private val dataStore: DataStore<Preferences>,
    @AppCoroutineScope scope: CoroutineScope,
) {
    private val saved: StateFlow<Preferences?> = dataStore.data
        .retryWhen { error, _ -> (error is IOException).also { if (it) delay(READ_RETRY_DELAY_MS) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun mayReopenPOS(localSiteId: Int): Boolean =
        saved.value.let { it == null || it[activePOSKey(localSiteId)] == true }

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
        dataStore.edit {
            val saved = change(it.lockPreferences(localSiteId))
            it[locksInBackgroundKey(localSiteId)] = saved.locksInBackground
            it[locksAfterSaleKey(localSiteId)] = saved.locksAfterSale
            it[inactivityTimeoutKey(localSiteId)] = saved.inactivityTimeout.minutes
        }
        true
    } catch (e: IOException) {
        WooLog.e(WooLog.T.POS, "Unable to save POS lock settings: ${e.javaClass.simpleName}")
        false
    }

    suspend fun shouldReopenPOS(localSiteId: Int): Boolean = try {
        dataStore.data.first()[activePOSKey(localSiteId)] == true
    } catch (e: IOException) {
        WooLog.e(WooLog.T.POS, "Unable to read active POS mode")
        true
    }

    internal suspend fun setPOSActive(localSiteId: Int, active: Boolean, canCommit: () -> Boolean): Boolean = try {
        var committed = false
        dataStore.edit {
            if (canCommit()) {
                it[activePOSKey(localSiteId)] = active
                committed = true
            }
        }
        committed
    } catch (e: IOException) {
        WooLog.e(WooLog.T.POS, "Unable to save active POS mode")
        false
    }

    internal suspend fun clear(canCommit: () -> Boolean) {
        try {
            dataStore.edit { preferences ->
                if (!canCommit()) return@edit
                protectionKeys(preferences).forEach { preferences.remove(it) }
            }
        } catch (e: IOException) {
            WooLog.e(WooLog.T.POS, "Unable to clear POS lock settings")
        }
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

    internal companion object {
        private const val READ_RETRY_DELAY_MS = 1_000L

        fun retainProtection(preferences: MutablePreferences) {
            val protectedKeys = protectionKeys(preferences)
            preferences.asMap().keys.filterNot { it in protectedKeys }.forEach { preferences.remove(it) }
        }

        private fun protectionKeys(preferences: Preferences): Set<Preferences.Key<*>> = preferences.asMap().keys
            .mapNotNull { it.name.substringBefore('_').toIntOrNull() }.distinct()
            .flatMap { id ->
                listOf(activePOSKey(id), locksInBackgroundKey(id), locksAfterSaleKey(id), inactivityTimeoutKey(id))
            }.toSet()

        private fun activePOSKey(localSiteId: Int) = booleanPreferencesKey("${localSiteId}_pos_active")

        private fun locksInBackgroundKey(localSiteId: Int) =
            booleanPreferencesKey("${localSiteId}_pos_locks_in_background")
        private fun locksAfterSaleKey(localSiteId: Int) = booleanPreferencesKey("${localSiteId}_pos_locks_after_sale")
        private fun inactivityTimeoutKey(localSiteId: Int) =
            intPreferencesKey("${localSiteId}_pos_inactivity_lock_minutes")
    }
}
