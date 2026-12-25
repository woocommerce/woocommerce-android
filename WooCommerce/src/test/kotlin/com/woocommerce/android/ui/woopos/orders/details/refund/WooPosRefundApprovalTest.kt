package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.orders.WooPosOrdersCoordinator
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosRefundApprovalTest {
    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val scopeChanges = MutableSharedFlow<Unit>()
    private val sessionState = MutableStateFlow<WooPosAccessSessionState>(
        WooPosAccessSessionState.Unlocked(WooPosLocalRole.ADMIN)
    )
    private val session: WooPosAccessSession = mock {
        on { state }.thenReturn(sessionState)
        on { approvalScope() }.thenReturn(APPROVED_SCOPE)
        on { approvalScopeChanges }.thenReturn(scopeChanges.onStart { emit(Unit) })
    }
    private val coordinator = WooPosOrdersCoordinator()

    @Test
    fun `given an approved order, when nothing changed, then the refund can be submitted`() {
        // GIVEN
        val approval = createApprovedRefund()

        // THEN
        assertThat(approval.canSubmit()).isTrue()
    }

    @Test
    fun `given an approved order, when the approval scope changes, then the refund can't be submitted`() {
        // GIVEN
        val approval = createApprovedRefund()

        // WHEN
        whenever(session.approvalScope()).thenReturn(LATER_SCOPE)

        // THEN
        assertThat(approval.canSubmit()).isFalse()
    }

    @Test
    fun `given an approved order, when the order is blocked, then the refund can't be submitted`() {
        // GIVEN
        val approval = createApprovedRefund()

        // WHEN
        coordinator.blockedRefundOrders[ORDER_ID] = "blocked"

        // THEN
        assertThat(approval.canSubmit()).isFalse()
    }

    @Test
    fun `when the same order is approved again, then only the new approval can submit`() {
        // GIVEN
        val oldApproval = createApprovedRefund()

        // WHEN
        val newApproval = createApprovedRefund()

        // THEN
        assertThat(oldApproval.canSubmit()).isFalse()
        assertThat(newApproval.canSubmit()).isTrue()
    }

    @Test
    fun `given the same order was approved again, when the old approval closes, then the new one still can submit`() {
        // GIVEN
        val oldApproval = createApprovedRefund()
        val newApproval = createApprovedRefund()

        // WHEN
        oldApproval.close()

        // THEN
        assertThat(newApproval.canSubmit()).isTrue()
    }

    @Test
    fun `given a submitted refund, when the approval closes, then the approval and the submission are cleared`() {
        // GIVEN
        val approval = createApprovedRefund()
        coordinator.submittedRefundOrderId.value = ORDER_ID

        // WHEN
        approval.close()

        // THEN
        assertThat(approval.isSubmitted).isFalse()
        assertThat(coordinator.approvedRefund).isNull()
    }

    @Test
    fun `given a refund that is not submitted, when POS locks, then the approval retires`() = runTest {
        // GIVEN
        val approval = createApprovedRefund()
        val retirement = launch { approval.awaitRetirement() }
        runCurrent()
        assertThat(retirement.isCompleted).isFalse()

        // WHEN
        lockPOS()
        runCurrent()

        // THEN
        assertThat(retirement.isCompleted).isTrue()
        assertThat(coordinator.approvedRefund).isNull()
    }

    @Test
    fun `given a submitted refund, when POS locks, then the approval does not retire`() = runTest {
        // GIVEN
        val approval = createApprovedRefund()
        coordinator.submittedRefundOrderId.value = ORDER_ID
        val retirement = launch { approval.awaitRetirement() }
        runCurrent()

        // WHEN
        lockPOS()
        runCurrent()

        // THEN
        assertThat(retirement.isCompleted).isFalse()
        assertThat(coordinator.approvedRefund).isNotNull()
        retirement.cancel()
    }

    @Test
    fun `given PIN protection is off, when a refund opens, then it can be submitted and does not retire`() = runTest {
        // GIVEN
        sessionState.value = WooPosAccessSessionState.Unprotected
        whenever(session.approvalScope()).thenReturn(null)
        whenever(session.allows(WooPosCapability.ISSUE_REFUNDS)).thenReturn(true)

        // WHEN
        val approval = createApprovedRefund()
        val retirement = launch { approval.awaitRetirement() }
        runCurrent()

        // THEN
        assertThat(approval.canSubmit()).isTrue()
        assertThat(retirement.isCompleted).isFalse()
        retirement.cancel()
    }

    private fun createApprovedRefund(): WooPosRefundApproval {
        coordinator.approveRefund(ORDER_ID, session)
        return WooPosRefundApproval(ORDER_ID, coordinator, session)
    }

    private suspend fun lockPOS() {
        whenever(session.approvalScope()).thenReturn(null)
        scopeChanges.emit(Unit)
    }

    private companion object {
        const val ORDER_ID = 1L
        val APPROVED_SCOPE = WooPosAccessSession.ApprovalScope(siteId = 1, generation = 0)
        val LATER_SCOPE = WooPosAccessSession.ApprovalScope(siteId = 1, generation = 1)
    }
}
