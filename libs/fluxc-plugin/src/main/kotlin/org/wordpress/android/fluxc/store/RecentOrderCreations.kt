package org.wordpress.android.fluxc.store

import android.os.SystemClock
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.OrderMappingConst.CHARGE_ID_KEY
import org.wordpress.android.fluxc.persistence.entity.OrderEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class RecentOrderCreations internal constructor(internal val elapsedRealtimeNanos: () -> Long) {
    @Inject constructor() : this(SystemClock::elapsedRealtimeNanos)

    private class Creation(val order: OrderEntity, val receivedAt: Long) {
        var claimed = false
        fun isFresh(time: Long) = time - receivedAt in 0..MAX_AGE_NANOS
    }

    private val creations = mutableMapOf<Pair<LocalId, Long>, Creation>()

    @Synchronized
    internal fun record(order: OrderEntity, time: Long = elapsedRealtimeNanos()) {
        creations.values.removeAll { !it.isFresh(time) }
        val key = order.localSiteId to order.orderId
        if (order.hasPaymentDetails() && order.isUnpaid()) {
            creations[key] = Creation(order, time)
        } else {
            creations.remove(key)
        }
    }

    private fun OrderEntity.hasPaymentDetails() =
        localSiteId.value > 0 && orderId > 0 && orderKey.isNotBlank() &&
            currency.isNotBlank() && DECIMAL_TOTAL.matches(total)

    private fun OrderEntity.isUnpaid() =
        (status == "auto-draft" || status == "pending") && datePaid.isEmpty() &&
            metaData.none { it.key == CHARGE_ID_KEY }

    @Synchronized
    fun discard(siteId: LocalId, orderId: Long) {
        creations.remove(siteId to orderId)
    }

    suspend fun take(siteId: LocalId, orderId: Long, local: suspend () -> OrderEntity?): OrderEntity? {
        val key = siteId to orderId
        val creation = synchronized(this) {
            val entry = creations[key] ?: return null
            if (entry.claimed) {
                creations.remove(key)
                return null
            }
            entry.claimed = true
            entry
        }
        if (!creation.isFresh(elapsedRealtimeNanos()) || creation.order != local()) return null
        return synchronized(this) {
            creation.order.takeIf { creations[key] === creation && creation.isFresh(elapsedRealtimeNanos()) }
        }
    }

    @Synchronized
    fun confirmPayment(siteId: LocalId, orderId: Long): Boolean {
        val creation = creations.remove(siteId to orderId) ?: return false
        return creation.claimed && creation.isFresh(elapsedRealtimeNanos())
    }

    private companion object {
        val DECIMAL_TOTAL = Regex("""-?[0-9]+(?:\.[0-9]+)?""")
        val MAX_AGE_NANOS = 10.seconds.inWholeNanoseconds
    }
}
