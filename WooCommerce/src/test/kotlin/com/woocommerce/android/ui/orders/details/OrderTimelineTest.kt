package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.Refund
import com.woocommerce.android.ui.orders.wooshippinglabels.ShippingLabelSampleData
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.Date

class OrderTimelineTest {
    @Test
    fun `given notes in mixed order, when building the timeline, then the newest note comes first`() {
        val oldest = note("Oldest", REFUND_TIME.minusSeconds(1)).copy(remoteNoteId = 1)
        val sameTimeLowerId = note("Lower id", REFUND_TIME).copy(remoteNoteId = 2)
        val sameTimeHigherId = note("Higher id", REFUND_TIME).copy(remoteNoteId = 3)

        assertThat(build(notes = listOf(oldest, sameTimeLowerId, sameTimeHigherId))).containsExactly(
            OrderTimelineEntry.Note(sameTimeHigherId),
            OrderTimelineEntry.Note(sameTimeLowerId),
            OrderTimelineEntry.Note(oldest)
        )
    }

    @Test
    fun `given a manual refund, when building the timeline, then it is placed among the notes by date`() {
        val before = note("Payment complete.", REFUND_TIME.minusSeconds(3600))
        val after = note("Order status changed from Processing to Completed.", REFUND_TIME.plusSeconds(3600))

        val timeline = build(notes = listOf(after, before), refunds = listOf(refund("43.00")))

        assertThat(timeline).containsExactly(
            OrderTimelineEntry.Note(after),
            OrderTimelineEntry.Refunded(Date.from(REFUND_TIME), BigDecimal("43.00")),
            OrderTimelineEntry.Note(before)
        )
    }

    @Test
    fun `given a gateway note with the same amount, when building the timeline, then the refund is not repeated`() {
        val stripe = "Refunded <span class=\"woocommerce-Price-amount amount\"><bdi>" +
            "<span class=\"woocommerce-Price-currencySymbol\">&#36;</span>1,043.50</bdi></span>" +
            " - Refund ID: re_3Qk81x - Reason: "

        val timeline = build(
            notes = listOf(note(stripe, REFUND_TIME.plusSeconds(3))),
            refunds = listOf(refund("1043.50"))
        )

        assertThat(timeline).noneMatch { it is OrderTimelineEntry.Refunded }
    }

    @Test
    fun `given gateway notes in other number formats, when building the timeline, then the refund is not repeated`() {
        val amounts = mapOf(
            "1.043,50&nbsp;&euro;" to "1043.50",
            "1&nbsp;043,50 zł" to "1043.50",
            "CHF 1’043.50" to "1043.50",
            "¥1,043" to "1043"
        )

        amounts.forEach { (formatted, amount) ->
            val timeline = build(
                notes = listOf(note("A refund of $formatted was successfully processed", REFUND_TIME)),
                refunds = listOf(refund(amount))
            )

            assertThat(timeline).describedAs(formatted).noneMatch { it is OrderTimelineEntry.Refunded }
        }
    }

    @Test
    fun `given notes that are not about the refund, when building the timeline, then the refund is kept`() {
        val timeline = build(
            notes = listOf(
                note("Refunded $10.00 - Refund ID: re_4300", REFUND_TIME),
                note("Item #43 stock increased from 4299 to 4300.", REFUND_TIME),
                note("A refund of $143.00 was successfully processed", REFUND_TIME),
                note("A payment of $43.00 was successfully charged", REFUND_TIME.minusSeconds(60)),
                note("A refund of $43.00 was successfully processed", REFUND_TIME.plusSeconds(3600)),
                note("I refunded $43.00 in cash", REFUND_TIME, isSystemNote = false)
            ),
            refunds = listOf(refund("43.00"))
        )

        assertThat(timeline).contains(OrderTimelineEntry.Refunded(Date.from(REFUND_TIME), BigDecimal("43.00")))
    }

    @Test
    fun `given two refunds of the same amount and one gateway note, when building the timeline, then one is kept`() {
        val manualRefundTime = REFUND_TIME.plusSeconds(180)

        val timeline = build(
            notes = listOf(note("Refunded $10.00 - Refund ID: re_3Qk81x", REFUND_TIME.plusSeconds(3))),
            refunds = listOf(refund("10.00"), refund("10.00", time = manualRefundTime))
        )

        assertThat(timeline.filterIsInstance<OrderTimelineEntry.Refunded>())
            .containsExactly(OrderTimelineEntry.Refunded(Date.from(manualRefundTime), BigDecimal("10.00")))
    }

    @Test
    fun `given a refund without a GMT date, when building the timeline, then it is left out`() {
        assertThat(build(refunds = listOf(refund("43.00", time = null)))).isEmpty()
    }

    @Test
    fun `given shipping labels, when building the timeline, then only the purchased ones are shown`() {
        val purchased = label(ShippingLabelStatus.PURCHASED)
        val failed = label(ShippingLabelStatus.PURCHASE_ERROR)

        assertThat(build(labels = listOf(purchased, failed)))
            .containsExactly(OrderTimelineEntry.ShippingLabelPurchased(Date.from(LABEL_TIME)))
    }

    private fun build(
        notes: List<OrderNote> = emptyList(),
        refunds: List<Refund> = emptyList(),
        labels: List<ShippingLabelModel> = emptyList()
    ) = buildOrderTimeline(notes, refunds, labels)

    private fun note(text: String, time: Instant, isSystemNote: Boolean = true) =
        OrderNote(dateCreated = Date.from(time), isCustomerNote = false, isSystemNote = isSystemNote, note = text)

    private fun refund(amount: String, time: Instant? = REFUND_TIME) = Refund(
        id = 1L,
        dateCreated = Date(),
        amount = BigDecimal(amount),
        reason = null,
        automaticGatewayRefund = false,
        items = emptyList(),
        shippingLines = emptyList(),
        feeLines = emptyList(),
        dateCreatedGmt = time?.let { Date.from(it) }
    )

    private fun label(status: ShippingLabelStatus) =
        requireNotNull(ShippingLabelSampleData.getShippingLabelUIModel(purchased = true).label)
            .copy(status = status, createdDate = Date.from(LABEL_TIME))

    private companion object {
        val REFUND_TIME: Instant = Instant.parse("2026-01-02T10:00:00Z")
        val LABEL_TIME: Instant = Instant.parse("2026-01-02T12:00:00Z")
    }
}
