package com.woocommerce.android.ui.woopos.root

import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class WooPosEntryRulesTest {
    private val shouldReopenPOS: WooPosShouldReopenPOS = mock()

    @Test
    fun `given no POS session and no saved POS, when an outside entry arrives, then it is forwarded`() = runTest {
        // GIVEN
        whenever(shouldReopenPOS()).thenReturn(false)

        // WHEN
        val forwarded = WooPosEntryRules.canLeavePOS(owner = null, shouldReopenPOS)

        // THEN
        assertThat(forwarded).isTrue()
    }

    @Test
    fun `given POS without a PIN, when an outside entry arrives, then it is forwarded and POS stays open`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner, shouldReopenPOS)

            // THEN
            assertThat(forwarded).isTrue()
            assertThat(owner.exitCalls).isZero()
        }

    @Test
    fun `given locked POS, when an outside entry arrives, then it is dropped and POS stays open`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle))

        // WHEN
        val forwarded = WooPosEntryRules.canLeavePOS(owner, shouldReopenPOS)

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
            val forwarded = WooPosEntryRules.canLeavePOS(owner, shouldReopenPOS)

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
            val forwarded = WooPosEntryRules.canLeavePOS(owner, shouldReopenPOS)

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
            val forwarded = WooPosEntryRules.canLeavePOS(owner, shouldReopenPOS)

            // THEN
            assertThat(forwarded).isFalse()
        }

    @Test
    fun `given saved protected POS after process death, when an outside entry arrives, then it is dropped`() =
        runTest {
            // GIVEN
            whenever(shouldReopenPOS()).thenReturn(true)

            // WHEN
            val forwarded = WooPosEntryRules.canLeavePOS(owner = null, shouldReopenPOS)

            // THEN
            assertThat(forwarded).isFalse()
        }

    @Test
    fun `given saved protected POS after process death, when the launcher opens the app, then POS is kept`() =
        runTest {
            // GIVEN
            whenever(shouldReopenPOS()).thenReturn(true)

            // WHEN
            val keepsPOS = WooPosEntryRules.keepsPOS(owner = null, shouldReopenPOS)

            // THEN
            assertThat(keepsPOS).isTrue()
        }

    @Test
    fun `given protected POS, when the launcher opens the app, then POS is kept`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))

        // WHEN
        val keepsPOS = WooPosEntryRules.keepsPOS(owner, shouldReopenPOS)

        // THEN
        assertThat(keepsPOS).isTrue()
        assertThat(owner.exitCalls).isZero()
    }

    @Test
    fun `given POS without a PIN, when the launcher opens the app, then Store Management is allowed`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

        // WHEN
        val keepsPOS = WooPosEntryRules.keepsPOS(owner, shouldReopenPOS)

        // THEN
        assertThat(keepsPOS).isFalse()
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
}
