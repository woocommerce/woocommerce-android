package org.wordpress.android.fluxc.network.rest.wpcom.wc.order

import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.annotations.action.Action
import org.wordpress.android.fluxc.generated.endpoint.WOOCOMMERCE
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCOrderListDescriptor
import org.wordpress.android.fluxc.model.WCOrderStatusModel
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.WCMetaDataValue
import org.wordpress.android.fluxc.model.order.OrderAddress
import org.wordpress.android.fluxc.model.order.UpdateOrderRequest
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooNetwork
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.OrderDtoMapper.Companion.toDto
import org.wordpress.android.fluxc.persistence.entity.OrderEntity
import org.wordpress.android.fluxc.store.WCOrderStore.FetchOrderListResponsePayload
import org.wordpress.android.fluxc.store.WCOrderStore.OrderErrorType
import org.wordpress.android.fluxc.tools.CoroutineEngine
import org.wordpress.android.fluxc.utils.initCoroutineEngine

@OptIn(ExperimentalCoroutinesApi::class)
class OrderRestClientTest {
    private val wooNetwork: WooNetwork = mock()
    private val dispatcher: Dispatcher = mock()
    private val orderDtoMapper: OrderDtoMapper = mock()
    private val coroutineEngine: CoroutineEngine = initCoroutineEngine()
    private val testSite = SiteModel()

    private lateinit var orderRestClient: OrderRestClient

    @Before
    fun setUp() {
        testSite.id = 6
        orderRestClient = OrderRestClient(
            dispatcher = dispatcher,
            orderDtoMapper = orderDtoMapper,
            wooNetwork = wooNetwork,
            coroutineEngine = coroutineEngine
        )
    }

    @Test
    fun `when createdViaFilter is provided, then created_via parameter is sent to API`() = runTest {
        // Given
        val expectedCreatedVia = "pos-rest-api"
        val expectedParams = mapOf(
            "per_page" to "60",
            "offset" to "0",
            "orderby" to "date",
            "order" to "desc",
            "_fields" to "id,date_created_gmt,date_modified_gmt",
            "created_via" to expectedCreatedVia
        )
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderSummaryApiResponse>(), emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Array<OrderSummaryApiResponse>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        val listDescriptor = WCOrderListDescriptor(
            site = testSite,
            createdViaFilter = expectedCreatedVia
        )

        // When
        orderRestClient.fetchOrderListSummaries(listDescriptor, 0)

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderSummaryApiResponse>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )

        assertThat(paramsCaptor.firstValue).containsExactlyInAnyOrderEntriesOf(expectedParams)
    }

    @Test
    fun `when createdViaFilter is null, then created_via parameter is not sent to API`() = runTest {
        // Given
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderSummaryApiResponse>(), emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Array<OrderSummaryApiResponse>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        val listDescriptor = WCOrderListDescriptor(
            site = testSite,
            createdViaFilter = null
        )

        // When
        orderRestClient.fetchOrderListSummaries(listDescriptor, 0)

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderSummaryApiResponse>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )

        assertThat(paramsCaptor.firstValue).doesNotContainKey("created_via")
    }

    @Test
    fun `when createdViaFilter is blank, then created_via parameter is not sent to API`() = runTest {
        // Given
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderSummaryApiResponse>(), emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Array<OrderSummaryApiResponse>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        val listDescriptor = WCOrderListDescriptor(
            site = testSite,
            createdViaFilter = ""
        )

        // When
        orderRestClient.fetchOrderListSummaries(listDescriptor, 0)

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderSummaryApiResponse>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )

        assertThat(paramsCaptor.firstValue).doesNotContainKey("created_via")
    }

    @Test
    fun `when createdViaFilter is provided for first page fetch, then created_via parameter is sent to API`() = runTest {
        // Given
        val expectedCreatedVia = "pos-rest-api"
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderDto>(), emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Array<OrderDto>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        val listDescriptor = WCOrderListDescriptor(
            site = testSite,
            createdViaFilter = expectedCreatedVia
        )

        // When
        orderRestClient.fetchOrdersListFirstPage(listDescriptor, pageSize = 25)

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderDto>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )

        assertThat(paramsCaptor.firstValue["created_via"]).isEqualTo(expectedCreatedVia)
        assertThat(paramsCaptor.firstValue["per_page"]).isEqualTo("25")
    }

    @Test
    fun `when createdVia is provided, then created_via parameter is sent to API in fetchOrders`() = runTest {
        // Given
        val expectedCreatedVia = "pos-rest-api"
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderDto>(),emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = eq(testSite),
                path = eq(WOOCOMMERCE.orders.pathV3),
                clazz = eq(Array<OrderDto>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        // When
        orderRestClient.fetchOrders(
            site = testSite,
            count = 60,
            page = 1,
            orderBy = OrderRestClient.OrderBy.DATE,
            sortOrder = OrderRestClient.SortOrder.DESCENDING,
            statusFilter = null,
            createdVia = expectedCreatedVia
        )

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderDto>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )
        assertThat(paramsCaptor.firstValue["created_via"]).isEqualTo(expectedCreatedVia)
    }

    @Test
    fun `when fetchOrders is called, then additional_checkout_fields is requested in _fields`() = runTest {
        // Given
        val mockResponse = WPAPIResponse.Success(arrayOf<OrderDto>(), emptyList())

        whenever(
            wooNetwork.executeGetGsonRequest(
                site = eq(testSite),
                path = eq(WOOCOMMERCE.orders.pathV3),
                clazz = eq(Array<OrderDto>::class.java),
                params = any(),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull()
            )
        ).thenReturn(mockResponse)

        // When
        orderRestClient.fetchOrders(
            site = testSite,
            count = 60,
            page = 1,
            orderBy = OrderRestClient.OrderBy.DATE,
            sortOrder = OrderRestClient.SortOrder.DESCENDING,
            statusFilter = null
        )

        // Then
        val paramsCaptor = argumentCaptor<Map<String, String>>()
        verify(wooNetwork).executeGetGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.pathV3),
            clazz = eq(Array<OrderDto>::class.java),
            params = paramsCaptor.capture(),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            requestTimeout = any(),
            retries = any(),
            readableBodyCheck = anyOrNull()
        )
        assertThat(paramsCaptor.firstValue["_fields"]?.split(",")).contains("additional_checkout_fields")
    }

    @Test
    fun `when updateOrderBillingEmail is called, then only billing email is sent in request body`() = runTest {
        // Given
        val orderId = 123L
        val email = "test@example.com"
        val expectedPath = WOOCOMMERCE.orders.id(orderId).pathV3
        val expectedBody = mapOf(
            "billing" to mapOf(
                "email" to email
            )
        )
        val mockResponse = WPAPIResponse.Success(Unit, emptyList())

        whenever(
            wooNetwork.executePutGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Unit::class.java),
                body = any(),
                params = any()
            )
        ).thenReturn(mockResponse)

        // When
        orderRestClient.updateOrderBillingEmail(testSite, orderId, email)

        // Then
        val bodyCaptor = argumentCaptor<Map<String, Any>>()
        verify(wooNetwork).executePutGsonRequest(
            site = eq(testSite),
            path = eq(expectedPath),
            clazz = eq(Unit::class.java),
            body = bodyCaptor.capture(),
            params = any()
        )

        assertThat(bodyCaptor.firstValue).isEqualTo(expectedBody)
    }

    @Test
    fun `when sendOrderPOSSpecificReceipt is called with templateId, then template_id is included in request body`() = runTest {
        // Given
        val orderId = 123L
        val email = "test@example.com"
        val templateId = "customer_pos_completed_order"
        val expectedPath = WOOCOMMERCE.orders.id(orderId).actions.send_email.pathV3
        val expectedBody = mapOf(
            "email" to email,
            "force_email_update" to true,
            "template_id" to templateId
        )
        val mockResponse = WPAPIResponse.Success(Unit, emptyList())

        whenever(
            wooNetwork.executePostGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Unit::class.java),
                body = any()
            )
        ).thenReturn(mockResponse)

        // When
        orderRestClient.sendOrderPOSSpecificReceipt(
            testSite, orderId, email, forceEmailUpdate = true, templateId = templateId
        )

        // Then
        val bodyCaptor = argumentCaptor<Map<String, Any>>()
        verify(wooNetwork).executePostGsonRequest(
            site = eq(testSite),
            path = eq(expectedPath),
            clazz = eq(Unit::class.java),
            body = bodyCaptor.capture()
        )

        assertThat(bodyCaptor.firstValue).isEqualTo(expectedBody)
    }

    @Test
    fun `when sendOrderPOSSpecificReceipt is called without templateId, then template_id is not in request body`() = runTest {
        // Given
        val orderId = 123L
        val email = "test@example.com"
        val expectedPath = WOOCOMMERCE.orders.id(orderId).actions.send_email.pathV3
        val expectedBody = mapOf(
            "email" to email,
            "force_email_update" to true
        )
        val mockResponse = WPAPIResponse.Success(Unit, emptyList())

        whenever(
            wooNetwork.executePostGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(Unit::class.java),
                body = any()
            )
        ).thenReturn(mockResponse)

        // When
        orderRestClient.sendOrderPOSSpecificReceipt(testSite, orderId, email, forceEmailUpdate = true, templateId = null)

        // Then
        val bodyCaptor = argumentCaptor<Map<String, Any>>()
        verify(wooNetwork).executePostGsonRequest(
            site = eq(testSite),
            path = eq(expectedPath),
            clazz = eq(Unit::class.java),
            body = bodyCaptor.capture()
        )

        assertThat(bodyCaptor.firstValue).isEqualTo(expectedBody)
        assertThat(bodyCaptor.firstValue).doesNotContainKey("template_id")
    }

    @Test
    fun `given the proxy returns no_response_body with raw_body, when fetching summaries fails, then error is PARSE_ERROR`() =
        runTest {
            // Given
            val errorData = mock<JSONObject> {
                on { has("raw_body") } doReturn true
            }
            val error = WPAPINetworkError(
                baseError = BaseRequest.BaseNetworkError(BaseRequest.GenericErrorType.UNKNOWN),
                errorCode = "no_response_body",
                errorData = errorData
            )
            whenever(
                wooNetwork.executeGetGsonRequest(
                    site = any(),
                    path = any(),
                    clazz = eq(Array<OrderSummaryApiResponse>::class.java),
                    params = any(),
                    enableCaching = any(),
                    cacheTimeToLive = any(),
                    forced = any(),
                    requestTimeout = any(),
                    retries = any(),
                    readableBodyCheck = anyOrNull()
                )
            ).thenReturn(WPAPIResponse.Error(error))

            // When
            orderRestClient.fetchOrderListSummaries(WCOrderListDescriptor(site = testSite), 0)

            // Then
            val actionCaptor = argumentCaptor<Action<FetchOrderListResponsePayload>>()
            verify(dispatcher).dispatch(actionCaptor.capture())
            assertThat(actionCaptor.firstValue.payload.error?.type).isEqualTo(OrderErrorType.PARSE_ERROR)
        }

    @Test
    fun `given proxy returns no_response_body without raw_body, when fetching fails, then error is GENERIC and not reported`() =
        runTest {
            // Given
            val errorData = mock<JSONObject> {
                on { has("raw_body") } doReturn false
            }
            val error = WPAPINetworkError(
                baseError = BaseRequest.BaseNetworkError(BaseRequest.GenericErrorType.UNKNOWN),
                errorCode = "no_response_body",
                errorData = errorData
            )
            whenever(
                wooNetwork.executeGetGsonRequest(
                    site = any(),
                    path = any(),
                    clazz = eq(Array<OrderSummaryApiResponse>::class.java),
                    params = any(),
                    enableCaching = any(),
                    cacheTimeToLive = any(),
                    forced = any(),
                    requestTimeout = any(),
                    retries = any(),
                    readableBodyCheck = anyOrNull()
                )
            ).thenReturn(WPAPIResponse.Error(error))

            // When
            orderRestClient.fetchOrderListSummaries(WCOrderListDescriptor(site = testSite), 0)

            // Then
            val actionCaptor = argumentCaptor<Action<FetchOrderListResponsePayload>>()
            verify(dispatcher).dispatch(actionCaptor.capture())
            assertThat(actionCaptor.firstValue.payload.error?.type).isEqualTo(OrderErrorType.GENERIC_ERROR)
        }

    @Test
    fun `given an order currency, when updateOrder is called, then currency is sent as a query parameter`() = runTest {
        // Given
        val orderId = 123L
        stubUpdateOrderResponse()

        // When
        orderRestClient.updateOrder(testSite, orderId, UpdateOrderRequest(), orderCurrency = "EUR")

        // Then
        verify(wooNetwork).executePutGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.id(orderId).pathV3),
            clazz = eq(OrderDto::class.java),
            body = any(),
            params = eq(mapOf("currency" to "EUR"))
        )
    }

    @Test
    fun `given no order currency, when updateOrder is called, then no query parameter is sent`() = runTest {
        // Given
        val orderId = 123L
        stubUpdateOrderResponse()

        // When
        orderRestClient.updateOrder(testSite, orderId, UpdateOrderRequest())

        // Then
        verify(wooNetwork).executePutGsonRequest(
            site = eq(testSite),
            path = eq(WOOCOMMERCE.orders.id(orderId).pathV3),
            clazz = eq(OrderDto::class.java),
            body = any(),
            params = eq(emptyMap())
        )
    }

    @Test
    fun `given request meta data, when createOrder is called, then meta is sent with the attribution source type`() =
        runTest {
            // Given
            stubCreateOrderResponse()
            val request = UpdateOrderRequest(
                status = WCOrderStatusModel(statusKey = "checkout-draft"),
                createdVia = "pos-rest-api",
                metaData = listOf(
                    WCMetaData(id = 0L, key = "pos_parked", value = WCMetaDataValue.StringValue("1")),
                    WCMetaData(
                        id = 0L,
                        key = "pos_parked_cart",
                        value = WCMetaDataValue.StringValue("{\"version\":1}")
                    ),
                ),
            )

            // When
            orderRestClient.createOrder(testSite, request, attributionSourceType = "mobile_app")

            // Then
            val bodyCaptor = argumentCaptor<Map<String, Any>>()
            verify(wooNetwork).executePostGsonRequest(
                site = eq(testSite),
                path = eq(WOOCOMMERCE.orders.pathV3),
                clazz = eq(OrderDto::class.java),
                body = bodyCaptor.capture()
            )
            val body = bodyCaptor.firstValue
            assertThat(body["status"]).isEqualTo("checkout-draft")
            assertThat(body["created_via"]).isEqualTo("pos-rest-api")
            assertThat(Gson().toJson(body["meta_data"])).isEqualTo(
                "[" +
                    "{\"key\":\"_wc_order_attribution_source_type\",\"value\":\"mobile_app\"}," +
                    "{\"key\":\"pos_parked\",\"value\":\"1\"}," +
                    "{\"key\":\"pos_parked_cart\",\"value\":\"{\\\"version\\\":1}\"}" +
                    "]"
            )
        }

    @Test
    fun `given no request meta data, when createOrder is called, then only the attribution source type is sent`() =
        runTest {
            // Given
            stubCreateOrderResponse()

            // When
            orderRestClient.createOrder(testSite, UpdateOrderRequest(), attributionSourceType = "mobile_app")

            // Then
            val bodyCaptor = argumentCaptor<Map<String, Any>>()
            verify(wooNetwork).executePostGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(OrderDto::class.java),
                body = bodyCaptor.capture()
            )
            assertThat(Gson().toJson(bodyCaptor.firstValue["meta_data"]))
                .isEqualTo("[{\"key\":\"_wc_order_attribution_source_type\",\"value\":\"mobile_app\"}]")
        }

    /* HELPER */

    private suspend fun stubCreateOrderResponse() {
        val orderDto = OrderDto()
        whenever(
            wooNetwork.executePostGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(OrderDto::class.java),
                body = any()
            )
        ).thenReturn(WPAPIResponse.Success(orderDto, emptyList()))
        whenever(orderDtoMapper.toDatabaseEntity(eq(orderDto), any())).thenReturn(
            OrderEntity(localSiteId = testSite.localId(), orderId = 123L) to emptyList()
        )
    }

    private suspend fun stubUpdateOrderResponse() {
        val orderDto = OrderDto()
        whenever(
            wooNetwork.executePutGsonRequest(
                site = any(),
                path = any(),
                clazz = eq(OrderDto::class.java),
                body = any(),
                params = any()
            )
        ).thenReturn(WPAPIResponse.Success(orderDto, emptyList()))
        whenever(orderDtoMapper.toDatabaseEntity(eq(orderDto), any())).thenReturn(
            OrderEntity(localSiteId = testSite.localId(), orderId = 123L) to emptyList()
        )
    }

    @Test
    fun `given no customer ID, when addresses are updated, then the customer is not sent`() = runTest {
        stubUpdateOrderResponse()
        val order = OrderEntity(localSiteId = testSite.localId(), orderId = 123L)

        orderRestClient.updateShippingAddress(order, testSite, OrderDto.Shipping())
        orderRestClient.updateBillingAddress(order, testSite, OrderDto.Billing())
        orderRestClient.updateBothOrderAddresses(order, testSite, OrderDto.Shipping(), OrderDto.Billing())

        assertThat(captureUpdateBodies(3)).allSatisfy { assertThat(it).doesNotContainKey("customer_id") }
    }

    @Test
    fun `given customer ID 0, when addresses are updated, then it is sent to remove the account`() = runTest {
        stubUpdateOrderResponse()
        val order = OrderEntity(localSiteId = testSite.localId(), orderId = 123L)

        orderRestClient.updateShippingAddress(order, testSite, OrderDto.Shipping(), customerId = 0L)
        orderRestClient.updateBillingAddress(order, testSite, OrderDto.Billing(), customerId = 0L)
        orderRestClient.updateBothOrderAddresses(order, testSite, OrderDto.Shipping(), OrderDto.Billing(), 0L)

        assertThat(captureUpdateBodies(3)).allSatisfy { assertThat(it).containsEntry("customer_id", 0L) }
    }

    @Test
    fun `given addresses without a phone, when they are sent, then the phone in the store is cleared`() {
        val shipping = OrderAddress.Shipping("", "", "", "", "", "", "", "", "", "")
        val billing = OrderAddress.Billing("", "", "", "", "", "", "", "", "", "", "")

        assertThat(Gson().toJsonTree(shipping.toDto()).asJsonObject["phone"].asString).isEmpty()
        assertThat(Gson().toJsonTree(billing.toDto()).asJsonObject["phone"].asString).isEmpty()
    }

    private suspend fun captureUpdateBodies(count: Int): List<Map<String, Any>> {
        val bodyCaptor = argumentCaptor<Map<String, Any>>()
        verify(wooNetwork, times(count)).executePutGsonRequest(
            site = any(),
            path = any(),
            clazz = eq(OrderDto::class.java),
            body = bodyCaptor.capture(),
            params = any()
        )
        return bodyCaptor.allValues
    }
}
