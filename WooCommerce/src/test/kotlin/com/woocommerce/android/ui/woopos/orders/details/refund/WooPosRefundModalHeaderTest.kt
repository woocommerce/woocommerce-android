package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.orders.details.refund.WooPosRefundState.Content.RefundStep
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.math.BigDecimal

class WooPosRefundModalHeaderTest {

    private val back = WooPosModalHeader.Action(onClick = {})
    private val close = WooPosModalHeader.Action(onClick = {}, enabled = false)

    @Test
    fun `given review step with or without its dialog, when mapping header, then shows back with the review title`() {
        listOf(
            RefundStep.ReviewRefund,
            RefundStep.ConfirmRefund,
            RefundStep.Processing,
        ).forEach { step ->
            // When
            val header = content(step).header()

            // Then
            assertThat(header).isEqualTo(WooPosModalHeader.Back(back, title = REVIEW_TITLE))
        }
    }

    @Test
    fun `given cancelable steps after review, when mapping header, then shows back without a title`() {
        listOf(
            RefundStep.PreparingReader,
            RefundStep.ReaderDisconnected,
            RefundStep.ReadyForRefund(),
        ).forEach { step ->
            // When
            val header = content(step).header()

            // Then
            assertThat(header).isEqualTo(WooPosModalHeader.Back(back, title = null))
        }
    }

    @Test
    fun `given ready for refund with dismiss blocked, when mapping header, then shows no header`() {
        // When
        val header = content(RefundStep.ReadyForRefund(isDismissBlocked = true)).header()

        // Then
        assertThat(header).isEqualTo(WooPosModalHeader.None)
    }

    @Test
    fun `given steps without navigation, when mapping header, then shows no header`() {
        listOf(
            RefundStep.SelectItems,
            RefundStep.ProcessingRefund,
            RefundStep.NotifyingStore,
        ).forEach { step ->
            // When
            val header = content(step).header()

            // Then
            assertThat(header).isEqualTo(WooPosModalHeader.None)
        }
    }

    @Test
    fun `given refund success, when mapping header, then shows close with its enabled state`() {
        // When
        val header = WooPosRefundState.RefundSuccess(
            orderId = 1L,
            orderNumber = "1",
            refundedAmount = "$10.00",
            paymentMethod = "Cash",
        ).header()

        // Then
        assertThat(header).isEqualTo(WooPosModalHeader.Close(close, title = null))
    }

    @Test
    fun `given refund error, when mapping header, then shows close with its enabled state`() {
        // When
        val header = WooPosRefundState.Error(
            title = R.string.woopos_refund_creating_error_title,
            message = "Error",
            errorType = WooPosRefundState.Error.ErrorType.Processing,
        ).header()

        // Then
        assertThat(header).isEqualTo(WooPosModalHeader.Close(close, title = null))
    }

    @Test
    fun `given loading or no refundable items, when mapping header, then shows no header`() {
        listOf(WooPosRefundState.Loading, WooPosRefundState.NoRefundableItems).forEach { state ->
            // When
            val header = state.header()

            // Then
            assertThat(header).isEqualTo(WooPosModalHeader.None)
        }
    }

    private fun WooPosRefundState.header() = refundModalHeader(
        reviewTitle = REVIEW_TITLE,
        back = back,
        close = close,
    )

    private fun content(step: RefundStep) = WooPosRefundState.Content(
        orderId = 1L,
        orderNumber = "1",
        currency = "USD",
        refundableItems = emptyList(),
        itemImageUrls = emptyMap(),
        selectedItemIds = emptySet(),
        allItemsSelected = true,
        itemsCount = 1,
        subtotal = BigDecimal.TEN,
        taxes = BigDecimal.ZERO,
        total = BigDecimal.TEN,
        formattedSubtotal = "$10.00",
        formattedTaxes = "$0.00",
        formattedTotal = "$10.00",
        paymentMethod = "Cash",
        step = step,
    )

    private companion object {
        const val REVIEW_TITLE = "Review refund"
    }
}
