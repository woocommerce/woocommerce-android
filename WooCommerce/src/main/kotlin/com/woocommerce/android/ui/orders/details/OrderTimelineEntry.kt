package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.Refund
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelStatus
import java.math.BigDecimal
import java.util.Date
import java.util.concurrent.TimeUnit

sealed interface OrderTimelineEntry {
    val date: Date

    data class Note(val note: OrderNote) : OrderTimelineEntry {
        override val date: Date = note.dateCreated
    }

    data class Refunded(override val date: Date, val amount: BigDecimal) : OrderTimelineEntry

    data class ShippingLabelPurchased(override val date: Date) : OrderTimelineEntry
}

/**
 * Merges the order's events into a single list, newest first. Only events with a known time belong here, so shipment
 * trackings, which only have a day, are left out.
 */
fun buildOrderTimeline(
    notes: List<OrderNote>,
    refunds: List<Refund>,
    shippingLabels: List<ShippingLabelModel>
): List<OrderTimelineEntry> {
    val entries = notes.sortedByDescending { it.remoteNoteId }.map { OrderTimelineEntry.Note(it) } +
        refundEntries(refunds, notes) +
        shippingLabels.mapNotNull { it.toTimelineEntry() }

    return entries.sortedByDescending { it.date }
}

/**
 * Some payment gateways, such as Stripe and WooPayments, add a note with the amount right after they refund an order.
 * Those refunds are left out, because the note already tells about them. Each note stands for a single refund.
 */
private fun refundEntries(refunds: List<Refund>, notes: List<OrderNote>): List<OrderTimelineEntry> {
    val gatewayNotes = notes.filter { it.isSystemNote }.toMutableList()

    return refunds
        .mapNotNull { refund -> refund.dateCreatedGmt?.let { OrderTimelineEntry.Refunded(it, refund.amount) } }
        .sortedByDescending { it.date }
        .filter { refund ->
            val amountRegex = refund.amount.toNoteRegex()
            val gatewayNote = gatewayNotes.find { note ->
                note.dateCreated.time - refund.date.time in 0..REFUND_NOTE_MAX_DELAY &&
                    amountRegex.containsMatchIn(note.note)
            }
            gatewayNote == null || !gatewayNotes.remove(gatewayNote)
        }
}

/**
 * Matches the amount in any store format, such as 1,234.50 or 1.234,50, but not as a part of a longer number or an id.
 */
private fun BigDecimal.toNoteRegex(): Regex {
    val amount = toPlainString()
    val whole = amount.substringBefore('.').replace(THOUSANDS_REGEX, "(?:&nbsp;|[^0-9])?")
    val decimals = amount.substringAfter('.', missingDelimiterValue = "")
        .let { if (it.isEmpty()) "" else "[.,]$it" }
    return Regex("""(?<![\w#.,])$whole$decimals(?!\w|[.,]\d)""")
}

private fun ShippingLabelModel.toTimelineEntry(): OrderTimelineEntry? =
    createdDate
        ?.takeIf { status == ShippingLabelStatus.PURCHASED || status == ShippingLabelStatus.ANONYMIZED }
        ?.let { OrderTimelineEntry.ShippingLabelPurchased(it) }

private val REFUND_NOTE_MAX_DELAY = TimeUnit.MINUTES.toMillis(5)
private val THOUSANDS_REGEX = Regex("""\B(?=(\d{3})+$)""")
