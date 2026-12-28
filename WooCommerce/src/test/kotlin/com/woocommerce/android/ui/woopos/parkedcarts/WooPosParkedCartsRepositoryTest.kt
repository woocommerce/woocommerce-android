package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel.ItemClickedData
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsRepository
import com.woocommerce.android.ui.woopos.scantopay.WooPosScanToPayRepository
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.WCMetaDataValue
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.OrderRestClient
import org.wordpress.android.fluxc.persistence.entity.OrderEntity
import org.wordpress.android.fluxc.store.OrderUpdateStore
import org.wordpress.android.fluxc.store.WCOrderStore
import org.wordpress.android.fluxc.store.WCOrderStore.OrderError
import org.wordpress.android.fluxc.store.WCOrderStore.OrderErrorType
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Date

class WooPosParkedCartsRepositoryTest {
    private val site = SiteModel()
    private val selectedSite: SelectedSite = mock { on { getOrNull() } doReturn site }
    private val totalsRepository: WooPosTotalsRepository = mock()
    private val scanToPayRepository: WooPosScanToPayRepository = mock()
    private val orderRestClient: OrderRestClient = mock()
    private val orderUpdateStore: OrderUpdateStore = mock()
    private val clock = Clock.fixed(Instant.parse("2026-12-11T09:30:00Z"), ZoneOffset.UTC)

    private val items = listOf(ItemClickedData.Product.Simple(id = 1L))
    private val snapshot = WooPosParkedCartSnapshot(
        rows = listOf(WooPosParkedCartSnapshot.Row.Product(productId = 1L, name = "Shirt", quantity = 1))
    )
    private val createdOrder = emptyOrder().copy(id = NEW_ORDER_ID)

    private lateinit var repository: WooPosParkedCartsRepository

    @Before
    fun setUp() = runTest {
        repository = WooPosParkedCartsRepository(
            selectedSite = selectedSite,
            totalsRepository = totalsRepository,
            scanToPayRepository = scanToPayRepository,
            orderRestClient = orderRestClient,
            orderUpdateStore = orderUpdateStore,
            clock = clock,
        )
        givenCreate(Result.success(createdOrder))
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(WooResult(Unit))
    }

    @Test
    fun `when park, then one create request carries checkout-draft and every parked meta key`() = runTest {
        // WHEN
        val result = repository.park(request(), name = " Table 4 ")

        // THEN
        assertThat(result.isSuccess).isTrue()
        val metaCaptor = argumentCaptor<List<WCMetaData>>()
        verify(totalsRepository).createOrderFromCartItems(
            eq(items),
            eq(Order.Status.Custom("checkout-draft")),
            metaCaptor.capture()
        )
        assertThat(metaCaptor.firstValue).containsExactly(
            stringMeta(key = "pos_parked", value = "1"),
            stringMeta(key = "pos_parked_name", value = "Table 4"),
            stringMeta(key = "pos_parked_at", value = "2026-12-11T09:30:00Z"),
            stringMeta(
                key = "pos_parked_cart",
                value = """{"version":1,"rows":[{"type":"product","productID":1,"name":"Shirt","quantity":1}]}"""
            ),
        )
    }

    @Test
    fun `when park, then no follow-up request is made after the create`() = runTest {
        // WHEN
        repository.park(request(), name = "Table 4")

        // THEN
        verify(totalsRepository).createOrderFromCartItems(any(), any(), any())
        verifyNoMoreInteractions(totalsRepository)
        verifyNoInteractions(orderUpdateStore, orderRestClient)
    }

    @Test
    fun `given blank name, when park, then no pos_parked_name`() = runTest {
        // WHEN
        repository.park(request(), name = "  ")

        // THEN
        assertThat(sentMeta().map { it.key }).containsExactly("pos_parked", "pos_parked_at", "pos_parked_cart")
    }

    @Test
    fun `given a name that looks like JSON, when park, then every meta value is sent as a string`() = runTest {
        // WHEN
        repository.park(request(), name = "true")

        // THEN
        val sent = sentMeta()
        assertThat(sent.map { it.value }).allMatch { it is WCMetaDataValue.StringValue }
        assertThat(sent.first { it.key == "pos_parked_name" }.value).isEqualTo(WCMetaDataValue.StringValue("true"))
    }

    @Test
    fun `given create fails, when park, then failure, nothing to clean up and count unchanged`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(1L) to parkedMeta()))
        repository.loadParkedCarts()
        givenCreate(Result.failure(Exception("boom")))

        // WHEN
        val result = repository.park(request(), name = null)

        // THEN
        assertThat(result.isFailure).isTrue()
        verifyNoInteractions(orderUpdateStore)
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given held order paid, when park, then failure and no order created`() = runTest {
        // GIVEN
        givenHeldOrder(emptyOrder().copy(id = HELD_ORDER_ID, status = Order.Status.Pending, datePaid = Date()))

        // WHEN
        val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), name = null)

        // THEN
        assertThat(result.isFailure).isTrue()
        verify(totalsRepository, never()).createOrderFromCartItems(any(), any(), any())
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
    }

    @Test
    fun `given held order pending, when park succeeds, then held order deleted with trash true after the create`() =
        runTest {
            // GIVEN
            givenHeldOrder(emptyOrder().copy(id = HELD_ORDER_ID, status = Order.Status.Pending))

            // WHEN
            val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), null)

            // THEN
            assertThat(result.isSuccess).isTrue()
            inOrder(totalsRepository, orderUpdateStore) {
                verify(totalsRepository).createOrderFromCartItems(any(), any(), any())
                verify(orderUpdateStore).deleteOrder(site, HELD_ORDER_ID, trash = true)
            }
        }

    @Test
    fun `given held order pending, when create fails, then held order not deleted`() = runTest {
        // GIVEN
        givenHeldOrder(emptyOrder().copy(id = HELD_ORDER_ID, status = Order.Status.Pending))
        givenCreate(Result.failure(Exception("boom")))

        // WHEN
        val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), name = null)

        // THEN
        assertThat(result.isFailure).isTrue()
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
    }

    @Test
    fun `given held order pending and trash fails, when park, then success`() = runTest {
        // GIVEN
        givenHeldOrder(emptyOrder().copy(id = HELD_ORDER_ID, status = Order.Status.Pending))
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(WooResult(wooError()))

        // WHEN
        val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), null)

        // THEN
        assertThat(result.isSuccess).isTrue()
    }

    @Test
    fun `given held order auto-draft, when park, then not deleted`() = runTest {
        // GIVEN
        givenHeldOrder(emptyOrder().copy(id = HELD_ORDER_ID, status = Order.Status.Custom(Order.Status.AUTO_DRAFT)))

        // WHEN
        val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), null)

        // THEN
        assertThat(result.isSuccess).isTrue()
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
    }

    @Test
    fun `given held order cannot be re-read, when park, then parks and does not delete it`() = runTest {
        // GIVEN
        givenHeldOrder(null)

        // WHEN
        val result = repository.park(request(heldOrder = WooPosHeldOrder(HELD_ORDER_ID, BigDecimal.TEN)), null)

        // THEN
        assertThat(result.isSuccess).isTrue()
        verify(totalsRepository).createOrderFromCartItems(eq(items), any(), any())
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
    }

    @Test
    fun `given loaded count, when park succeeds, then count incremented`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(1L) to parkedMeta()))
        repository.loadParkedCarts()

        // WHEN
        repository.park(request(), name = null)

        // THEN
        assertThat(repository.parkedCount.value).isEqualTo(2)
    }

    @Test
    fun `given count not loaded, when park succeeds, then count stays null`() = runTest {
        // WHEN
        repository.park(request(), name = null)

        // THEN
        assertThat(repository.parkedCount.value).isNull()
    }

    @Test
    fun `given list with a non-parked checkout-draft, when load, then it is filtered out and count is 1`() = runTest {
        // GIVEN
        givenOrdersList(
            listOf(
                parkedOrder(1L) to parkedMeta(),
                parkedOrder(2L) to emptyList(),
            )
        )

        // WHEN
        val result = repository.loadParkedCarts()

        // THEN
        assertThat(result.getOrThrow().map { it.id }).containsExactly(1L)
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `when load, then returns carts newest first by parkedAt`() = runTest {
        // GIVEN
        givenOrdersList(
            listOf(
                parkedOrder(1L) to parkedMeta(parkedAt = "2026-12-10T09:30:00Z"),
                parkedOrder(2L) to parkedMeta(parkedAt = "2026-12-11T09:30:00Z"),
            )
        )

        // WHEN
        val result = repository.loadParkedCarts()

        // THEN
        assertThat(result.getOrThrow().map { it.id }).containsExactly(2L, 1L)
    }

    @Test
    fun `when load, then calls fetchOrders with status checkout-draft, createdVia pos-rest-api, count 100`() = runTest {
        // GIVEN
        givenOrdersList(emptyList())

        // WHEN
        repository.loadParkedCarts()

        // THEN
        verify(orderRestClient).fetchOrders(
            site = eq(site),
            count = eq(100),
            page = eq(1),
            orderBy = eq(OrderRestClient.OrderBy.DATE),
            sortOrder = eq(OrderRestClient.SortOrder.DESCENDING),
            statusFilter = eq("checkout-draft"),
            createdVia = eq("pos-rest-api"),
            searchQuery = anyOrNull(),
            decimalPoints = anyOrNull(),
            customer = anyOrNull(),
            include = anyOrNull(),
            after = anyOrNull(),
            before = anyOrNull(),
        )
    }

    @Test
    fun `given fetchOrders fails, when load, then failure and count unchanged`() = runTest {
        // GIVEN
        whenever(
            orderRestClient.fetchOrders(
                any(), any(), any(), any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
                anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()
            )
        ).thenReturn(WCOrderStore.FetchOrdersResponsePayload(OrderError(message = "boom"), site))

        // WHEN
        val result = repository.loadParkedCarts()

        // THEN
        assertThat(result.isFailure).isTrue()
        assertThat(repository.parkedCount.value).isNull()
    }

    @Test
    fun `given fetchSingleOrder INVALID_ID, when checkStillParked, then false`() = runTest {
        // GIVEN
        givenSingleOrderError(OrderError(type = OrderErrorType.INVALID_ID))

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isFalse()
    }

    @Test
    fun `given a direct REST 404, when checkStillParked, then false`() = runTest {
        // GIVEN
        givenSingleOrderError(
            OrderError(networkError = WPAPINetworkError(BaseNetworkError(GenericErrorType.NOT_FOUND)))
        )

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isFalse()
    }

    @Test
    fun `given a Jetpack tunnel invalid order id code, when checkStillParked, then false`() = runTest {
        // GIVEN
        givenSingleOrderError(OrderError(networkError = jetpackInvalidOrderIdError()))

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isFalse()
    }

    @Test
    fun `given fetchSingleOrder generic error, when checkStillParked, then failure`() = runTest {
        // GIVEN
        givenSingleOrderError(
            OrderError(
                type = OrderErrorType.GENERIC_ERROR,
                message = "offline",
                networkError = WPAPINetworkError(BaseNetworkError(GenericErrorType.NO_CONNECTION)),
            )
        )

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `given order status pending, when checkStillParked, then false`() = runTest {
        // GIVEN
        givenSingleOrder(parkedOrder(ORDER_ID, status = "pending") to parkedMeta())

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isFalse()
    }

    @Test
    fun `given order still parked, when checkStillParked, then true`() = runTest {
        // GIVEN
        givenSingleOrder(parkedOrder(ORDER_ID) to parkedMeta())

        // WHEN
        val result = repository.checkStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isTrue()
    }

    @Test
    fun `when delete, then deleteOrder with trash false`() = runTest {
        // WHEN
        val result = repository.delete(ORDER_ID)

        // THEN
        assertThat(result.isSuccess).isTrue()
        verify(orderUpdateStore).deleteOrder(site, ORDER_ID, trash = false)
    }

    @Test
    fun `given loaded count, when delete succeeds, then count decremented`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(1L) to parkedMeta(), parkedOrder(2L) to parkedMeta()))
        repository.loadParkedCarts()

        // WHEN
        repository.delete(1L)

        // THEN
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given a direct REST 404, when delete, then no longer parked and count decremented`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(1L) to parkedMeta(), parkedOrder(2L) to parkedMeta()))
        repository.loadParkedCarts()
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(
            WooResult(
                WooError(
                    WooErrorType.INVALID_ID,
                    GenericErrorType.NOT_FOUND,
                    "Invalid ID.",
                    apiErrorCode = INVALID_ORDER_ID_CODE,
                )
            )
        )

        // WHEN
        val result = repository.delete(1L)

        // THEN
        assertThat(result.getOrThrow()).isEqualTo(WooPosParkedCartsRepository.DeleteOutcome.NO_LONGER_PARKED)
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given a Jetpack tunnel invalid order id code, when delete, then no longer parked`() = runTest {
        // GIVEN
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(
            WooResult(
                WooError(
                    WooErrorType.GENERIC_ERROR,
                    GenericErrorType.UNKNOWN,
                    "Invalid ID.",
                    apiErrorCode = INVALID_ORDER_ID_CODE,
                )
            )
        )

        // WHEN
        val result = repository.delete(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isEqualTo(WooPosParkedCartsRepository.DeleteOutcome.NO_LONGER_PARKED)
    }

    @Test
    fun `given delete fails, when delete, then failure and count unchanged`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(1L) to parkedMeta()))
        repository.loadParkedCarts()
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(WooResult(wooError()))

        // WHEN
        val result = repository.delete(1L)

        // THEN
        assertThat(result.isFailure).isTrue()
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given the order is still parked, when deleteIfStillParked, then deleted and count decremented`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(ORDER_ID) to parkedMeta(), parkedOrder(2L) to parkedMeta()))
        repository.loadParkedCarts()
        givenSingleOrder(parkedOrder(ORDER_ID) to parkedMeta())

        // WHEN
        val result = repository.deleteIfStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isEqualTo(WooPosParkedCartsRepository.DeleteOutcome.DELETED)
        verify(orderUpdateStore).deleteOrder(site, ORDER_ID, trash = false)
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given the order is gone, when deleteIfStillParked, then no delete call and count decremented`() = runTest {
        // GIVEN
        givenOrdersList(listOf(parkedOrder(ORDER_ID) to parkedMeta(), parkedOrder(2L) to parkedMeta()))
        repository.loadParkedCarts()
        givenSingleOrderError(OrderError(type = OrderErrorType.INVALID_ID))

        // WHEN
        val result = repository.deleteIfStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isEqualTo(WooPosParkedCartsRepository.DeleteOutcome.NO_LONGER_PARKED)
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
        assertThat(repository.parkedCount.value).isEqualTo(1)
    }

    @Test
    fun `given the order is no longer a parked cart, when deleteIfStillParked, then no delete call`() = runTest {
        // GIVEN
        givenSingleOrder(parkedOrder(ORDER_ID, status = "pending") to parkedMeta())

        // WHEN
        val result = repository.deleteIfStillParked(ORDER_ID)

        // THEN
        assertThat(result.getOrThrow()).isEqualTo(WooPosParkedCartsRepository.DeleteOutcome.NO_LONGER_PARKED)
        verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
    }

    @Test
    fun `given the re-read fails, when deleteIfStillParked, then failure, no delete call and count unchanged`() =
        runTest {
            // GIVEN
            givenOrdersList(listOf(parkedOrder(ORDER_ID) to parkedMeta()))
            repository.loadParkedCarts()
            givenSingleOrderError(OrderError(type = OrderErrorType.GENERIC_ERROR, message = "offline"))

            // WHEN
            val result = repository.deleteIfStillParked(ORDER_ID)

            // THEN
            assertThat(result.isFailure).isTrue()
            verify(orderUpdateStore, never()).deleteOrder(any(), any(), any())
            assertThat(repository.parkedCount.value).isEqualTo(1)
        }

    @Test
    fun `given still parked and the delete fails, when deleteIfStillParked, then failure`() = runTest {
        // GIVEN
        givenSingleOrder(parkedOrder(ORDER_ID) to parkedMeta())
        whenever(orderUpdateStore.deleteOrder(any(), any(), any())).thenReturn(WooResult(wooError()))

        // WHEN
        val result = repository.deleteIfStillParked(ORDER_ID)

        // THEN
        assertThat(result.isFailure).isTrue()
    }

    private fun request(heldOrder: WooPosHeldOrder? = null) = WooPosParkCartRequest(
        items = items,
        snapshot = snapshot,
        itemCount = 1,
        heldOrder = heldOrder,
        isCartEmpty = false,
        canPark = true,
    )

    private suspend fun givenCreate(result: Result<Order>) {
        whenever(totalsRepository.createOrderFromCartItems(any(), any(), any())).thenReturn(result)
    }

    private suspend fun sentMeta(): List<WCMetaData> {
        val metaCaptor = argumentCaptor<List<WCMetaData>>()
        verify(totalsRepository).createOrderFromCartItems(any(), any(), metaCaptor.capture())
        return metaCaptor.firstValue
    }

    private suspend fun givenHeldOrder(order: Order?) {
        whenever(scanToPayRepository.fetchOrderSnapshot(HELD_ORDER_ID)).thenReturn(order)
    }

    private suspend fun givenOrdersList(orders: List<Pair<OrderEntity, List<WCMetaData>>>) {
        whenever(
            orderRestClient.fetchOrders(
                any(), any(), any(), any(), any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull(),
                anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull()
            )
        ).thenReturn(WCOrderStore.FetchOrdersResponsePayload(site = site, ordersWithMeta = orders))
    }

    private suspend fun givenSingleOrder(orderWithMeta: Pair<OrderEntity, List<WCMetaData>>) {
        whenever(orderRestClient.fetchSingleOrder(eq(site), eq(ORDER_ID), anyOrNull()))
            .thenReturn(WCOrderStore.RemoteOrderPayload.Fetching(orderWithMeta, site))
    }

    private suspend fun givenSingleOrderError(error: OrderError) {
        whenever(orderRestClient.fetchSingleOrder(eq(site), eq(ORDER_ID), anyOrNull()))
            .thenReturn(
                WCOrderStore.RemoteOrderPayload.Fetching(
                    error,
                    OrderEntity(orderId = ORDER_ID, localSiteId = LocalId(1)) to emptyList(),
                    site
                )
            )
    }

    private fun parkedOrder(id: Long, status: String = "checkout-draft") = OrderEntity(
        localSiteId = LocalId(1),
        orderId = id,
        status = status,
        dateCreated = "2026-12-01T08:00:00Z",
    )

    private fun parkedMeta(parkedAt: String = "2026-12-11T09:30:00Z") = listOf(
        WCMetaData(id = 1L, key = "pos_parked", value = "1"),
        WCMetaData(id = 2L, key = "pos_parked_at", value = parkedAt),
    )

    private fun stringMeta(key: String, value: String) =
        WCMetaData(id = 0L, key = key, value = WCMetaDataValue.StringValue(value))

    private fun jetpackInvalidOrderIdError() = WPAPINetworkError(
        BaseNetworkError(GenericErrorType.UNKNOWN),
        errorCode = INVALID_ORDER_ID_CODE,
    )

    private fun wooError() = WooError(WooErrorType.API_ERROR, GenericErrorType.NETWORK_ERROR, "boom")

    private fun emptyOrder() = Order.getEmptyOrder(Date(), Date())

    private companion object {
        const val INVALID_ORDER_ID_CODE = "woocommerce_rest_shop_order_invalid_id"
        const val NEW_ORDER_ID = 42L
        const val HELD_ORDER_ID = 7L
        const val ORDER_ID = 99L
    }
}
