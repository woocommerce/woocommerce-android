package com.woocommerce.android.ui.woopos.roles.lock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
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
    private val lockSettings = WooPosLockSettings(dataStore)

    @After
    fun tearDown() {
        Files.deleteIfExists(file)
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
            val result = WooPosLockSettings(failingDataStore).update(SITE_ID) { it.copy(locksAfterSale = true) }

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
            val observed = WooPosLockSettings(flakyDataStore).preferences(SITE_ID).take(2).toList()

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
        val preferences = WooPosLockSettings(failingDataStore).preferences(SITE_ID).first()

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
        val reopens = WooPosLockSettings(failingDataStore).shouldReopenPOS(SITE_ID)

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
    }
}
