package com.woocommerce.android.ui.woopos.orders.details.refund

import com.woocommerce.android.R
import com.woocommerce.android.viewmodel.ResourceProvider
import javax.inject.Inject

class WooPosMapRefundFailure @Inject constructor(
    private val resourceProvider: ResourceProvider,
) {
    operator fun invoke(failure: WooPosRefundSubmissionState.Failure): WooPosRefundState {
        // On a backend-only notification the card is already reversed and only the store call
        // failed, so the mapped code is ignored: every recovery it offers leads back into the flow,
        // and walking it again would refund the card a second time. Only the store update is retried.
        if (failure.retryBackendNotificationOnly) return storeNotUpdated()

        val apiError = WooPosRefundApiError.fromCode(failure.apiErrorCode)
        if (apiError == WooPosRefundApiError.OrderNotRefundable) {
            return WooPosRefundState.NoRefundableItems
        }

        return WooPosRefundState.Error(
            title = if (apiError == WooPosRefundApiError.RefundSentOrderUpdateFailed) {
                R.string.woopos_refund_error_refund_sent_order_update_failed_title
            } else {
                R.string.woopos_refund_creating_error_title
            },
            message = failure.message,
            errorType = WooPosRefundState.Error.ErrorType.Processing,
            recovery = when {
                apiError != null -> apiError.recovery
                failure.canRetry -> WooPosRefundState.Recovery.Retry
                else -> WooPosRefundState.Recovery.None
            },
        )
    }

    fun storeNotUpdated() = WooPosRefundState.Error(
        title = R.string.woopos_refund_creating_error_title,
        message = resourceProvider.getString(R.string.woopos_refund_error_store_not_updated),
        errorType = WooPosRefundState.Error.ErrorType.StoreNotUpdated,
        recovery = WooPosRefundState.Recovery.Retry,
    )
}
