package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.Error
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.ReaderPreparing
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.ReaderReady
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.Review
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.SelectItems
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundScreenStep.Success
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosRefundScreenStepTest {

    @Test
    fun `when moving on in the refund, then the step slides forward`() {
        listOf(
            SelectItems to Review,
            Review to ReaderPreparing,
            ReaderPreparing to ReaderReady,
            ReaderReady to ReaderPreparing,
            Review to Success,
            Review to Error,
        ).forEach { (from, to) ->
            // WHEN
            val slide = refundSlide(from, to)

            // THEN
            assertThat(slide).describedAs("$from to $to").isEqualTo(WooPosRefundSlide.Forward)
        }
    }

    @Test
    fun `when returning to an earlier step, then the step slides back`() {
        listOf(
            Review to SelectItems,
            ReaderReady to Review,
            Error to Review,
            Error to SelectItems,
        ).forEach { (from, to) ->
            // WHEN
            val slide = refundSlide(from, to)

            // THEN
            assertThat(slide).describedAs("$from to $to").isEqualTo(WooPosRefundSlide.Back)
        }
    }
}
