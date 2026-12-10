package com.woocommerce.android.ui.payments.refunds

import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.woocommerce.android.R
import com.woocommerce.android.extensions.navigateBackWithNotice

class RefundSentOrderUpdateFailedDialog : DialogFragment() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.order_refunds_refund_sent_order_update_failed_title)
            .setMessage(R.string.order_refunds_refund_sent_order_update_failed_message)
            .setPositiveButton(R.string.order_refunds_back_to_order) { _, _ ->
                navigateBackWithNotice(
                    key = REFUND_SENT_ORDER_UPDATE_FAILED_NOTICE,
                    destinationId = R.id.refundSummaryFragment
                )
            }
            .create()

    companion object {
        const val REFUND_SENT_ORDER_UPDATE_FAILED_NOTICE = "refund_sent_order_update_failed_notice"
    }
}
