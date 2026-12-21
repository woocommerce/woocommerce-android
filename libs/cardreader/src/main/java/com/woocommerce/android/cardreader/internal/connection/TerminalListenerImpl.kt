package com.woocommerce.android.cardreader.internal.connection

import com.stripe.stripeterminal.external.callable.TerminalListener
import com.stripe.stripeterminal.external.models.ConnectionStatus
import com.stripe.stripeterminal.external.models.PaymentStatus
import com.woocommerce.android.cardreader.LogWrapper
import com.woocommerce.android.cardreader.connection.CardReaderStatus
import com.woocommerce.android.cardreader.internal.LOG_TAG
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow

internal class TerminalListenerImpl(
    private val logWrapper: LogWrapper,
) : TerminalListener {
    private val _readerStatus = MutableStateFlow<CardReaderStatus>(CardReaderStatus.NotConnected())
    val readerStatus: StateFlow<CardReaderStatus> = _readerStatus

    // Stripe starts processing once the card is collected and the payment is about to be confirmed. No replay, so a new
    // payment never sees an earlier payment's card.
    private val _cardCollectedEvents = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val cardCollectedEvents = _cardCollectedEvents.asSharedFlow()

    fun updateReaderStatus(newStatus: CardReaderStatus) {
        _readerStatus.value = newStatus
    }

    override fun onConnectionStatusChange(status: ConnectionStatus) {
        logWrapper.d(LOG_TAG, "onConnectionStatusChange: ${status.name}")
    }

    override fun onPaymentStatusChange(status: PaymentStatus) {
        logWrapper.d(LOG_TAG, "onPaymentStatusChange: ${status.name}")
        if (status == PaymentStatus.PROCESSING) _cardCollectedEvents.tryEmit(Unit)
    }
}
