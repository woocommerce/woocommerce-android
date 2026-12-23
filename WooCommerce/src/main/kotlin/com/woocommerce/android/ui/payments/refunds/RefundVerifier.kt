package com.woocommerce.android.ui.payments.refunds

import com.woocommerce.android.WooException
import com.woocommerce.android.extensions.isEqualTo
import com.woocommerce.android.tools.SelectedSite
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.store.WCRefundStore
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

/**
 * A failed refund request doesn't prove that the store has no refund: the response can get lost, or WooPayments can
 * record a card reader refund from Stripe's webhook. Compares the store's refunds before and after the attempt, so a
 * retry doesn't refund the customer again.
 */
class RefundVerifier @Inject constructor(
    private val selectedSite: SelectedSite,
    private val refundStore: WCRefundStore,
) {
    suspend fun fetchRefundIds(orderId: Long): Result<List<Long>> =
        fetchRefunds(orderId).map { refunds -> refunds.map { it.id } }

    suspend fun findNewRefund(orderId: Long, knownRefundIds: List<Long>, amount: BigDecimal): Result<WCRefundModel?> =
        fetchRefunds(orderId).map { refunds ->
            refunds.firstOrNull { refund ->
                // The store rounds the amount to its currency decimals, the app may hold more of them.
                refund.id !in knownRefundIds &&
                    refund.amount isEqualTo amount.setScale(refund.amount.scale(), RoundingMode.HALF_UP)
            }
        }

    private suspend fun fetchRefunds(orderId: Long): Result<List<WCRefundModel>> {
        val result = refundStore.fetchAllRefunds(selectedSite.get(), orderId)
        return if (result.isError) {
            Result.failure(WooException(result.error))
        } else {
            Result.success(result.model.orEmpty())
        }
    }
}
