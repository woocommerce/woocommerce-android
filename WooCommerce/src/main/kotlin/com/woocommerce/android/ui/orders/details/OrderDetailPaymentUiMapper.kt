package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.R
import com.woocommerce.android.extensions.isEqualTo
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Refund
import com.woocommerce.android.ui.orders.details.adapter.OrderDetailRefundsLineBuilder
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.viewmodel.ResourceProvider
import java.math.BigDecimal
import javax.inject.Inject

class OrderDetailPaymentUiMapper @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val dateFormatter: DateFormatter,
    private val refundsLineBuilder: OrderDetailRefundsLineBuilder,
) {
    fun map(
        order: Order,
        refunds: List<Refund>,
        receiptButtonStatus: OrderDetailViewState.ReceiptButtonStatus,
        format: (BigDecimal) -> String,
    ): OrderDetailPaymentUiState {
        val refundTotal = order.refundTotal
        return OrderDetailPaymentUiState(
            showCoreBreakdown = !(order.total isEqualTo BigDecimal.ZERO),
            formattedProductsTotal = format(order.productsTotal),
            formattedShippingTotal = format(order.shippingTotal),
            formattedTaxesTotal = format(order.totalTax),
            formattedTotal = format(order.total),
            discount = discount(order, format),
            formattedFeesTotal = if (order.feesTotal isEqualTo BigDecimal.ZERO) null else format(order.feesTotal),
            giftCardSummary = giftCardSummary(order.giftCards, format),
            paidSummary = paidSummary(order, format),
            refundSection = if (refundTotal > BigDecimal.ZERO) {
                OrderDetailPaymentRefundSectionUi(
                    formattedNewTotal = format(order.total - refundTotal),
                    refunds = refundsUi(order, refunds, format),
                )
            } else {
                null
            },
            isIssueRefundVisible = isIssueRefundVisible(order, refunds),
            isCollectPaymentVisible = !order.isOrderPaid,
            receiptButtonStatus = receiptButtonStatus,
        )
    }

    private fun discount(order: Order, format: (BigDecimal) -> String): OrderDetailPaymentAdjustmentUi? {
        if (order.discountTotal isEqualTo BigDecimal.ZERO) return null
        return OrderDetailPaymentAdjustmentUi(
            formattedTotal = resourceProvider.getString(R.string.negative_currency, format(order.discountTotal)),
            itemsText = if (order.discountCodes.isNotNullOrEmpty()) {
                resourceProvider.getString(R.string.orderdetail_discount_items, order.discountCodes)
            } else {
                ""
            },
        )
    }

    private fun giftCardSummary(
        giftCards: List<GiftCardSummary>,
        format: (BigDecimal) -> String,
    ): OrderDetailPaymentAdjustmentUi? {
        if (giftCards.isEmpty()) return null
        return OrderDetailPaymentAdjustmentUi(
            formattedTotal = resourceProvider.getString(
                R.string.negative_currency,
                format(giftCards.sumOf { it.used }),
            ),
            itemsText = resourceProvider.getString(
                R.string.orderdetail_discount_items,
                giftCards.joinToString(",\n") { it.code },
            ),
        )
    }

    private fun paidSummary(order: Order, format: (BigDecimal) -> String): OrderDetailPaidSummaryUi {
        val datePaid = order.datePaid
        val hasPaymentMethod = order.paymentMethodTitle.isNotEmpty()
        return if (datePaid == null) {
            OrderDetailPaidSummaryUi.OnHold(
                message = if (hasPaymentMethod) {
                    resourceProvider.getString(R.string.orderdetail_payment_summary_onhold, order.paymentMethodTitle)
                } else {
                    resourceProvider.getString(R.string.orderdetail_payment_summary_onhold_plain)
                }
            )
        } else {
            val dateText = dateFormatter.formatMediumDate(datePaid)
            OrderDetailPaidSummaryUi.Paid(
                formattedPaidAmount = format(order.total),
                message = if (hasPaymentMethod) {
                    resourceProvider.getString(
                        R.string.orderdetail_payment_summary_completed,
                        dateText,
                        order.paymentMethodTitle
                    )
                } else {
                    dateText
                },
            )
        }
    }

    private fun refundsUi(
        order: Order,
        refunds: List<Refund>,
        format: (BigDecimal) -> String,
    ): OrderDetailPaymentRefundsUi {
        if (refunds.isEmpty()) {
            return OrderDetailPaymentRefundsUi.TotalOnly(formattedRefundTotal = format(order.refundTotal))
        }
        val defaultMethod = resourceProvider.getString(R.string.order_refunds_manual_refund)
        return OrderDetailPaymentRefundsUi.Items(
            rows = refunds.map { refund ->
                OrderDetailPaymentRefundRowUi(
                    id = refund.id,
                    title = resourceProvider.getString(
                        R.string.orderdetail_refunded_line_with_info,
                        refundsLineBuilder.buildRefundLine(refund)
                    ),
                    formattedAmount = resourceProvider.getString(
                        R.string.orderdetail_refund_amount,
                        format(refund.amount)
                    ),
                    subtitle = resourceProvider.getString(
                        R.string.orderdetail_refund_detail,
                        dateFormatter.formatMediumDate(refund.dateCreated),
                        refund.getRefundMethod(
                            paymentMethodTitle = order.paymentMethodTitle,
                            isCashPayment = order.isCashPayment,
                            defaultValue = defaultMethod,
                        ),
                    ),
                )
            }
        )
    }

    private fun isIssueRefundVisible(order: Order, refunds: List<Refund>): Boolean {
        if (refunds.isEmpty()) return order.isRefundAvailable
        val refundedQuantity = refunds.sumOf { refund -> refund.items.sumOf { it.quantity } }
        return order.quantityOfItemsWhichPossibleToRefund - refundedQuantity > 0 && order.isRefundAvailable
    }
}
