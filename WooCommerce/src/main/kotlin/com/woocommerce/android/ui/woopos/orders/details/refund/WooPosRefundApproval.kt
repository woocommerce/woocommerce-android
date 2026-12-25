package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.orders.WooPosOrdersCoordinator
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** The approval that opened one refund screen. A later approval, even for the same order, belongs to another screen. */
internal class WooPosRefundApproval(
    private val orderId: Long,
    private val coordinator: WooPosOrdersCoordinator,
    private val accessSession: WooPosAccessSession,
) {
    private val approvedRefund = coordinator.approvedRefund
    private val scope = accessSession.approvalScope()

    val isSubmitted: Boolean get() = coordinator.submittedRefundOrderId.value == orderId

    private val isCurrent: Boolean get() = coordinator.approvedRefund === approvedRefund

    fun canSubmit(): Boolean = isCurrent && scope == accessSession.approvalScope() &&
        coordinator.canSubmitRefund(orderId, accessSession) && orderId !in coordinator.blockedRefundOrders

    fun close() = coordinator.closeRefund(approvedRefund)

    suspend fun awaitRetirement() {
        combine(accessSession.approvalScopeChanges, coordinator.submittedRefundOrderId) { _, _ -> isRetired() }
            .first { it }
        close()
    }

    private fun isRetired(): Boolean {
        if (isSubmitted || coordinator.isUnprotected(accessSession)) return false
        val isApproved = approvedRefund != null && isCurrent
        return !isApproved || !coordinator.canSubmitRefund(orderId, accessSession)
    }
}
