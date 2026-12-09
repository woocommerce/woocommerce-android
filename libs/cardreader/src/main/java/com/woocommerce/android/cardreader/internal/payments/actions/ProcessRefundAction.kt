package com.woocommerce.android.cardreader.internal.payments.actions

import com.stripe.stripeterminal.external.models.CollectRefundConfiguration
import com.stripe.stripeterminal.external.models.ProcessRefundParameters
import com.stripe.stripeterminal.external.models.Refund
import com.stripe.stripeterminal.external.models.TerminalException
import com.woocommerce.android.cardreader.internal.wrappers.TerminalWrapper

internal class ProcessRefundAction(private val terminal: TerminalWrapper) {
    sealed class ProcessRefundStatus {
        data class Success(val refund: Refund) : ProcessRefundStatus()
        data class Failure(val exception: TerminalException) : ProcessRefundStatus()
    }

    suspend fun processRefund(
        refundParameters: ProcessRefundParameters,
        refundConfiguration: CollectRefundConfiguration,
        onCollectionCancellationAvailable: ((() -> Unit) -> Unit)? = null,
    ): ProcessRefundStatus {
        return try {
            val refund = if (onCollectionCancellationAvailable == null) {
                terminal.processRefund(refundParameters, refundConfiguration)
            } else {
                terminal.processRefund(refundParameters, refundConfiguration, onCollectionCancellationAvailable)
            }
            ProcessRefundStatus.Success(refund)
        } catch (e: TerminalException) {
            ProcessRefundStatus.Failure(e)
        }
    }
}
