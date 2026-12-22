package com.woocommerce.android.ui.woopos.orders.details

import androidx.compose.runtime.Immutable
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.LineItemRow
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersState.OrderDetailsViewState.Computed.Details.LineItemsState

@Immutable
sealed class WooPosOrderDetailsState {
    @Immutable
    data object Idle : WooPosOrderDetailsState()

    @Immutable
    data object Loading : WooPosOrderDetailsState()

    @Immutable
    data class Loaded(
        val details: Details,
        val dialogState: DialogState
    ) : WooPosOrderDetailsState()

    @Immutable
    data class Error(val message: String) : WooPosOrderDetailsState()

    @Immutable
    sealed class DialogState {
        data object Hidden : DialogState()

        data class RefundDetails(
            val label: String,
            val items: List<LineItemRow>,
            val itemsSubtotalLabel: String,
            val itemsSubtotalAmount: String,
            val tax: String,
            val refundTotal: String,
            val paymentMethodTitle: String?,
        ) : DialogState()
    }
}

internal fun WooPosOrderDetailsState.itemImageUrls(): Map<Long, String> = when (this) {
    is WooPosOrderDetailsState.Loaded -> when (val lineItems = details.lineItems) {
        is LineItemsState.Loaded -> lineItems.items.mapNotNull { row -> row.imageUrl?.let { row.id to it } }.toMap()
        LineItemsState.Loading -> emptyMap()
    }
    WooPosOrderDetailsState.Idle,
    WooPosOrderDetailsState.Loading,
    is WooPosOrderDetailsState.Error -> emptyMap()
}
