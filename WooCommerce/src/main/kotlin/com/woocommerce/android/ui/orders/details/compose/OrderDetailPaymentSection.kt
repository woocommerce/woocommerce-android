package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooCell
import com.woocommerce.android.ui.compose.designsystem.component.WooCellTrailingAffordance
import com.woocommerce.android.ui.compose.designsystem.component.WooCircularProgressIndicator
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.component.WooFilledButton
import com.woocommerce.android.ui.compose.designsystem.component.WooOutlinedButton
import com.woocommerce.android.ui.orders.details.OrderDetailPaidSummaryUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundRowUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundSectionUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentRefundsUi
import com.woocommerce.android.ui.orders.details.OrderDetailPaymentUiState
import com.woocommerce.android.ui.orders.details.OrderDetailViewState

@Composable
internal fun OrderDetailPaymentSection(
    state: OrderDetailPaymentUiState,
    callbacks: OrderDetailPaymentCallbacks,
    modifier: Modifier = Modifier,
) {
    OrderDetailSectionCard(
        modifier = modifier.testTag(OrderDetailTestTags.PAYMENT_CARD),
        header = {
            OrderDetailSectionHeader(
                title = stringResource(R.string.order_detail_payment_header),
                titleTag = OrderDetailTestTags.PAYMENT_TITLE,
            )
        },
    ) {
        OrderDetailPaymentBreakdown(state = state)
        OrderDetailKeyValueRow(
            label = stringResource(R.string.order_total),
            value = state.formattedTotal,
            valueTag = OrderDetailTestTags.PAYMENT_TOTAL,
            textStyle = WooTheme.text.bodyLarge.emphasized,
        )
        WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
        OrderDetailPaidSummary(paidSummary = state.paidSummary)
        state.refundSection?.let { refundSection ->
            OrderDetailPaymentRefundSection(refundSection = refundSection)
        }
        WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
        OrderDetailReceiptCell(
            status = state.receiptButtonStatus,
            onClick = callbacks.onSeeReceiptClicked,
        )
        if (state.isCollectPaymentVisible || state.isIssueRefundVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space4),
                verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space4),
            ) {
                if (state.isCollectPaymentVisible) {
                    WooFilledButton(
                        text = stringResource(R.string.orderdetail_collect_payment_button),
                        onClick = callbacks.onCollectPaymentClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OrderDetailTestTags.PAYMENT_COLLECT_PAYMENT),
                    )
                }
                if (state.isIssueRefundVisible) {
                    WooOutlinedButton(
                        text = stringResource(R.string.orderdetail_issue_refund_button),
                        onClick = callbacks.onIssueRefundClicked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(OrderDetailTestTags.PAYMENT_ISSUE_REFUND),
                    )
                }
            }
        }
        OrderDetailInfoNoticeRow(
            text = stringResource(R.string.orderdetail_printing_instructions_button),
            onClick = callbacks.onPrintingInstructionsClicked,
            modifier = Modifier.testTag(OrderDetailTestTags.PAYMENT_PRINTING_INSTRUCTIONS),
        )
    }
}

@Composable
private fun OrderDetailPaymentBreakdown(state: OrderDetailPaymentUiState) {
    val hasBreakdown = state.showCoreBreakdown ||
        state.discount != null ||
        state.giftCardSummary != null ||
        state.formattedFeesTotal != null
    if (!hasBreakdown) return

    val rowPadding = WooTheme.spacing.space1
    val rowTextStyle = WooTheme.text.bodyMedium.regular
    Column(modifier = Modifier.padding(top = WooTheme.spacing.space3)) {
        if (state.showCoreBreakdown) {
            OrderDetailKeyValueRow(
                label = stringResource(R.string.products_total),
                value = state.formattedProductsTotal,
                valueTag = OrderDetailTestTags.PAYMENT_PRODUCTS_TOTAL,
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
        }
        state.discount?.let { discount ->
            OrderDetailKeyValueRow(
                label = stringResource(R.string.discount),
                value = discount.formattedTotal,
                valueTag = OrderDetailTestTags.PAYMENT_DISCOUNT_TOTAL,
                supportingText = discount.itemsText.ifEmpty { null },
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
        }
        state.giftCardSummary?.let { giftCards ->
            OrderDetailKeyValueRow(
                label = stringResource(R.string.gift_cards),
                value = giftCards.formattedTotal,
                valueTag = OrderDetailTestTags.PAYMENT_GIFT_CARD_TOTAL,
                supportingText = giftCards.itemsText.ifEmpty { null },
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
        }
        state.formattedFeesTotal?.let { fees ->
            OrderDetailKeyValueRow(
                label = stringResource(R.string.custom_amounts),
                value = fees,
                valueTag = OrderDetailTestTags.PAYMENT_FEES_TOTAL,
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
        }
        if (state.showCoreBreakdown) {
            OrderDetailKeyValueRow(
                label = stringResource(R.string.shipping),
                value = state.formattedShippingTotal,
                valueTag = OrderDetailTestTags.PAYMENT_SHIPPING_TOTAL,
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
            OrderDetailKeyValueRow(
                label = stringResource(R.string.taxes),
                value = state.formattedTaxesTotal,
                valueTag = OrderDetailTestTags.PAYMENT_TAXES_TOTAL,
                textStyle = rowTextStyle,
                verticalPadding = rowPadding,
            )
        }
    }
}

@Composable
private fun OrderDetailPaidSummary(paidSummary: OrderDetailPaidSummaryUi) {
    when (paidSummary) {
        is OrderDetailPaidSummaryUi.Paid -> Column(
            modifier = Modifier.padding(vertical = WooTheme.spacing.space3),
        ) {
            OrderDetailKeyValueRow(
                label = stringResource(R.string.orderdetail_payment_paid_by_customer),
                value = paidSummary.formattedPaidAmount,
                valueTag = OrderDetailTestTags.PAYMENT_PAID,
                textStyle = WooTheme.text.bodyLarge.emphasized,
                verticalPadding = WooTheme.spacing.space0,
            )
            OrderDetailPaymentCaption(
                text = paidSummary.message,
                tag = OrderDetailTestTags.PAYMENT_MESSAGE,
                verticalPadding = WooTheme.spacing.space0,
            )
        }
        is OrderDetailPaidSummaryUi.OnHold -> OrderDetailPaymentCaption(
            text = paidSummary.message,
            tag = OrderDetailTestTags.PAYMENT_MESSAGE,
        )
    }
}

@Composable
private fun OrderDetailPaymentRefundSection(refundSection: OrderDetailPaymentRefundSectionUi) {
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    when (val refunds = refundSection.refunds) {
        is OrderDetailPaymentRefundsUi.Items -> refunds.rows.forEachIndexed { index, refund ->
            if (index > 0) {
                WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
            }
            OrderDetailPaymentRefundRow(refund = refund)
        }
        is OrderDetailPaymentRefundsUi.TotalOnly -> OrderDetailKeyValueRow(
            label = stringResource(R.string.orderdetail_refunded),
            value = refunds.formattedRefundTotal,
            valueTag = OrderDetailTestTags.PAYMENT_REFUND_TOTAL,
            textStyle = WooTheme.text.bodyLarge.emphasized,
        )
    }
    WooDivider(modifier = Modifier.padding(start = WooTheme.padding.padding7))
    OrderDetailKeyValueRow(
        label = stringResource(R.string.orderdetail_net),
        value = refundSection.formattedNewTotal,
        valueTag = OrderDetailTestTags.PAYMENT_NEW_TOTAL,
        textStyle = WooTheme.text.bodyLarge.emphasized,
    )
}

@Composable
private fun OrderDetailReceiptCell(
    status: OrderDetailViewState.ReceiptButtonStatus,
    onClick: () -> Unit,
) {
    val title = stringResource(R.string.orderdetail_see_receipt_button)
    when (status) {
        OrderDetailViewState.ReceiptButtonStatus.Hidden -> Unit
        OrderDetailViewState.ReceiptButtonStatus.Visible -> WooCell(
            title = title,
            onClick = onClick,
            trailingContent = { WooCellTrailingAffordance() },
            modifier = Modifier.testTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT),
        )
        OrderDetailViewState.ReceiptButtonStatus.Loading -> WooCell(
            title = title,
            enabled = false,
            onClick = onClick,
            trailingContent = {
                WooCircularProgressIndicator(
                    modifier = Modifier
                        .size(RECEIPT_PROGRESS_SIZE)
                        .testTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT_PROGRESS),
                )
            },
            modifier = Modifier.testTag(OrderDetailTestTags.PAYMENT_SEE_RECEIPT),
        )
    }
}

@Composable
private fun OrderDetailPaymentRefundRow(refund: OrderDetailPaymentRefundRowUi) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.spacing.space3)
            .testTag(OrderDetailTestTags.refundRow(refund.id))
            .semantics(mergeDescendants = true) {},
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = refund.title,
                style = WooTheme.text.bodyLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(WooTheme.spacing.space4))
            Text(
                text = refund.formattedAmount,
                style = WooTheme.text.bodyLarge.emphasized,
                color = WooTheme.colors.surface.onDefault,
                textAlign = TextAlign.End,
            )
        }
        Text(
            text = refund.subtitle,
            style = WooTheme.text.bodyMedium.regular,
            color = WooTheme.colors.surface.onVariant,
        )
    }
}

@Composable
private fun OrderDetailPaymentCaption(
    text: String,
    tag: String,
    verticalPadding: Dp = WooTheme.spacing.space3,
) {
    Text(
        text = text,
        style = WooTheme.text.bodyMedium.regular,
        color = WooTheme.colors.surface.onVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WooTheme.padding.padding7, vertical = verticalPadding)
            .testTag(tag),
    )
}

private val RECEIPT_PROGRESS_SIZE = 20.dp
