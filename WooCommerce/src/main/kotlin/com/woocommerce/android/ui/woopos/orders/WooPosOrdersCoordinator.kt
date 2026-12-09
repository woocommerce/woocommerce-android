package com.woocommerce.android.ui.woopos.orders

import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosOrdersCoordinator @Inject constructor() {
    private val _selectedOrderId = MutableStateFlow<Long?>(null)
    val selectedOrderId: StateFlow<Long?> = _selectedOrderId.asStateFlow()

    private val _orderRefreshed = MutableSharedFlow<Long>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val orderRefreshed: SharedFlow<Long> = _orderRefreshed.asSharedFlow()

    private var approvedRefund: ApprovedRefund? = null
    internal val submittedRefundOrderId = MutableStateFlow<Long?>(null)
    internal val blockedRefundOrders = mutableMapOf<Long, String>()

    internal fun approveRefund(orderId: Long, owner: Any, session: WooPosAccessSession) {
        approvedRefund = session.approvalScope()?.let { ApprovedRefund(orderId, owner, it) }
    }

    internal fun ownsRefund(orderId: Long, owner: Any): Boolean =
        approvedRefund?.let { it.orderId == orderId && it.owner === owner } == true

    internal fun canSubmitRefund(orderId: Long, session: WooPosAccessSession): Boolean {
        val approval = approvedRefund
        return if (approval != null) {
            approval.orderId == orderId && approval.scope == session.approvalScope()
        } else {
            isUnprotected(session)
        }
    }

    internal fun isUnprotected(session: WooPosAccessSession): Boolean =
        session.state.value == WooPosAccessSessionState.Unprotected && session.allows(WooPosCapability.ISSUE_REFUNDS)

    internal fun closeRefund() {
        approvedRefund = null
        submittedRefundOrderId.value = null
    }

    private data class ApprovedRefund(
        val orderId: Long,
        val owner: Any,
        val scope: WooPosAccessSession.ApprovalScope,
    )

    fun selectOrder(orderId: Long?) {
        _selectedOrderId.value = orderId
    }

    fun notifyOrderRefreshed(orderId: Long) {
        _orderRefreshed.tryEmit(orderId)
    }
}
