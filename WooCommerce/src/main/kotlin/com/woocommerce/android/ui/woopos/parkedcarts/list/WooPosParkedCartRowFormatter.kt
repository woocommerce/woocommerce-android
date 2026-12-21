package com.woocommerce.android.ui.woopos.parkedcarts.list

import android.text.format.DateUtils
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCart
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import java.util.Date
import javax.inject.Inject

class WooPosParkedCartRowFormatter @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val formatPrice: WooPosFormatPrice,
    private val relativeTimeFormatter: WooPosRelativeTimeFormatter,
) {
    fun format(cart: WooPosParkedCart, now: Date): WooPosParkedCartsState.Row {
        val itemSummary = itemSummary(cart.itemNames)
        val itemCount = resourceProvider.getQuantityString(
            quantity = cart.itemCount,
            default = R.string.woopos_parked_carts_item_count_multiple,
            zero = R.string.woopos_parked_carts_item_count_multiple,
            one = R.string.woopos_parked_carts_item_count,
        )
        val age = relativeTimeFormatter.format(cart.parkedAt, now)
        val total = formatPrice(cart.total.toBigDecimalOrNull(), cart.currency)
        // Item names go in the subtitle only when the name, not the items, is the title.
        val subtitleItems = itemSummary.takeIf { cart.name != null }

        return WooPosParkedCartsState.Row(
            id = cart.id,
            title = cart.name
                ?: itemSummary
                ?: resourceProvider.getString(R.string.woopos_parked_carts_row_fallback_title),
            subtitle = if (subtitleItems != null) {
                resourceProvider.getString(
                    R.string.woopos_parked_carts_row_subtitle_with_items,
                    total,
                    itemCount,
                    age,
                    subtitleItems,
                )
            } else {
                resourceProvider.getString(R.string.woopos_parked_carts_row_subtitle, total, itemCount, age)
            },
        )
    }

    private fun itemSummary(names: List<String>): String? {
        if (names.isEmpty()) return null
        val shown = names.take(MAX_NAMED_ITEMS)
        val remaining = names.size - shown.size
        return if (remaining > 0) {
            resourceProvider.getString(R.string.woopos_parked_carts_row_items_and_more, shown[0], shown[1], remaining)
        } else {
            shown.joinToString(", ")
        }
    }

    private companion object {
        const val MAX_NAMED_ITEMS = 2
    }
}

class WooPosRelativeTimeFormatter @Inject constructor() {
    fun format(time: Date, now: Date): String =
        DateUtils.getRelativeTimeSpanString(time.time, now.time, DateUtils.MINUTE_IN_MILLIS).toString()
}
