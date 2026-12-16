package com.woocommerce.android.ui.woopos.roles.pin

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiterTestFixture
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosClearLocalPINDataTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val store: WooPosLocalPINStore = mock()
    private val rateLimiter: WooPosLocalRateLimiter = mock()
    private val settings: WooPosLockSettings = mock()
    private val clearLocalPINData = WooPosClearLocalPINData(store, rateLimiter, settings)

    @Test
    fun `given PIN cleanup fails, when clearing local data, then attempts and containment are preserved`() = runTest {
        // GIVEN
        whenever(store.clearAll(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))

        // WHEN
        assertThat(clearLocalPINData()).isFalse()

        // THEN
        verify(store).clearAll(any())
        verify(rateLimiter, never()).clearAllAttempts(any())
        verifyNoInteractions(settings)
    }

    @Test
    fun `given attempt cleanup fails, when clearing local data, then PIN cleanup still completes`() = runTest {
        // GIVEN
        whenever(store.clearAll(any())).thenReturn(Result.success(Unit))
        whenever(rateLimiter.clearAllAttempts(any())).thenReturn(Result.failure(WooPosPINError.StorageFailure))

        // WHEN
        assertThat(clearLocalPINData(invalidateSessions = false)).isTrue()

        // THEN
        verify(store).clearAll(any())
        verify(rateLimiter).clearAllAttempts(any())
        verify(settings).clear(any())
    }

    @Test
    fun `given login before or after PIN erasure, when startup cleanup runs, then authenticated data is preserved`() =
        runTest {
            listOf(false, true).forEach { loginAfterErasure ->
                // GIVEN
                var authenticated = !loginAfterErasure
                val pins = mutableMapOf<Int, ByteArray>()
                val storage = object : WooPosPINStorage {
                    override fun read(localSiteId: Int): ByteArray? = pins[localSiteId]
                    override fun write(localSiteId: Int, bytes: ByteArray?, canCommit: () -> Boolean): Boolean {
                        if (!canCommit()) return false
                        if (bytes == null) pins.remove(localSiteId) else pins[localSiteId] = bytes
                        return true
                    }
                    override fun clearAll() {
                        pins.clear()
                        authenticated = true
                    }
                }
                val pinStore = WooPosLocalPINStore(storage, coroutineRule.testDispatchers)
                pinStore.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
                val fixture = WooPosLocalRateLimiterTestFixture(coroutineRule.testDispatchers)
                val limiter = fixture.rateLimiter()
                limiter.authenticate(1, "0000")
                val attempts = fixture.records.toMap()
                val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    temporaryFolder.newFolder().resolve("pos.preferences_pb")
                }
                val lockSettings = WooPosLockSettings(dataStore, backgroundScope)
                lockSettings.setPOSActive(1, true) { true }
                lockSettings.update(1) { it.copy(locksAfterSale = true) }
                val cleanup = WooPosClearLocalPINData(pinStore, limiter, lockSettings)

                // WHEN
                val cleared = cleanup(canCommit = { !authenticated }, invalidateSessions = false)

                // THEN
                assertThat(cleared).isEqualTo(loginAfterErasure)
                assertThat(pinStore.getPINs(1).getOrThrow().isEmpty()).isEqualTo(loginAfterErasure)
                assertThat(fixture.records).containsExactlyInAnyOrderEntriesOf(attempts)
                assertThat(lockSettings.shouldReopenPOS(1)).isTrue()
                assertThat(lockSettings.preferences(1).first().locksAfterSale).isTrue()
                assertThat(limiter.logoutVersion.value).isZero()
            }
        }

    @Test
    fun `given suspended PIN cleanup, when the caller cancels, then both stores finish cleanup`() = runTest {
        // GIVEN
        val gate = CompletableDeferred<Unit>()
        whenever(store.clearAll(any())).doSuspendableAnswer {
            gate.await()
            Result.success(Unit)
        }
        whenever(rateLimiter.clearAllAttempts(any())).thenReturn(Result.success(Unit))
        val cleanup = launch { clearLocalPINData() }
        runCurrent()

        // WHEN
        cleanup.cancel()
        gate.complete(Unit)
        cleanup.join()

        // THEN
        assertThat(cleanup.isCancelled).isTrue()
        verify(rateLimiter).clearAllAttempts(any())
        verifyNoInteractions(settings)
    }
}
