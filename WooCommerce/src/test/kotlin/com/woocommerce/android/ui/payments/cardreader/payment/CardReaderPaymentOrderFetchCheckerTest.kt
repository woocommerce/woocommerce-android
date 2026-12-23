package com.woocommerce.android.ui.payments.cardreader.payment

import com.woocommerce.android.model.Order
import com.woocommerce.android.ui.orders.OrderTestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.util.Date

class CardReaderPaymentOrderFetchCheckerTest {
    private val sut = CardReaderPaymentOrderFetchChecker()
    private val unpaidOrder = OrderTestUtils.generateTestOrder().copy(chargeId = null)

    @Test
    fun `given unpaid order, when payment starts, then fetch can be skipped only within 10 seconds`() {
        assertThat(canSkipFetch(elapsed = -1)).isFalse()
        assertThat(canSkipFetch(elapsed = 0)).isTrue()
        assertThat(canSkipFetch(elapsed = 10_000)).isTrue()
        assertThat(canSkipFetch(elapsed = 10_001)).isFalse()
    }

    @Test
    fun `given auto-draft order, when payment starts, then fetch can be skipped`() {
        val order = unpaidOrder.copy(status = Order.Status.fromValue("auto-draft"))

        assertThat(canSkipFetch(order)).isTrue()
    }

    @Test
    fun `given order may be paid or changed, when payment starts, then fetch cannot be skipped`() {
        listOf(Order.Status.OnHold, Order.Status.Failed, Order.Status.Processing, Order.Status.Completed).forEach {
            assertThat(canSkipFetch(unpaidOrder.copy(status = it))).describedAs("$it").isFalse()
        }
        assertThat(canSkipFetch(unpaidOrder.copy(datePaid = Date()))).isFalse()
        assertThat(canSkipFetch(unpaidOrder.copy(chargeId = "ch_1"))).isFalse()
    }

    private fun canSkipFetch(order: Order = unpaidOrder, elapsed: Long = 0) =
        sut.canSkipFetch(order, receivedAt = RECEIVED_AT, now = RECEIVED_AT + elapsed)

    private companion object {
        const val RECEIVED_AT = 50_000L
    }
}
