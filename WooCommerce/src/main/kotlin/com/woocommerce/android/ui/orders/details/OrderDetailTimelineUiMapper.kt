package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.R
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.Refund
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.viewmodel.ResourceProvider
import org.wordpress.android.fluxc.utils.SiteUtils
import java.math.BigDecimal
import java.util.TimeZone
import javax.inject.Inject

class OrderDetailTimelineUiMapper @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val dateFormatter: DateFormatter,
    private val selectedSite: SelectedSite,
) {
    fun map(
        notes: List<OrderNote>,
        refunds: List<Refund>,
        shippingLabels: List<ShippingLabelModel>,
        format: (BigDecimal) -> String,
    ): OrderDetailTimelineUiState {
        val timeZone = storeTimeZone()
        return OrderDetailTimelineUiState(
            groups = buildOrderTimeline(notes, refunds, shippingLabels)
                .groupBy(
                    keySelector = { dateFormatter.formatMediumDate(it.date, timeZone) },
                    valueTransform = { entry(it, timeZone, format) },
                )
                .map { (dateHeader, entries) -> OrderDetailTimelineGroupUi(dateHeader, entries) }
        )
    }

    private fun entry(
        entry: OrderTimelineEntry,
        timeZone: TimeZone,
        format: (BigDecimal) -> String,
    ): OrderDetailTimelineEntryUi {
        val time = dateFormatter.formatTime(entry.date, timeZone)
        return when (entry) {
            is OrderTimelineEntry.Note -> OrderDetailTimelineEntryUi(
                content = OrderDetailTimelineContentUi.Note(type = entry.note.type(), html = entry.note.note),
                caption = if (entry.note.isSystemNote || entry.note.author.isBlank()) {
                    time
                } else {
                    "$time · ${entry.note.author}"
                },
            )
            is OrderTimelineEntry.Refunded -> OrderDetailTimelineEntryUi(
                content = OrderDetailTimelineContentUi.Refund(
                    resourceProvider.getString(R.string.order_detail_timeline_refunded, format(entry.amount))
                ),
                caption = time,
            )
            is OrderTimelineEntry.ShippingLabelPurchased -> OrderDetailTimelineEntryUi(
                content = OrderDetailTimelineContentUi.ShippingLabel(
                    resourceProvider.getString(R.string.order_detail_timeline_shipping_label_purchased)
                ),
                caption = time,
            )
        }
    }

    private fun OrderNote.type() = when {
        isCustomerNote -> OrderDetailNoteType.Customer
        isSystemNote -> OrderDetailNoteType.System
        else -> OrderDetailNoteType.Private
    }

    /**
     * The site only has its current UTC offset, which is an hour off for entries on the other side of a daylight saving
     * change. When the phone has the same offset, its time zone is used instead, because it knows about those changes.
     */
    private fun storeTimeZone(): TimeZone {
        val storeTimeZone = SiteUtils.getNormalizedTimezone(selectedSite.getOrNull()?.timezone)
        val phoneTimeZone = TimeZone.getDefault()
        val now = System.currentTimeMillis()
        return phoneTimeZone.takeIf { it.getOffset(now) == storeTimeZone.getOffset(now) } ?: storeTimeZone
    }
}
