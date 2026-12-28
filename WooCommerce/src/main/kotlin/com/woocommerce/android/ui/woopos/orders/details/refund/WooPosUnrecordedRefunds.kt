package com.woocommerce.android.ui.woopos.orders.details.refund

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import dagger.hilt.android.qualifiers.ApplicationContext
import org.wordpress.android.fluxc.model.refunds.ComputedRefundLineItem
import org.wordpress.android.fluxc.model.refunds.RefundRequestItem
import java.math.BigDecimal
import javax.inject.Inject

/**
 * Refunds the reader already paid out to an Interac card, but the store hasn't recorded yet. Losing one lets the
 * cashier refund the card twice, so they survive an app restart and, in a file of their own keyed by the store URL,
 * a logout.
 */
class WooPosUnrecordedRefunds @Inject constructor(
    @ApplicationContext private val context: Context,
    private val selectedSite: SelectedSite,
    private val gson: Gson,
) {
    private val preferences by lazy { context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE) }

    fun save(request: WooPosRefundSubmissionRequest) {
        val refund = WooPosUnrecordedRefund(
            amount = request.refundAmount,
            reason = request.refundReason,
            items = request.refundItems,
            serverLineItems = request.serverLineItems,
            refundTotalBefore = request.order.refundTotal,
        )
        preferences.edit { putString(key(request.orderId), gson.toJson(refund)) }
    }

    fun get(orderId: Long): WooPosUnrecordedRefund? =
        preferences.getString(key(orderId), null)?.let { gson.fromJson(it, WooPosUnrecordedRefund::class.java) }

    fun remove(orderId: Long) = preferences.edit { remove(key(orderId)) }

    private fun key(orderId: Long) = "${selectedSite.get().url}_$orderId"

    private companion object {
        const val FILE_NAME = "woopos_unrecorded_refunds"
    }
}

data class WooPosUnrecordedRefund(
    @SerializedName("amount") val amount: BigDecimal,
    @SerializedName("reason") val reason: String,
    @SerializedName("items") val items: List<RefundRequestItem>,
    @SerializedName("server_line_items") val serverLineItems: List<ComputedRefundLineItem>?,
    @SerializedName("refund_total_before") val refundTotalBefore: BigDecimal,
) {
    /** The store can record the refund without this app: from the WooPayments webhook, or by hand in the admin. */
    fun isRecordedOn(order: Order): Boolean = order.refundTotal - refundTotalBefore >= amount

    fun toStoreUpdateRequest(order: Order) = WooPosRefundSubmissionRequest(
        order = order,
        refundAmount = amount,
        refundReason = reason,
        refundItems = items,
        serverLineItems = serverLineItems,
        cardRefundAlreadySucceeded = true,
    )
}
