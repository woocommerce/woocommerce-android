package com.woocommerce.android.ui.woopos.roles.forgotpin

import android.content.Context
import com.woocommerce.android.model.User
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.common.UserEligibilityFetcher
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINError
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINHash
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosPINResetReminderTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private var site: SiteModel? = site(remoteId = 100, username = "merchant")
    private var account: AccountModel? = AccountModel().apply { userId = 7 }
    private var pins: Result<Map<WooPosLocalRole, WooPosPINHash>> = Result.success(emptyMap())

    private val context: Context by lazy { mock { on { noBackupFilesDir } doReturn temporaryFolder.root } }
    private val selectedSite: SelectedSite = mock { on { getOrNull() } doAnswer { site } }
    private val accountRepository: AccountRepository = mock { on { getUserAccount() } doAnswer { account } }
    private val pinStore: WooPosLocalPINStore = mock()
    private val userEligibilityFetcher: UserEligibilityFetcher = mock()

    @Test
    fun `given no Forgot PIN sign-out, when POS opens, then no reminder is due`() = runTest {
        assertThat(reminder().findPending()).isNull()
    }

    @Test
    fun `given a recorded sign-out, when the same account opens the same store after restart, then it is due`() =
        runTest {
            // GIVEN
            reminder().savePending()

            // WHEN
            val restarted = reminder()

            // THEN
            assertThat(restarted.findPending()).isNotNull()
        }

    @Test
    fun `given a recorded sign-out, when another account opens the store, then no reminder is due`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()

        // WHEN
        account = AccountModel().apply { userId = 8 }

        // THEN
        assertThat(reminder.findPending()).isNull()
        account = AccountModel().apply { userId = 7 }
        assertThat(reminder.findPending()).isNotNull()
    }

    @Test
    fun `given a recorded sign-out, when the account opens another store, then no reminder is due`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()

        // WHEN
        site = site(remoteId = 200, username = "merchant")

        // THEN
        assertThat(reminder.findPending()).isNull()
    }

    @Test
    fun `given a site credentials login, when the same site user returns, then the reminder is due`() = runTest {
        // GIVEN
        account = null
        site = site(remoteId = 0, username = "shop-manager")
        val reminder = reminder()
        reminder.savePending()

        // WHEN
        site = site(remoteId = 0, username = "another-user")

        // THEN
        assertThat(reminder.findPending()).isNull()
        site = site(remoteId = 0, username = "shop-manager")
        assertThat(reminder.findPending()).isNotNull()
    }

    @Test
    fun `given an Admin PIN already configured, when POS opens, then the reminder is skipped and discarded`() =
        runTest {
            // GIVEN
            val reminder = reminder()
            reminder.savePending()
            pins = Result.success(mapOf(WooPosLocalRole.ADMIN to WooPosPINHash.create("1111")))

            // WHEN
            val pending = reminder.findPending()

            // THEN
            assertThat(pending).isNull()
            pins = Result.success(emptyMap())
            assertThat(reminder.findPending()).isNull()
        }

    @Test
    fun `given PINs can't be read, when POS opens, then the reminder waits for the next entry`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()
        pins = Result.failure(WooPosPINError.StorageFailure)

        // WHEN
        val pending = reminder.findPending()

        // THEN
        assertThat(pending).isNull()
        pins = Result.success(emptyMap())
        assertThat(reminder.findPending()).isNotNull()
    }

    @Test
    fun `given a due reminder, when acknowledged, then it is not due again after restart`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()

        // WHEN
        reminder.consume(checkNotNull(reminder.findPending()))

        // THEN
        assertThat(reminder().findPending()).isNull()
    }

    @Test
    fun `given acknowledgment cannot be written, when consumed, then the pending entry remains`() = runTest {
        // GIVEN
        val reminder = reminder()
        val key = checkNotNull(reminder.savePending())
        temporaryFolder.newFolder("woopos-pin-reset-reminder.tmp")

        // WHEN
        val consumed = reminder.consume(key)

        // THEN
        assertThat(consumed).isFalse()
        assertThat(reminder().findPending()).isEqualTo(key)
    }

    @Test
    fun `given the account changes before presentation, when acknowledging the old key, then it remains`() = runTest {
        // GIVEN
        val reminder = reminder()
        val key = checkNotNull(reminder.savePending())
        account = AccountModel().apply { userId = 8 }

        // WHEN
        val isMarked = reminder.consume(key)

        // THEN
        assertThat(isMarked).isFalse()
        assertThat(reminder.findPending()).isNull()
        account = AccountModel().apply { userId = 7 }
        assertThat(reminder.findPending()).isEqualTo(key)
    }

    @Test
    fun `given a check in flight, when the reminder is consumed, then the check returns nothing`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()
        val pending = checkNotNull(reminder.findPending())
        val pinsRead = CompletableDeferred<Unit>()
        whenever(pinStore.getPINs(any())).doSuspendableAnswer {
            pinsRead.await()
            pins
        }
        val check = async { reminder.findPending() }
        runCurrent()

        // WHEN
        reminder.consume(pending)
        pinsRead.complete(Unit)

        // THEN
        assertThat(check.await()).isNull()
        assertThat(reminder().findPending()).isNull()
    }

    @Test
    fun `given the reminder is consumed twice, when POS opens again, then it stays seen`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.savePending()
        val pending = checkNotNull(reminder.findPending())

        // WHEN
        reminder.consume(pending)
        reminder.consume(pending)

        // THEN
        assertThat(reminder.findPending()).isNull()
        assertThat(reminder().findPending()).isNull()
    }

    @Test
    fun `given a seen reminder was removed from storage, when POS checks again, then storage is not rewritten`() =
        runTest {
            // GIVEN
            val reminder = reminder()
            reminder.savePending()
            reminder.consume(checkNotNull(reminder.findPending()))
            val file = temporaryFolder.root.resolve("woopos-pin-reset-reminder")
            file.writeText("unchanged")

            // WHEN
            val pending = reminder.findPending()

            // THEN
            assertThat(pending).isNull()
            assertThat(file.readText()).isEqualTo("unchanged")
        }

    @Test
    fun `given a shown reminder, when the same store signs out through Forgot PIN again, then it is due again`() =
        runTest {
            // GIVEN
            val reminder = reminder()
            reminder.savePending()
            reminder.consume(checkNotNull(reminder.findPending()))

            // WHEN
            reminder.savePending()

            // THEN
            assertThat(reminder.findPending()).isNotNull()
        }

    @Test
    fun `given reminders for two stores, when one is withdrawn, then the other stays due`() = runTest {
        // GIVEN
        val reminder = reminder()
        val first = checkNotNull(reminder.savePending())
        site = site(remoteId = 200, username = "merchant")
        reminder.savePending()

        // WHEN
        reminder.removePending(first)

        // THEN
        assertThat(reminder.findPending()).isNotNull()
        site = site(remoteId = 100, username = "merchant")
        assertThat(reminder.findPending()).isNull()
    }

    @Test
    fun `given no selected store, when recording, then nothing is recorded`() = runTest {
        // GIVEN
        site = null

        // WHEN
        val key = reminder().savePending()

        // THEN
        assertThat(key).isNull()
        assertThat(temporaryFolder.root.listFiles()).isEmpty()
    }

    @Test
    fun `given a WordPress com account without a store ID, when saving, then no reminder is saved`() = runTest {
        site = site(remoteId = 0, username = "merchant")

        assertThat(reminder().savePending()).isNull()
    }

    @Test
    fun `given a recorded sign-out, when stored, then the file holds no account or store identifiers`() = runTest {
        // WHEN
        reminder().savePending()

        // THEN
        val stored = temporaryFolder.root.listFiles().orEmpty().joinToString { it.readText() }
        assertThat(stored).doesNotContain("merchant", "store.example")
    }

    @Test
    fun `given a site credentials login, when the username differs only in case, then the reminder is due`() =
        runTest {
            // GIVEN
            account = null
            site = site(remoteId = 0, username = "Shop-Manager")
            val reminder = reminder()
            reminder.savePending()

            // WHEN
            site = site(remoteId = 0, username = "shop-manager ")

            // THEN
            assertThat(reminder.findPending()).isNotNull()
        }

    @Test
    fun `given the reminder file can't be read, when recording, then nothing is recorded or overwritten`() =
        runTest {
            // GIVEN
            val unreadable = temporaryFolder.root.resolve("woopos-pin-reset-reminder").apply { mkdirs() }

            // WHEN
            val key = reminder().savePending()

            // THEN
            assertThat(key).isNull()
            assertThat(unreadable.isDirectory).isTrue()
        }

    @Test
    fun `given a site credentials login, when the site ID appears on return, then the store still matches by URL`() =
        runTest {
            // GIVEN
            account = null
            site = site(remoteId = 0, username = "shop-manager")
            val reminder = reminder()
            reminder.savePending()

            // WHEN
            site = site(remoteId = 300, username = "shop-manager")

            // THEN
            assertThat(reminder.findPending()).isNotNull()
        }

    @Test
    fun `given a site credentials login, when the store address differs by scheme www or path, then it is not due`() =
        runTest {
            // GIVEN
            account = null
            site = site(remoteId = 0, username = "shop-manager", url = "https://Store.example/")
            val reminder = reminder()
            reminder.savePending()

            // THEN
            site = site(remoteId = 0, username = "shop-manager", url = "https://store.example")
            assertThat(reminder.findPending()).isNotNull()
            listOf("http://store.example", "https://www.store.example", "https://store.example/shop").forEach {
                site = site(remoteId = 0, username = "shop-manager", url = it)
                assertThat(reminder.findPending()).isNull()
            }
        }

    @Test
    fun `given the cached site user, when email login becomes username login, then the same reminder is due`() = runTest {
        // GIVEN
        account = null
        site = site(remoteId = 0, username = SITE_USER.email)
        whenever(userEligibilityFetcher.getUser(any())).thenReturn(SITE_USER)
        val reminder = reminder()
        val pending = reminder.savePending()

        // WHEN
        site = site(remoteId = 0, username = SITE_USER.username)

        // THEN
        assertThat(pending).isNotNull()
        assertThat(reminder.findPending()).isEqualTo(pending)
        assertThat(reminder.consume(checkNotNull(pending))).isTrue()
        assertThat(reminder().findPending()).isNull()
    }

    @Test
    fun `given a reminder for a cached site user, when the cache belongs to another login, then it is not shown`() =
        runTest {
            // GIVEN
            account = null
            site = site(remoteId = 0, username = SITE_USER.email)
            whenever(userEligibilityFetcher.getUser(any())).thenReturn(SITE_USER)
            val reminder = reminder()
            assertThat(reminder.savePending()).isNotNull()

            // WHEN
            site = site(remoteId = 0, username = "another-manager")

            // THEN
            assertThat(reminder.findPending()).isNull()
        }

    @Test
    fun `given a login-text reminder, when the matching user becomes cached, then it is still due`() = runTest {
        // GIVEN
        account = null
        site = site(remoteId = 0, username = SITE_USER.username)
        val reminder = reminder()
        val pending = reminder.savePending()

        // WHEN
        whenever(userEligibilityFetcher.getUser(any())).thenReturn(SITE_USER)

        // THEN
        assertThat(pending).isNotNull()
        assertThat(reminder.findPending()).isEqualTo(pending)
    }

    private suspend fun reminder(): WooPosPINResetReminder {
        whenever(pinStore.getPINs(any())).doAnswer { pins }
        return WooPosPINResetReminder(
            context,
            selectedSite,
            accountRepository,
            pinStore,
            coroutineRule.testDispatchers,
            userEligibilityFetcher,
        )
    }

    private fun site(remoteId: Long, username: String, url: String = "https://store.example") = SiteModel().apply {
        id = 1
        siteId = remoteId
        this.url = url
        this.username = username
    }

    private companion object {
        val SITE_USER = User(15, "Shop", "Manager", "merchant", "merchant@example.com", emptyList())
    }
}
