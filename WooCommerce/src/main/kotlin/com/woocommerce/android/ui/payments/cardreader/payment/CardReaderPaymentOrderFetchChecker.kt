package com.woocommerce.android.ui.payments.cardreader.payment

import android.os.SystemClock
import com.woocommerce.android.model.Order
import javax.inject.Inject

// Only for the first payment attempt: an earlier one may have charged the order even if it appeared to fail.
class CardReaderPaymentOrderFetchChecker @Inject constructor() {
    fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()

    fun canSkipFetch(order: Order, receivedAt: Long, now: Long = elapsedRealtime()): Boolean =
        now - receivedAt in 0..SKIP_FETCH_WINDOW_MS &&
            order.status in UNPAID_STATUSES && !order.isOrderPaid && order.chargeId.isNullOrEmpty()

    private companion object {
        const val SKIP_FETCH_WINDOW_MS = 10_000L
        val UNPAID_STATUSES = listOf(Order.Status.Pending, Order.Status.Custom(Order.Status.AUTO_DRAFT))
    }
}
