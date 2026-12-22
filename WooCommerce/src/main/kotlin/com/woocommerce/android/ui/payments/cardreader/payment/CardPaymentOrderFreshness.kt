package com.woocommerce.android.ui.payments.cardreader.payment

import android.os.SystemClock
import com.woocommerce.android.model.Order
import javax.inject.Inject

/**
 * Card payments fetch the order first, to avoid charging a paid or changed order. When the app has just saved the
 * order, the first payment attempt can skip that fetch. Later attempts must always fetch, because an earlier one may
 * have charged the order even if it appeared to fail.
 */
class CardPaymentOrderFreshness @Inject constructor() {
    fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()

    fun canSkipFetch(order: Order, receivedAt: Long, now: Long = elapsedRealtime()): Boolean =
        now - receivedAt in 0..SKIP_FETCH_WINDOW_MS && order.isUnpaid()

    private fun Order.isUnpaid() = status in UNPAID_STATUSES && !isOrderPaid && chargeId.isNullOrEmpty()

    private companion object {
        const val SKIP_FETCH_WINDOW_MS = 10_000L
        val UNPAID_STATUSES = listOf(Order.Status.Pending, Order.Status.Custom(Order.Status.AUTO_DRAFT))
    }
}
