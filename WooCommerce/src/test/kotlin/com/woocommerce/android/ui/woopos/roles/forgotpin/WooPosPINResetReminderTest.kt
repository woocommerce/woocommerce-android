package com.woocommerce.android.ui.woopos.roles.forgotpin

import android.content.Context
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINError
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINHash
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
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

    @Test
    fun `given no Forgot PIN sign-out, when POS opens, then no reminder is due`() = runTest {
        assertThat(reminder().isDue()).isFalse()
    }

    @Test
    fun `given a recorded sign-out, when the same account opens the same store after restart, then it is due`() =
        runTest {
            // GIVEN
            reminder().record()

            // WHEN
            val restarted = reminder()

            // THEN
            assertThat(restarted.isDue()).isTrue()
        }

    @Test
    fun `given a recorded sign-out, when another account opens the store, then no reminder is due`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.record()

        // WHEN
        account = AccountModel().apply { userId = 8 }

        // THEN
        assertThat(reminder.isDue()).isFalse()
        account = AccountModel().apply { userId = 7 }
        assertThat(reminder.isDue()).isTrue()
    }

    @Test
    fun `given a recorded sign-out, when the account opens another store, then no reminder is due`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.record()

        // WHEN
        site = site(remoteId = 200, username = "merchant")

        // THEN
        assertThat(reminder.isDue()).isFalse()
    }

    @Test
    fun `given a site credentials login, when the same site user returns, then the reminder is due`() = runTest {
        // GIVEN
        account = null
        site = site(remoteId = 0, username = "shop-manager")
        val reminder = reminder()
        reminder.record()

        // WHEN
        site = site(remoteId = 0, username = "another-user")

        // THEN
        assertThat(reminder.isDue()).isFalse()
        site = site(remoteId = 0, username = "shop-manager")
        assertThat(reminder.isDue()).isTrue()
    }

    @Test
    fun `given an Admin PIN already configured, when POS opens, then the reminder is skipped and discarded`() =
        runTest {
            // GIVEN
            val reminder = reminder()
            reminder.record()
            pins = Result.success(mapOf(WooPosLocalRole.ADMIN to WooPosPINHash.create("1111")))

            // WHEN
            val isDue = reminder.isDue()

            // THEN
            assertThat(isDue).isFalse()
            pins = Result.success(emptyMap())
            assertThat(reminder.isDue()).isFalse()
        }

    @Test
    fun `given PINs can't be read, when POS opens, then the reminder waits for the next entry`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.record()
        pins = Result.failure(WooPosPINError.StorageFailure)

        // WHEN
        val isDue = reminder.isDue()

        // THEN
        assertThat(isDue).isFalse()
        pins = Result.success(emptyMap())
        assertThat(reminder.isDue()).isTrue()
    }

    @Test
    fun `given a due reminder, when acknowledged, then it is not due again after restart`() = runTest {
        // GIVEN
        val reminder = reminder()
        reminder.record()

        // WHEN
        reminder.acknowledge()

        // THEN
        assertThat(reminder().isDue()).isFalse()
    }

    @Test
    fun `given reminders for two stores, when one is withdrawn, then the other stays due`() = runTest {
        // GIVEN
        val reminder = reminder()
        val first = checkNotNull(reminder.record())
        site = site(remoteId = 200, username = "merchant")
        reminder.record()

        // WHEN
        reminder.withdraw(first)

        // THEN
        assertThat(reminder.isDue()).isTrue()
        site = site(remoteId = 100, username = "merchant")
        assertThat(reminder.isDue()).isFalse()
    }

    @Test
    fun `given no selected store, when recording, then nothing is recorded`() = runTest {
        // GIVEN
        site = null

        // WHEN
        val key = reminder().record()

        // THEN
        assertThat(key).isNull()
        assertThat(temporaryFolder.root.listFiles()).isEmpty()
    }

    @Test
    fun `given a recorded sign-out, when stored, then the file holds no account or store identifiers`() = runTest {
        // WHEN
        reminder().record()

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
            reminder.record()

            // WHEN
            site = site(remoteId = 0, username = "shop-manager ")

            // THEN
            assertThat(reminder.isDue()).isTrue()
        }

    @Test
    fun `given the reminder file can't be read, when recording, then nothing is recorded or overwritten`() =
        runTest {
            // GIVEN
            val unreadable = temporaryFolder.root.resolve("woopos-pin-reset-reminder").apply { mkdirs() }

            // WHEN
            val key = reminder().record()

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
            reminder.record()

            // WHEN
            site = site(remoteId = 300, username = "shop-manager")

            // THEN
            assertThat(reminder.isDue()).isTrue()
        }

    @Test
    fun `given a site credentials login, when the store address differs by scheme www or path, then it is not due`() =
        runTest {
            // GIVEN
            account = null
            site = site(remoteId = 0, username = "shop-manager", url = "https://Store.example/")
            val reminder = reminder()
            reminder.record()

            // THEN
            site = site(remoteId = 0, username = "shop-manager", url = "https://store.example")
            assertThat(reminder.isDue()).isTrue()
            listOf("http://store.example", "https://www.store.example", "https://store.example/shop").forEach {
                site = site(remoteId = 0, username = "shop-manager", url = it)
                assertThat(reminder.isDue()).isFalse()
            }
        }

    private suspend fun reminder(): WooPosPINResetReminder {
        whenever(pinStore.getPINs(any())).doAnswer { pins }
        return WooPosPINResetReminder(context, selectedSite, accountRepository, pinStore, coroutineRule.testDispatchers)
    }

    private fun site(remoteId: Long, username: String, url: String = "https://store.example") = SiteModel().apply {
        id = 1
        siteId = remoteId
        this.url = url
        this.username = username
    }
}
