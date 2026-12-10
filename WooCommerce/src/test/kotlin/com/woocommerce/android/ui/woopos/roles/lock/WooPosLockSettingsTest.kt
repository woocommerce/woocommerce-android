package com.woocommerce.android.ui.woopos.roles.lock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Test
import org.mockito.kotlin.mock
import java.io.IOException
import java.nio.file.Files

class WooPosLockSettingsTest {
    private val file = Files.createTempFile("woopos_lock_settings_test", ".preferences_pb").also {
        Files.deleteIfExists(it)
    }
    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.createWithPath(
        produceFile = { file.toString().toPath() }
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lockSettings = WooPosLockSettings(dataStore, scope)
    private val idleScope = CoroutineScope(Job().apply { cancel() })

    @After
    fun tearDown() {
        scope.cancel()
        Files.deleteIfExists(file)
    }

    @Test
    fun `given authentication wins, when queued cleanup runs, then current lock settings remain`() = runTest {
        // GIVEN
        lockSettings.setPOSActive(SITE_ID, true) { true }
        lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }

        // WHEN
        lockSettings.clear { false }

        // THEN
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isTrue()
        assertThat(lockSettings.preferences(SITE_ID).first().locksAfterSale).isTrue()
    }

    @Test
    fun `given settings for two stores, when local protection data is cleared, then defaults return and other POS data stays`() = runTest {
        // GIVEN
        val other = intPreferencesKey("catalog_sync_version")
        dataStore.edit { it[other] = 3 }
        listOf(SITE_ID, SITE_ID + 1).forEach { id ->
            lockSettings.setPOSActive(id, true) { true }
            lockSettings.update(id) { it.copy(locksInBackground = false, locksAfterSale = true) }
        }

        // WHEN
        lockSettings.clear()

        // THEN
        listOf(SITE_ID, SITE_ID + 1).forEach { id ->
            assertThat(lockSettings.shouldReopenPOS(id)).isFalse()
            assertThat(lockSettings.preferences(id).first()).isEqualTo(WooPosLockPreferences())
        }
        assertThat(dataStore.data.first()[other]).isEqualTo(3)
    }

    @Test
    fun `given active POS, when its marker is cleared, then only that store stops reopening`() = runTest {
        // GIVEN
        lockSettings.setPOSActive(SITE_ID, true) { true }
        lockSettings.setPOSActive(SITE_ID + 1, true) { true }

        // WHEN
        lockSettings.setPOSActive(SITE_ID, false) { true }

        // THEN
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isFalse()
        assertThat(lockSettings.shouldReopenPOS(SITE_ID + 1)).isTrue()
    }

    @Test
    fun `given saved settings are not loaded yet, when checking whether POS may reopen, then it may`() {
        // GIVEN
        val loading = mock<DataStore<Preferences>> { on { data }.thenReturn(flow { awaitCancellation() }) }

        // WHEN
        val mayReopen = WooPosLockSettings(loading, scope).mayReopenPOS(SITE_ID)

        // THEN
        assertThat(mayReopen).isTrue()
    }

    @Test
    fun `given saved settings cannot be read, when checking whether POS may reopen, then it may`() {
        // GIVEN
        val failing = mock<DataStore<Preferences>> { on { data }.thenReturn(flow { throw IOException() }) }

        // WHEN
        val mayReopen = WooPosLockSettings(failing, scope).mayReopenPOS(SITE_ID)

        // THEN
        assertThat(mayReopen).isTrue()
    }

    @Test
    fun `given no active POS is saved, when checking whether POS may reopen, then it may not`() = runTest {
        // GIVEN
        lockSettings.setPOSActive(SITE_ID + 1, true) { true }

        // WHEN
        awaitMayReopen(SITE_ID + 1, expected = true)

        // THEN
        assertThat(lockSettings.mayReopenPOS(SITE_ID)).isFalse()
    }

    @Test
    fun `given POS becomes active and then exits, when checking whether POS may reopen, then it follows the marker`() =
        runTest {
            // GIVEN
            lockSettings.setPOSActive(SITE_ID, true) { true }
            awaitMayReopen(SITE_ID, expected = true)

            // WHEN
            lockSettings.setPOSActive(SITE_ID, false) { true }

            // THEN
            awaitMayReopen(SITE_ID, expected = false)
        }

    @Test
    fun `given active POS, when the POS data store is cleared on logout, then POS may not reopen`() = runTest {
        // GIVEN
        lockSettings.setPOSActive(SITE_ID, true) { true }
        awaitMayReopen(SITE_ID, expected = true)

        // WHEN
        dataStore.edit { it.clear() }

        // THEN
        awaitMayReopen(SITE_ID, expected = false)
    }

    private suspend fun awaitMayReopen(siteId: Int, expected: Boolean) = withContext(Dispatchers.Default) {
        withTimeout(WAIT_MS) {
            while (lockSettings.mayReopenPOS(siteId) != expected) delay(POLL_MS)
        }
    }

    @Test
    fun `given retired authority, when an old marker write reaches storage, then POS stays cleared`() = runTest {
        // GIVEN
        lockSettings.setPOSActive(SITE_ID, false) { true }

        // WHEN
        lockSettings.setPOSActive(SITE_ID, true) { false }

        // THEN
        assertThat(lockSettings.shouldReopenPOS(SITE_ID)).isFalse()
    }

    @Test
    fun `given nothing saved, when reading, then the iOS defaults apply`() = runTest {
        assertThat(lockSettings.preferences(SITE_ID).first()).isEqualTo(
            WooPosLockPreferences(
                locksInBackground = true,
                locksAfterSale = false,
                inactivityTimeout = WooPosInactivityLockTimeout.FIVE_MINUTES,
            )
        )
    }

    @Test
    fun `when preferences are saved, then they are read back for that store only`() = runTest {
        // GIVEN
        val saved = WooPosLockPreferences(
            locksInBackground = false,
            locksAfterSale = true,
            inactivityTimeout = WooPosInactivityLockTimeout.NEVER,
        )

        // WHEN
        val result = lockSettings.update(SITE_ID) { saved }

        // THEN
        assertThat(result).isTrue()
        assertThat(lockSettings.preferences(SITE_ID).first()).isEqualTo(saved)
        assertThat(lockSettings.preferences(SITE_ID + 1).first()).isEqualTo(WooPosLockPreferences())
    }

    @Test
    fun `given two quick changes, when both are saved, then each keeps the other`() = runTest {
        // WHEN
        lockSettings.update(SITE_ID) { it.copy(locksAfterSale = true) }
        lockSettings.update(SITE_ID) { it.copy(locksInBackground = false) }

        // THEN
        assertThat(lockSettings.preferences(SITE_ID).first())
            .isEqualTo(WooPosLockPreferences(locksAfterSale = true, locksInBackground = false))
    }

    @Test
    fun `given storage cannot be written, when preferences are saved, then the caller receives a failed result`() =
        runTest {
            // GIVEN
            val failingDataStore = object : DataStore<Preferences> {
                override val data = emptyFlow<Preferences>()
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                    throw IOException()
            }

            // WHEN
            val result = WooPosLockSettings(failingDataStore, scope).update(SITE_ID) { it.copy(locksAfterSale = true) }

            // THEN
            assertThat(result).isFalse()
        }

    @Test
    fun `given a transient read failure, when storage recovers, then the same observer receives saved settings`() =
        runTest {
            // GIVEN
            var readAttempts = 0
            val timeoutKey = intPreferencesKey("${SITE_ID}_pos_inactivity_lock_minutes")
            val flakyDataStore = mock<DataStore<Preferences>> {
                on { data }.thenReturn(
                    flow {
                        if (readAttempts++ == 0) throw IOException()
                        emit(preferencesOf(timeoutKey to 1))
                    }
                )
            }

            // WHEN
            val observed = WooPosLockSettings(flakyDataStore, idleScope).preferences(SITE_ID).take(2).toList()

            // THEN
            assertThat(observed).containsExactly(
                WooPosLockPreferences(locksAfterSale = true),
                WooPosLockPreferences(inactivityTimeout = WooPosInactivityLockTimeout.ONE_MINUTE),
            )
        }

    @Test
    fun `given settings cannot be read, when checking after-sale protection, then it stays enabled`() = runTest {
        // GIVEN
        val failingDataStore = mock<DataStore<Preferences>> {
            on { data }.thenReturn(flow { throw IOException() })
        }

        // WHEN
        val preferences = WooPosLockSettings(failingDataStore, scope).preferences(SITE_ID).first()

        // THEN
        assertThat(preferences.locksAfterSale).isTrue()
    }

    @Test
    fun `given the active POS marker cannot be read, when checking reopen, then POS reopens`() = runTest {
        // GIVEN
        val failingDataStore = mock<DataStore<Preferences>> {
            on { data }.thenReturn(flow { throw IOException() })
        }

        // WHEN
        val reopens = WooPosLockSettings(failingDataStore, scope).shouldReopenPOS(SITE_ID)

        // THEN
        assertThat(reopens).isTrue()
    }

    @Test
    fun `given an unknown saved timeout, when reading, then the default timeout applies`() = runTest {
        // GIVEN
        dataStore.edit { it[intPreferencesKey("${SITE_ID}_pos_inactivity_lock_minutes")] = 7 }

        // WHEN
        val preferences = lockSettings.preferences(SITE_ID).first()

        // THEN
        assertThat(preferences.inactivityTimeout).isEqualTo(WooPosInactivityLockTimeout.FIVE_MINUTES)
    }

    private companion object {
        const val SITE_ID = 1
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
