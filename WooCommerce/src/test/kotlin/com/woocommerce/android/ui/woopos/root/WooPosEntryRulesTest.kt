package com.woocommerce.android.ui.woopos.root

import android.content.Intent
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.lock.WooPosShouldReopenPOS
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.root.WooPosEntryRules.Entry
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
        val entry = WooPosEntryRules.entry(owner = null, shouldReopenPOS)

        // THEN
        assertThat(entry).isEqualTo(Entry.ADMIT)
    }

    @Test
    fun `given POS without a PIN, when an outside entry arrives, then the entry waits for confirmation`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

            // WHEN
            val entry = WooPosEntryRules.entry(owner, shouldReopenPOS)

            // THEN
            assertThat(entry).isEqualTo(Entry.CONFIRM)
        }

    @Test
    fun `given locked POS, when an outside entry arrives, then it is dropped and POS stays open`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle))

        // WHEN
        val entry = WooPosEntryRules.entry(owner, shouldReopenPOS)

        // THEN
        assertThat(entry).isEqualTo(Entry.BLOCK)
    }

    @Test
    fun `given an unlocked Cashier, when an outside entry arrives, then the entry waits for confirmation`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER))

            // WHEN
            val entry = WooPosEntryRules.entry(owner, shouldReopenPOS)

            // THEN
            assertThat(entry).isEqualTo(Entry.CONFIRM)
        }

    @Test
    fun `given an unlocked Admin, when an outside entry arrives, then the entry waits for confirmation`() =
        runTest {
            // GIVEN
            val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))

            // WHEN
            val entry = WooPosEntryRules.entry(owner, shouldReopenPOS)

            // THEN
            assertThat(entry).isEqualTo(Entry.CONFIRM)
        }

    @Test
    fun `given a payment in progress, when a link arrives or is confirmed, then it is dropped`() = runTest {
        val owner = FakeOwner(WooPosAccessSessionState.Unprotected)
        val pending = WooPosEntryRules.PendingEntry(owner)
        pending.request(mock())

        owner.isPaymentInProgress = true

        assertThat(WooPosEntryRules.entry(owner, shouldReopenPOS)).isEqualTo(Entry.BLOCK)
        pending.confirm({ _, _, _ -> error("Unexpected approval request") }) { error("Unexpected exit") }
    }

    @Test
    fun `given two links, when exit is confirmed twice, then only the first link opens once`() = runTest {
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))
        val pending = WooPosEntryRules.PendingEntry(owner)
        val first = mock<Intent>()
        pending.request(first)
        pending.request(mock())

        val opened = mutableListOf<Intent>()
        repeat(2) { pending.confirm({ _, _, approve -> approve() }) { opened += it.intent } }

        assertThat(opened).containsExactly(first)
    }

    @Test
    fun `given an unprotected sale, when the dialog is dismissed, then the link is forgotten`() = runTest {
        val owner = FakeOwner(WooPosAccessSessionState.Unprotected)
        val pending = WooPosEntryRules.PendingEntry(owner)
        pending.request(mock())

        pending.dismiss()

        pending.confirm({ _, _, _ -> error("Unexpected approval request") }) { error("Unexpected exit") }
    }

    @Test
    fun `given a link awaiting confirmation, when POS locks, then confirming cannot exit or replay it`() = runTest {
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))
        val pending = WooPosEntryRules.PendingEntry(owner)
        pending.request(mock())

        owner.state = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Idle)

        pending.confirm({ _, _, _ -> error("Unexpected approval request") }) { error("Unexpected exit") }
        assertThat(pending.target).isNull()
    }

    @Test
    fun `given a Cashier awaiting approval, when a payment starts, then approval cannot open the link`() {
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER))
        val pending = WooPosEntryRules.PendingEntry(owner)
        pending.request(mock())
        var opened = false

        pending.confirm({ _, _, approve ->
            owner.isPaymentInProgress = true
            approve()
        }) { opened = true }

        assertThat(opened).isFalse()
        assertThat(pending.target).isNull()
    }

    @Test
    fun `given a Cashier awaiting approval, when a payment starts and ends, then the old approval is invalid`() {
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.CASHIER))
        val pending = WooPosEntryRules.PendingEntry(owner)
        pending.request(mock())
        lateinit var approve: () -> Unit
        pending.confirm({ _, _, callback -> approve = callback }) { error("Stale exit") }

        owner.isPaymentInProgress = true
        pending.dismiss()
        owner.isPaymentInProgress = false
        val next = mock<Intent>()
        pending.request(next)
        approve()

        assertThat(pending.target).isSameAs(next)
    }

    @Test
    fun `given saved protected POS after process death, when an outside entry arrives, then it is dropped`() =
        runTest {
            // GIVEN
            whenever(shouldReopenPOS()).thenReturn(true)

            // WHEN
            val entry = WooPosEntryRules.entry(owner = null, shouldReopenPOS)

            // THEN
            assertThat(entry).isEqualTo(Entry.BLOCK)
        }

    @Test
    fun `given saved protected POS after process death, when the launcher opens the app, then POS is kept`() =
        runTest {
            // GIVEN
            whenever(shouldReopenPOS()).thenReturn(true)

            // WHEN
            val entry = WooPosEntryRules.entry(owner = null, shouldReopenPOS, fromLauncher = true)

            // THEN
            assertThat(entry).isEqualTo(Entry.BLOCK)
        }

    @Test
    fun `given protected POS, when the launcher opens the app, then POS is kept`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN))

        // WHEN
        val entry = WooPosEntryRules.entry(owner, shouldReopenPOS, fromLauncher = true)

        // THEN
        assertThat(entry).isEqualTo(Entry.BLOCK)
    }

    @Test
    fun `given POS without a PIN, when the launcher opens the app, then Store Management is allowed`() = runTest {
        // GIVEN
        val owner = FakeOwner(WooPosAccessSessionState.Unprotected)

        // WHEN
        val entry = WooPosEntryRules.entry(owner, shouldReopenPOS, fromLauncher = true)

        // THEN
        assertThat(entry).isEqualTo(Entry.ADMIT)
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

    private class FakeOwner(var state: WooPosAccessSessionState) : WooPosEntryRules.Owner {
        override var isPaymentInProgress = false
        override val isProtected get() = state != WooPosAccessSessionState.Unprotected
        override fun canRequestExit() = !state.isLocked
    }
}
