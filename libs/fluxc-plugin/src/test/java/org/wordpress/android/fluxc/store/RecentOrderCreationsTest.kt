package org.wordpress.android.fluxc.store

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.persistence.entity.OrderEntity

class RecentOrderCreationsTest {
    private var now = 100_000_000_000L
    private val creations = RecentOrderCreations { now }
    private val order = OrderEntity(
        localSiteId = LocalId(1),
        orderId = 2,
        orderKey = "key",
        currency = "EUR",
        total = "42.50",
        status = "auto-draft",
        dateCreated = "2001-01-01T00:00:00Z"
    )

    @Test
    fun `when the first attempt starts within ten seconds, then return the response regardless of store time`() =
        runTest {
            listOf(0L, 9_999_000_000L, 10_000_000_000L).forEach { elapsed ->
                creations.record(order)
                now += elapsed
                assertThat(take()).isSameAs(order)
            }
        }

    @Test
    fun `when the elapsed time is negative or exceeds ten seconds, then fetch even if the local order is identical`() = runTest {
        listOf(-1L, 10_000_000_001L, 10_001_000_000L).forEach { elapsed ->
            creations.record(order)
            now += elapsed
            assertThat(take()).isNull()
        }
    }

    @Test
    fun `when the local read takes more than ten seconds, then check elapsed time after the read`() = runTest {
        creations.record(order)
        val result = creations.take(order.localSiteId, order.orderId) {
            now += 11_000_000_000L
            order
        }
        assertThat(result).isNull()
    }

    @Test
    fun `when a list order, a restart or another site or order has no matching creation, then fetch`() = runTest {
        assertThat(take()).isNull()
        creations.record(order)
        assertThat(RecentOrderCreations { now }.take(order.localSiteId, order.orderId) { order }).isNull()
        assertThat(take(order.copy(localSiteId = LocalId(2)))).isNull()
        assertThat(take(order.copy(orderId = 3))).isNull()
        assertThat(take()).isSameAs(order)
    }

    @Test
    fun `when the stored order is missing or changed, then discard the response`() = runTest {
        listOf(
            null,
            order.copy(total = "1.00"),
            order.copy(currency = "USD"),
            order.copy(datePaid = "2026-01-01T00:00:00Z"),
            order.copy(orderKey = "other"),
            order.copy(status = "completed")
        ).forEach { local ->
            creations.record(order)
            assertThat(creations.take(order.localSiteId, order.orderId) { local }).isNull()
            assertThat(take()).isNull()
        }
    }

    @Test
    fun `when creation data is incomplete or shows payment, then fetch`() = runTest {
        listOf(
            order.copy(total = ""),
            order.copy(total = "1e2"),
            order.copy(total = "10."),
            order.copy(localSiteId = LocalId(0)),
            order.copy(metaData = listOf(WCMetaData(1L, "_charge_id", "charge"))),
            order.copy(currency = ""),
            order.copy(datePaid = "2026-01-01T00:00:00Z"),
            order.copy(orderKey = ""),
            order.copy(status = ""),
            order.copy(status = "processing"),
            order.copy(status = "on-hold"),
            order.copy(orderId = 0)
        ).forEach {
            creations.record(it)
            assertThat(take(it)).isNull()
        }
    }

    @Test
    fun `given two orders, when the first is edited, then only the second can skip`() = runTest {
        val other = order.copy(orderId = 3)
        creations.record(order)
        creations.record(other)
        creations.discard(order.localSiteId, order.orderId)
        assertThat(take()).isNull()
        assertThat(take(other)).isSameAs(other)
    }

    @Test
    fun `when two attempts overlap, then neither can rely on the create response`() = runTest {
        creations.record(order)
        val attempts = List(2) {
            async {
                creations.take(order.localSiteId, order.orderId) {
                    yield()
                    order
                }
            }
        }
        assertThat(attempts.awaitAll().filterNotNull()).isEmpty()
        assertThat(take()).isNull()
    }

    @Test
    fun `when preparation takes ten seconds, then the creation can be confirmed only once`() = runTest {
        creations.record(order)
        assertThat(take()).isSameAs(order)
        now += 10_000_000_000L
        assertThat(creations.confirmPayment(order.localSiteId, order.orderId)).isTrue()
        assertThat(creations.confirmPayment(order.localSiteId, order.orderId)).isFalse()
    }

    @Test
    fun `when preparation takes more than ten seconds, then the creation expires`() = runTest {
        creations.record(order)
        assertThat(take()).isSameAs(order)
        now += 10_000_000_001L
        assertThat(creations.confirmPayment(order.localSiteId, order.orderId)).isFalse()
    }

    private suspend fun take(local: OrderEntity = order) =
        creations.take(local.localSiteId, local.orderId) { local }
}
