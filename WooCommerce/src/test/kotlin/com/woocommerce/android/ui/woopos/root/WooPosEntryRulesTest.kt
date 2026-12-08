package com.woocommerce.android.ui.woopos.root

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiterTestFixture
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.lock.WooPosRestorePOS
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosEntryRulesTest {
    @get:Rule
    val coroutines = WooPosCoroutineTestRule()

    private val flags: FeatureFlagRepository = mock {
        on { areRemoteFlagsLoaded }.thenReturn(true)
        on { isEnabled(FeatureFlag.WOO_POS_ROLES) }.thenReturn(true)
    }
    private val selectedSite: SelectedSite = mock {
        on { getOrNull() }.thenReturn(SiteModel().apply { id = SITE_ID })
    }
    private val fixture = WooPosLocalRateLimiterTestFixture(coroutines.testDispatchers)
    private val restorePOS = WooPosRestorePOS(flags, selectedSite, fixture.lockSettings, fixture.rateLimiter())

    @Test
    fun `given no POS session and no saved POS, when an outside entry arrives, then it is forwarded`() = runTest {
        // GIVEN
        whenever(fixture.lockSettings.shouldReopenPOS(SITE_ID)).thenReturn(false)

        // WHEN
        val forwarded = WooPosEntryRules.canLeavePOS(owner = null, restorePOS)

        // THEN
        assertThat(forwarded).isTrue()
    }

    @Test
    fun `given Roles is off, when an outside entry arrives, then it is forwarded without reading storage`() =
        runTest {
            // GIVEN
            whenever(flags.isEnabled(FeatureFlag.WOO_POS_ROLES)).thenReturn(false)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner = null, restorePOS)

            // THEN
            assertThat(forwarded).isTrue()
            assertThat(fixture.pinReads).isZero()
        }

    @Test
    fun `given POS without a PIN, when an outside entry arrives, then it is forwarded and POS stays open`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner, restorePOS)

            // THEN
            assertThat(forwarded).isTrue()
            assertThat(owner.exitCalls).isZero()
        }

    @Test
    fun `given locked POS, when an outside entry arrives, then it is dropped and POS stays open`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle))

        // WHEN
        val forwarded = WooPosEntryRules.canLeavePOS(owner, restorePOS)

        // THEN
        assertThat(forwarded).isFalse()
        assertThat(owner.exitCalls).isZero()
    }

    @Test
    fun `given an unlocked Cashier, when an outside entry arrives, then it is dropped and POS stays open`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER))

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner, restorePOS)

            // THEN
            assertThat(forwarded).isFalse()
            assertThat(owner.exitCalls).isZero()
        }

    @Test
    fun `given an unlocked Admin, when an outside entry arrives, then POS exits before the entry is forwarded`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner, restorePOS)

            // THEN
            assertThat(forwarded).isTrue()
            assertThat(owner.exitCalls).isEqualTo(1)
        }

    @Test
    fun `given an unlocked Admin whose exit cannot be saved, when an outside entry arrives, then it is dropped`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN), exitSucceeds = false)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner, restorePOS)

            // THEN
            assertThat(forwarded).isFalse()
        }

    @Test
    fun `given saved protected POS after process death, when an outside entry arrives, then it is dropped`() =
        runTest {
            // GIVEN
            whenever(fixture.lockSettings.shouldReopenPOS(SITE_ID)).thenReturn(true)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner = null, restorePOS)

            // THEN
            assertThat(forwarded).isFalse()
        }

    @Test
    fun `given flags are still loading, when an outside entry arrives, then the decision waits for Roles`() =
        runTest {
            // GIVEN
            val flagsLoaded = CompletableDeferred<Unit>()
            whenever(flags.areRemoteFlagsLoaded).thenReturn(false)
            whenever(flags.awaitRemoteFlagsLoaded()).doSuspendableAnswer { flagsLoaded.await() }
            whenever(fixture.lockSettings.shouldReopenPOS(SITE_ID)).thenReturn(true)

            // WHEN
            val forwarded = async { WooPosEntryRules.canLeavePOS(owner = null, restorePOS) }
            runCurrent()
            assertThat(forwarded.isCompleted).isFalse()
            flagsLoaded.complete(Unit)

            // THEN
            assertThat(forwarded.await()).isFalse()
        }

    @Test
    fun `given the saved POS mode cannot be read, when an outside entry arrives, then it is dropped`() = runTest {
        // GIVEN
        val unreadable = WooPosRestorePOS(
            flags,
            selectedSite,
            WooPosLockSettings(UnreadableDataStore()),
            fixture.rateLimiter(),
        )

        // WHEN
        val forwarded = WooPosEntryRules.canLeavePOS(owner = null, unreadable)

        // THEN
        assertThat(forwarded).isFalse()
    }

    @Test
    fun `given protected POS, when the launcher opens the app, then POS is kept`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))

        // WHEN
        val keepsPOS = WooPosEntryRules.keepsPOS(owner, restorePOS)

        // THEN
        assertThat(keepsPOS).isTrue()
        assertThat(owner.exitCalls).isZero()
    }

    @Test
    fun `given POS without a PIN, when the launcher opens the app, then Store Management is allowed`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

        // WHEN
        val keepsPOS = WooPosEntryRules.keepsPOS(owner, restorePOS)

        // THEN
        assertThat(keepsPOS).isFalse()
    }

    @Test
    fun `given POS above Store Management, when exit is requested, then POS only finishes`() {
        // WHEN
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = false, pinned = false, returnToMain = true)

        // THEN
        assertThat(exit).isEqualTo(WooPosEntryRules.Exit.FINISH)
    }

    @Test
    fun `given pinned POS above Store Management, when exit is requested, then POS finishes to the pinned task`() {
        // WHEN
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = false, pinned = true, returnToMain = true)

        // THEN
        assertThat(exit).isEqualTo(WooPosEntryRules.Exit.FINISH)
    }

    @Test
    fun `given POS is the task root, when exit is requested, then Store Management is opened`() {
        // WHEN
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = true, pinned = false, returnToMain = true)

        // THEN
        assertThat(exit).isEqualTo(WooPosEntryRules.Exit.FINISH_AND_OPEN_MAIN)
    }

    @Test
    fun `given POS is the task root, when an entry exits POS, then it does not open Store Management`() {
        // WHEN
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = true, pinned = false, returnToMain = false)

        // THEN
        assertThat(exit).isEqualTo(WooPosEntryRules.Exit.FINISH)
    }

    @Test
    fun `given pinned POS is the task root, when exit is requested, then exit is blocked`() {
        // WHEN
        val exit = WooPosEntryRules.exitPlan(isTaskRoot = true, pinned = true, returnToMain = true)

        // THEN
        assertThat(exit).isEqualTo(WooPosEntryRules.Exit.BLOCKED)
    }

    private class FakeOwner(
        private val state: WooPosAccessSessionState,
        private val exitSucceeds: Boolean = true,
    ) : WooPosEntryRules.Owner {
        var exitCalls = 0
        override val isProtected get() = state != WooPosAccessSessionState.Unprotected
        override fun canExit() = state.allows(WooPosCapability.EXIT_POS)
        override suspend fun exit(): Boolean {
            exitCalls++
            return exitSucceeds
        }
    }

    private class UnreadableDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException("unreadable") }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            throw IOException("unwritable")
    }

    private companion object {
        const val SITE_ID = 1
    }
}
