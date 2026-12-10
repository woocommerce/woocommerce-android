package com.woocommerce.android.ui.woopos.roles.pin

import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosLocalPINStoreTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()
    private val storage = MemoryStorage()
    private val store = WooPosLocalPINStore(storage, coroutineRule.testDispatchers)
    private val authenticator = WooPosPINAuthenticator(coroutineRule.testDispatchers)

    @Test
    fun `given queued startup cleanup, when authentication and PIN creation win, then the new PIN survives`() = runTest {
        // GIVEN
        var authenticated = false
        val cleanup = async { store.clearAll { !authenticated } }

        // WHEN
        authenticated = true
        store.setPIN(1, WooPosLocalRole.ADMIN, "1111").getOrThrow()
        val result = cleanup.await()

        // THEN
        assertThat(result.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "1111").getOrThrow())
            .isEqualTo(WooPosLocalRole.ADMIN)
    }

    @Test
    fun `given no Admin PIN, when reading PINs, then protection is off`() = runTest {
        assertThat(store.getPINs(1).getOrThrow()).isEmpty()
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "1234").getOrThrow()).isNull()
        WooPosLocalRole.entries.filter { it != WooPosLocalRole.ADMIN }.forEach { role ->
            assertThat(store.setPIN(1, role, "5678").exceptionOrNull())
                .isEqualTo(WooPosPINError.AdminRequired)
        }
        assertThat(storage.writtenSiteIds).isEmpty()
    }

    @Test
    fun `given Admin and Cashier PINs, when authenticating, then each has its permission set`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(1, WooPosLocalRole.CASHIER, "5678").getOrThrow()

        // THEN
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "1234").getOrThrow()?.capabilities)
            .containsExactlyInAnyOrderElementsOf(WooPosCapability.entries)
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "5678").getOrThrow()?.capabilities)
            .containsExactlyInAnyOrder(
                WooPosCapability.PROCESS_SALES,
                WooPosCapability.VIEW_ORDERS,
                WooPosCapability.APPLY_COUPONS
            )
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "9999").getOrThrow()).isNull()
    }

    @Test
    fun `given same PIN for both roles, when setting either role, then the existing PINs remain`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(1, WooPosLocalRole.CASHIER, "5678").getOrThrow()

        // THEN
        assertThat(store.setPIN(1, WooPosLocalRole.CASHIER, "1234").exceptionOrNull())
            .isEqualTo(WooPosPINError.MatchesOtherRole)
        assertThat(store.setPIN(1, WooPosLocalRole.ADMIN, "5678").exceptionOrNull())
            .isEqualTo(WooPosPINError.MatchesOtherRole)
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "1234").getOrThrow()).isNotNull()
        assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "5678").getOrThrow()).isNotNull()
    }

    @Test
    fun `given a saved PIN, when the same role is created again, then its PIN is preserved`() = runTest {
        // GIVEN
        store.createPIN(1, WooPosLocalRole.ADMIN, "1234", canCommit = { true }).getOrThrow()
        store.createPIN(1, WooPosLocalRole.CASHIER, "5678", canCommit = { true }).getOrThrow()

        // WHEN
        val admin = store.createPIN(1, WooPosLocalRole.ADMIN, "9012", canCommit = { true })
        val cashier = store.createPIN(1, WooPosLocalRole.CASHIER, "3456", canCommit = { true })

        // THEN
        assertThat(admin.exceptionOrNull()).isEqualTo(WooPosPINError.AlreadyExists)
        assertThat(cashier.exceptionOrNull()).isEqualTo(WooPosPINError.AlreadyExists)
        assertThat(storage.writtenSiteIds).containsExactly(1, 1)
        val pins = store.getPINs(1).getOrThrow()
        assertThat(pins.getValue(WooPosLocalRole.ADMIN).matches("1234")).isTrue()
        assertThat(pins.getValue(WooPosLocalRole.CASHIER).matches("5678")).isTrue()
    }

    @Test
    fun `given a missing role, when its PIN is replaced, then the stored records stay unchanged`() = runTest {
        // GIVEN
        store.createPIN(1, WooPosLocalRole.ADMIN, "1234", canCommit = { true }).getOrThrow()
        val adminRecord = storage.entries.getValue(1).copyOf()

        // WHEN
        val missingCashier = store.replacePIN(1, WooPosLocalRole.CASHIER, "5678", canCommit = { true })
        val missingAdmin = store.replacePIN(2, WooPosLocalRole.ADMIN, "5678", canCommit = { true })

        // THEN
        assertThat(missingCashier.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        assertThat(missingAdmin.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        assertThat(storage.writtenSiteIds).containsExactly(1)
        assertThat(storage.entries.keys).containsExactly(1)
        assertThat(storage.entries.getValue(1)).containsExactly(*adminRecord)
    }

    @Test
    fun `given both PINs, when Cashier PIN is replaced, then the Admin PIN is preserved`() = runTest {
        // GIVEN
        store.createPIN(1, WooPosLocalRole.ADMIN, "1234", canCommit = { true }).getOrThrow()
        store.createPIN(1, WooPosLocalRole.CASHIER, "5678", canCommit = { true }).getOrThrow()

        // WHEN
        store.replacePIN(1, WooPosLocalRole.CASHIER, "9012", canCommit = { true }).getOrThrow()

        // THEN
        val pins = store.getPINs(1).getOrThrow()
        assertThat(pins.getValue(WooPosLocalRole.ADMIN).matches("1234")).isTrue()
        assertThat(pins.getValue(WooPosLocalRole.CASHIER).matches("5678")).isFalse()
        assertThat(pins.getValue(WooPosLocalRole.CASHIER).matches("9012")).isTrue()
        assertThat(storage.writtenSiteIds).containsExactly(1, 1, 1)
    }

    @Test
    fun `given an Admin PIN, when checking Cashier PIN uniqueness, then a match fails without writing`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()

        // WHEN
        val duplicate = store.validatePINUniqueness(1, WooPosLocalRole.CASHIER, "1234")
        val unique = store.validatePINUniqueness(1, WooPosLocalRole.CASHIER, "5678")

        // THEN
        assertThat(duplicate.exceptionOrNull()).isEqualTo(WooPosPINError.MatchesOtherRole)
        assertThat(unique.isSuccess).isTrue()
        assertThat(storage.writtenSiteIds).containsExactly(1)
    }

    @Test
    fun `given a configured store, when switching stores and recreating repository, then PINs stay separate`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(2, WooPosLocalRole.ADMIN, "5678").getOrThrow()
        val recreatedStore = WooPosLocalPINStore(storage, coroutineRule.testDispatchers)
        val recreated = WooPosPINAuthenticator(coroutineRule.testDispatchers)

        // THEN
        assertThat(recreated.authenticate(recreatedStore.getPINs(1).getOrThrow(), "1234").getOrThrow()).isNotNull()
        assertThat(recreated.authenticate(recreatedStore.getPINs(2).getOrThrow(), "1234").getOrThrow()).isNull()
        assertThat(recreated.authenticate(recreatedStore.getPINs(2).getOrThrow(), "5678").getOrThrow()).isNotNull()
    }

    @Test
    fun `given a non-Admin PIN, when it is removed, then only Admin remains`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        WooPosLocalRole.entries.filter { it != WooPosLocalRole.ADMIN }.forEach { role ->
            store.setPIN(1, role, "5678").getOrThrow()

            // WHEN
            store.removePIN(1, role, canCommit = { true }).getOrThrow()

            // THEN
            assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "1234").getOrThrow()).isNotNull()
            assertThat(authenticator.authenticate(store.getPINs(1).getOrThrow(), "5678").getOrThrow()).isNull()
            assertThat(store.getPINs(1).getOrThrow()).hasSize(1)
        }
    }

    @Test
    fun `given both PINs, when Admin PIN is removed, then both PINs are removed only from that store`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(1, WooPosLocalRole.CASHIER, "5678").getOrThrow()
        store.setPIN(2, WooPosLocalRole.ADMIN, "0000").getOrThrow()

        // WHEN
        store.removePIN(1, WooPosLocalRole.ADMIN, canCommit = { true }).getOrThrow()

        // THEN
        assertThat(store.getPINs(1).getOrThrow()).isEmpty()
        assertThat(store.getPINs(2).getOrThrow()).hasSize(1)
    }

    @Test
    fun `given multiple stores, when clearing for logout, then all local PINs are removed`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(2, WooPosLocalRole.ADMIN, "5678").getOrThrow()

        // WHEN
        store.clearAll().getOrThrow()

        // THEN
        assertThat(store.getPINs(1).getOrThrow()).isEmpty()
        assertThat(store.getPINs(2).getOrThrow()).isEmpty()
    }

    @Test
    fun `given invalid PIN formats, when setting PINs, then each is rejected without storage writes`() = runTest {
        val unreadable = byteArrayOf(1, 2, 3)
        storage.entries[1] = unreadable
        listOf("", "123", "12345", "12a4", "１２３４", "١٢٣٤", " 123", "123\n").forEach { pin ->
            assertThat(store.setPIN(1, WooPosLocalRole.ADMIN, pin).exceptionOrNull())
                .isEqualTo(WooPosPINError.InvalidFormat)
        }
        assertThat(storage.writtenSiteIds).isEmpty()
        assertThat(storage.entries.getValue(1)).containsExactly(*unreadable)
    }

    @Test
    fun `given invalid site identity, when changing PINs, then storage is unchanged`() = runTest {
        // GIVEN
        val records = mapOf(0 to byteArrayOf(0), -1 to byteArrayOf(-1), 1 to byteArrayOf(1))
        storage.entries.putAll(records)

        // WHEN
        listOf(0, -1).forEach { siteId ->
            WooPosLocalRole.entries.forEach { role ->
                assertThat(store.setPIN(siteId, role, "1234").exceptionOrNull())
                    .isEqualTo(WooPosPINError.StorageFailure)
                assertThat(store.removePIN(siteId, role, canCommit = { true }).exceptionOrNull())
                    .isEqualTo(WooPosPINError.StorageFailure)
            }
        }

        // THEN
        assertThat(storage.writtenSiteIds).isEmpty()
        assertThat(storage.entries).isEqualTo(records)
    }

    @Test
    fun `given malformed records, when reading or replacing PINs, then storage fails and records are preserved`() = runTest {
        // GIVEN
        storage.entries[1] = byteArrayOf(1, 2, 3)

        // THEN
        assertThat(store.getPINs(1).exceptionOrNull()).isEqualTo(WooPosPINError.StorageFailure)
        assertThat(store.setPIN(1, WooPosLocalRole.ADMIN, "1234").exceptionOrNull())
            .isEqualTo(WooPosPINError.StorageFailure)
        assertThat(storage.entries[1]).containsExactly(1, 2, 3)
    }

    @Test
    fun `given unreadable secure storage, when reading PINs, then failure is not protection off`() = runTest {
        // GIVEN
        val failingStorage: WooPosPINStorage = mock {
            on { read(any()) } doThrow IllegalStateException("Keystore unavailable")
        }
        val failingStore = WooPosLocalPINStore(failingStorage, coroutineRule.testDispatchers)

        // THEN
        assertThat(failingStore.getPINs(1).exceptionOrNull()).isEqualTo(WooPosPINError.StorageFailure)
    }

    @Test
    fun `given cancelled storage operation, when reading PINs, then cancellation propagates`() = runTest {
        // GIVEN
        val cancelledStorage: WooPosPINStorage = mock()
        whenever(cancelledStorage.read(1)).thenThrow(CancellationException())
        val cancelledStore = WooPosLocalPINStore(cancelledStorage, coroutineRule.testDispatchers)

        // WHEN
        val failure = runCatching { cancelledStore.getPINs(1) }.exceptionOrNull()

        // THEN
        assertThat(failure).isInstanceOf(CancellationException::class.java)
    }

    @Test
    fun `given an unreadable record, when removing Admin PIN, then it can still be erased`() = runTest {
        // GIVEN
        storage.entries[1] = byteArrayOf(1, 2, 3)

        // WHEN
        store.removePIN(1, WooPosLocalRole.ADMIN, canCommit = { true }).getOrThrow()

        // THEN
        assertThat(storage.entries).isEmpty()
    }

    @Test
    fun `given an expired editor, when replacing a PIN, then the old PIN stays usable`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(1, WooPosLocalRole.CASHIER, "5678").getOrThrow()

        // WHEN
        val result = store.replacePIN(1, WooPosLocalRole.ADMIN, "9012") { false }

        // THEN
        assertThat(result.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        val pins = store.getPINs(1).getOrThrow()
        assertThat(pins.getValue(WooPosLocalRole.ADMIN).matches("1234")).isTrue()
        assertThat(pins.getValue(WooPosLocalRole.CASHIER).matches("5678")).isTrue()
        assertThat(storage.writtenSiteIds).containsExactly(1, 1)
    }

    @Test
    fun `given an expired approval, when removing protection, then both PINs remain`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()
        store.setPIN(1, WooPosLocalRole.CASHIER, "5678").getOrThrow()

        // WHEN
        val result = store.removePIN(1, WooPosLocalRole.ADMIN) { false }

        // THEN
        assertThat(result.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        assertThat(store.getPINs(1).getOrThrow().keys)
            .containsExactlyInAnyOrder(WooPosLocalRole.ADMIN, WooPosLocalRole.CASHIER)
        assertThat(storage.writtenSiteIds).containsExactly(1, 1)
    }

    @Test
    fun `given cancelled Cashier setup, when creating the PIN, then Admin protection stays unchanged`() = runTest {
        // GIVEN
        store.setPIN(1, WooPosLocalRole.ADMIN, "1234").getOrThrow()

        // WHEN
        val result = store.createPIN(1, WooPosLocalRole.CASHIER, "5678") { false }

        // THEN
        assertThat(result.exceptionOrNull()).isEqualTo(WooPosPINError.StaleRequest)
        assertThat(store.getPINs(1).getOrThrow().keys).containsExactly(WooPosLocalRole.ADMIN)
        assertThat(storage.writtenSiteIds).containsExactly(1)
    }

    private class MemoryStorage : WooPosPINStorage {
        val entries = mutableMapOf<Int, ByteArray>()
        val writtenSiteIds = mutableListOf<Int>()
        override fun read(localSiteId: Int): ByteArray? = entries[localSiteId]
        override fun write(localSiteId: Int, bytes: ByteArray?, canCommit: () -> Boolean): Boolean {
            if (!canCommit()) return false
            writtenSiteIds.add(localSiteId)
            if (bytes == null) entries.remove(localSiteId) else entries[localSiteId] = bytes
            return true
        }
        override fun clearAll() = entries.clear()
    }
}
