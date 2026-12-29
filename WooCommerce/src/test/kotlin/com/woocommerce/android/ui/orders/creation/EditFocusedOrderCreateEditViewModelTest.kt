package com.woocommerce.android.ui.orders.creation

import com.woocommerce.android.R
import com.woocommerce.android.WooException
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_DEVICE_TYPE_COMPACT
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_DEVICE_TYPE_REGULAR
import com.woocommerce.android.analytics.AnalyticsTracker.Companion.VALUE_FLOW_EDITING
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Order
import com.woocommerce.android.ui.orders.CurrencyMatchResult
import com.woocommerce.android.ui.orders.creation.CreateUpdateOrder.OrderUpdateStatus.Failed
import com.woocommerce.android.ui.orders.creation.CreateUpdateOrder.OrderUpdateStatus.Succeeded
import com.woocommerce.android.ui.orders.creation.GoogleBarcodeFormatMapper.BarcodeFormat
import com.woocommerce.android.ui.orders.creation.OrderCreateEditViewModel.Mode
import com.woocommerce.android.ui.orders.creation.OrderCreateEditViewModel.Mode.Edit
import com.woocommerce.android.ui.orders.creation.coupon.edit.OrderCreateCouponDetailsViewModel
import com.woocommerce.android.ui.orders.creation.navigation.OrderCreateEditNavigationTarget
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting
import com.woocommerce.android.ui.orders.creation.views.ProductAmountEvent
import com.woocommerce.android.ui.products.ProductType
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.junit.MockitoJUnitRunner
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import java.math.BigDecimal
import java.util.Date

@ExperimentalCoroutinesApi
// Remove Silent runner when feature is completed
@RunWith(MockitoJUnitRunner.Silent::class)
class EditFocusedOrderCreateEditViewModelTest : UnifiedOrderEditViewModelTest() {
    override val mode: Mode = Edit(defaultOrderValue.id)
    override val sku: String = "123"
    override val barcodeFormat: BarcodeFormat = BarcodeFormat.FormatUPCA
    override val tracksFlow: String = VALUE_FLOW_EDITING
    override val orderCurrency: String = "EUR"

    override fun initMocksForAnalyticsWithOrder(order: Order) {
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        orderDetailRepository = mock {
            on { getOrderById(order.id) }.doReturn(order)
        }
    }

    @Test
    fun `should load order from repository`() = testBlocking {
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(defaultOrderValue)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(defaultOrderValue))
        }

        createSut()

        var orderDraft: Order? = null

        sut.orderDraft.observeForever { new ->
            orderDraft = new
        }

        assertThat(orderDraft).isEqualTo(defaultOrderValue)
    }

    @Test
    fun `when hitting the back button, then close the screen`() {
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(defaultOrderValue)
        }
        createSut()
        var lastReceivedEvent: Event? = null
        sut.event.observeForever {
            lastReceivedEvent = it
        }

        sut.onBackButtonClicked()

        assertThat(lastReceivedEvent).isEqualTo(Exit)
    }

    @Test
    fun `when confirming order edit, then dismiss the screen`() {
        var lastReceivedEvent: Event? = null
        sut.event.observeForever {
            lastReceivedEvent = it
        }

        sut.onCreateOrderClicked(defaultOrderValue)

        assertThat(lastReceivedEvent).isEqualTo(Exit)
    }

    @Test
    fun `when isEditable is true on the edit flow the order is editable`() {
        val order = defaultOrderValue.copy(isEditable = true)
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        assertThat(lastReceivedState?.isEditable).isEqualTo(true)
    }

    @Test
    fun `when isEditable is false on the edit flow the order is NOT editable`() {
        val order = defaultOrderValue.copy(isEditable = false)
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        assertThat(lastReceivedState?.isEditable).isEqualTo(false)
    }

    @Test
    fun `given edit mode, when the store rejects a product, then show sync failure without removing items`() =
        testBlocking {
            initMocksForAnalyticsWithOrder(defaultOrderValue)
            createUpdateOrderUseCase = mock {
                on { invoke(any(), any()) } doReturn flowOf(
                    Failed(
                        WooException(WooError(WooErrorType.INVALID_PRODUCT_ID, BaseRequest.GenericErrorType.UNKNOWN))
                    )
                )
            }
            createSut()
            var viewState: OrderCreateEditViewModel.ViewState? = null
            sut.viewStateData.observeForever { _, new -> viewState = new }

            assertThat(viewState?.showOrderUpdateSnackbar).isTrue
            verify(getDeletedOrderItems, never()).invoke(any())
        }

    @Test
    fun `when done button tapped, then don't send the track event`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()

        sut.onCreateOrderClicked(defaultOrderValue)

        verify(tracker, never()).track(
            AnalyticsEvent.ORDER_CREATE_BUTTON_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_STATUS to defaultOrderValue.status,
                AnalyticsTracker.KEY_PRODUCT_COUNT to sut.products.value?.count(),
                AnalyticsTracker.KEY_HAS_CUSTOMER_DETAILS to defaultOrderValue.billingAddress.hasInfo(),
                AnalyticsTracker.KEY_HAS_FEES to defaultOrderValue.feesLines.isNotEmpty(),
                AnalyticsTracker.KEY_HAS_SHIPPING_METHOD to defaultOrderValue.shippingLines.isNotEmpty()
            )
        )
    }

    @Test
    fun `given phone, when done button tapped, then track event with correct properties`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()

        sut.onCreateOrderClicked(defaultOrderValue)

        verify(tracker, never()).track(
            AnalyticsEvent.ORDER_CREATE_BUTTON_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_HORIZONTAL_SIZE_CLASS to VALUE_DEVICE_TYPE_COMPACT,
                AnalyticsTracker.KEY_STATUS to defaultOrderValue.status,
                AnalyticsTracker.KEY_PRODUCT_COUNT to sut.products.value?.count(),
                AnalyticsTracker.KEY_HAS_CUSTOMER_DETAILS to defaultOrderValue.billingAddress.hasInfo(),
                AnalyticsTracker.KEY_HAS_FEES to defaultOrderValue.feesLines.isNotEmpty(),
                AnalyticsTracker.KEY_HAS_SHIPPING_METHOD to defaultOrderValue.shippingLines.isNotEmpty()
            )
        )
    }

    @Test
    fun `given tablet, when done button tapped, then track event with correct properties`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()

        sut.onCreateOrderClicked(defaultOrderValue)

        verify(tracker, never()).track(
            AnalyticsEvent.ORDER_CREATE_BUTTON_TAPPED,
            mapOf(
                AnalyticsTracker.KEY_HORIZONTAL_SIZE_CLASS to VALUE_DEVICE_TYPE_REGULAR,
                AnalyticsTracker.KEY_STATUS to defaultOrderValue.status,
                AnalyticsTracker.KEY_PRODUCT_COUNT to sut.products.value?.count(),
                AnalyticsTracker.KEY_HAS_CUSTOMER_DETAILS to defaultOrderValue.billingAddress.hasInfo(),
                AnalyticsTracker.KEY_HAS_FEES to defaultOrderValue.feesLines.isNotEmpty(),
                AnalyticsTracker.KEY_HAS_SHIPPING_METHOD to defaultOrderValue.shippingLines.isNotEmpty()
            )
        )
    }

    @Test
    fun `when new non-empty coupon added, then should update coupon lines in order draft`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        var latestOrderDraft: Order? = null
        sut.orderDraft.observeForever {
            latestOrderDraft = it
        }

        sut.addCoupon("new_code")

        latestOrderDraft!!.couponLines.filter { it.code == "new_code" }.apply {
            assertTrue(isNotEmpty())
            assertEquals(1, size)
        }
    }

    @Test
    fun `given order with non-empty coupon, when coupon removed, then should remove coupon from order`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        var latestOrderDraft: Order? = null
        sut.orderDraft.observeForever {
            latestOrderDraft = it
        }

        sut.addCoupon("new_code")
        latestOrderDraft!!.couponLines.filter { it.code == "new_code" }.apply {
            assertTrue(isNotEmpty())
            assertEquals(1, size)
        }

        // when
        val couponRemoveResult = OrderCreateCouponDetailsViewModel.CouponEditResult.RemoveCoupon("new_code")
        sut.onCouponEditResult(couponRemoveResult)

        // then
        latestOrderDraft.couponLines.apply { assertTrue(isEmpty()) }
    }

    @Test
    fun `given order with multiple coupons, when one coupon removed, then the other one should remain in the order`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        var latestOrderDraft: Order? = null
        sut.orderDraft.observeForever {
            latestOrderDraft = it
        }
        sut.addCoupon("new_code")
        sut.addCoupon("new_code2")

        // when
        sut.onCouponEditResult(OrderCreateCouponDetailsViewModel.CouponEditResult.RemoveCoupon("new_code"))

        // then
        latestOrderDraft!!.couponLines.apply {
            assertTrue(any { it.code == "new_code2" })
        }
    }

    @Test
    fun `given no coupon added to order when add new coupon clicked, then should redirect to coupon form`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        var latestEvent: Event? = null
        sut.event.observeForever {
            latestEvent = it
        }

        sut.onCouponButtonClicked()

        assertEquals(OrderCreateEditNavigationTarget.EditCoupon(sut.mode, null), latestEvent)
    }

    @Test
    fun `given coupon line present in order, when coupon button clicked, then should redirect to coupon list screen`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        var latestEvent: Event? = null
        sut.event.observeForever {
            latestEvent = it
        }
        var orderDraft: Order? = null
        sut.orderDraft.observeForever {
            orderDraft = it
        }
        sut.addCoupon("new_code")

        // when
        sut.onCouponButtonClicked()

        // then
        assertEquals(OrderCreateEditNavigationTarget.CouponList(sut.mode, orderDraft!!.couponLines), latestEvent)
    }

    @Test
    fun `given no items in order, then add coupon button should be hidden`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()
        assertFalse(sut.viewStateData.liveData.value!!.isCouponButtonEnabled)
    }

    @Test
    fun `given editable order and containing at least one item, then add coupon button should be enabled`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(
                Order.Item(
                    1L,
                    1L,
                    "name",
                    BigDecimal(1),
                    "",
                    1f,
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    1L,
                    listOf()
                )
            )
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }

        assertTrue(lastReceivedState!!.isCouponButtonEnabled)
    }

    @Test
    fun `given coupon applied to order, then should disable adding discount to a product`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(
                Order.Item(
                    1L,
                    1L,
                    "name",
                    BigDecimal(1),
                    "",
                    1f,
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    1L,
                    listOf()
                )
            ),
            couponLines = listOf(Order.CouponLine("code", 1L, ""))
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var orderDraft: Order? = null
        sut.orderDraft.observeForever {
            orderDraft = it
        }
        assertTrue(orderDraft!!.couponLines.isNotEmpty())
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        // then
        assertFalse(lastReceivedState!!.areDiscountButtonsEnabled)
    }

    @Test
    fun `given a coupon applied to order, then should allow adding another one`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(
                Order.Item(
                    1L,
                    1L,
                    "name",
                    BigDecimal(1),
                    "",
                    1f,
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    1L,
                    listOf()
                )
            ),
            couponLines = listOf(Order.CouponLine("code", 1L, ""))
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var orderDraft: Order? = null
        sut.orderDraft.observeForever {
            orderDraft = it
        }
        assertTrue(orderDraft!!.couponLines.isNotEmpty())
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        // then
        assertTrue(lastReceivedState!!.isCouponButtonEnabled)
    }

    @Test
    fun `given no coupons applied to order, then should enable adding discount to a product`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(
                Order.Item(
                    1L,
                    1L,
                    "name",
                    BigDecimal(1),
                    "",
                    1f,
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    1L,
                    listOf()
                )
            ),
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var orderDraft: Order? = null
        sut.orderDraft.observeForever {
            orderDraft = it
        }
        assertTrue(orderDraft!!.couponLines.isEmpty())
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        // then
        assertTrue(lastReceivedState!!.areDiscountButtonsEnabled)
    }

    @Test
    fun `given discount applied to at least one item, then should disable adding coupon to the order`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val item = Order.Item(
            itemId = 1L,
            productId = 1L,
            name = "name",
            price = BigDecimal(1),
            sku = "",
            quantity = 1f,
            subtotal = BigDecimal(10),
            subtotalTax = BigDecimal(1),
            totalTax = BigDecimal(5),
            total = BigDecimal(1),
            variationId = 1L,
            attributesList = listOf()
        )
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(item),
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        // then
        assertTrue(item.discount > BigDecimal.ZERO)
        assertFalse(lastReceivedState!!.isCouponButtonEnabled)
    }

    @Test
    fun `given no discounts applied to order items, then should disable adding coupon to the order`() {
        // given
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val item = Order.Item(
            itemId = 1L,
            productId = 1L,
            name = "name",
            price = BigDecimal(1),
            sku = "",
            quantity = 1f,
            subtotal = BigDecimal(10),
            subtotalTax = BigDecimal(1),
            totalTax = BigDecimal(1),
            total = BigDecimal(10),
            variationId = 1L,
            attributesList = listOf()
        )
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(item),
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }
        // then
        assertTrue(item.discount == BigDecimal.ZERO)
        assertTrue(lastReceivedState!!.isCouponButtonEnabled)
    }

    @Test
    fun `given order is editable, when screen loaded, then listed coupons are enabled`() = testBlocking {
        val order = defaultOrderValue.copy(
            isEditable = true,
            datePaid = null,
            couponLines = listOf(Order.CouponLine("Dummy coupon 1"))
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }

        createSut()
        sut.couponLinesLiveData.observeForever {
        }

        assertThat(sut.couponLinesLiveData.value!!.isEnabled).isTrue()
    }

    @Test
    fun `given order is not editable, when screen loaded, then listed coupons are disabled`() = testBlocking {
        val order = defaultOrderValue.copy(
            isEditable = false,
            couponLines = listOf(Order.CouponLine("Dummy coupon 1"))
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }

        createSut()
        sut.couponLinesLiveData.observeForever {
        }

        assertThat(sut.couponLinesLiveData.value!!.isEnabled).isFalse()
    }

    @Test
    fun `given editable order and order paid, then set tax rate button should be disabled`() {
        testBlocking {
            initMocksForAnalyticsWithOrder(defaultOrderValue)
            val order = defaultOrderValue.copy(
                datePaid = Date()
            )
            whenever(orderCreateEditRepository.fetchTaxBasedOnSetting()).thenReturn(TaxBasedOnSetting.BillingAddress)

            orderDetailRepository.stub {
                on { getOrderById(defaultOrderValue.id) }.doReturn(order)
            }
            createUpdateOrderUseCase = mock {
                on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
            }

            createSut()

            assertFalse(sut.viewStateData.liveData.value!!.taxRateSelectorButtonState.isShown)
        }
    }

    @Test
    fun `given editable order and order not paid, then set tax rate button should be enabled`() {
        testBlocking {
            initMocksForAnalyticsWithOrder(defaultOrderValue)
            val order = defaultOrderValue.copy(
                datePaid = null
            )
            whenever(orderCreateEditRepository.fetchTaxBasedOnSetting()).thenReturn(TaxBasedOnSetting.BillingAddress)

            whenever(resourceProvider.getString(any())).thenReturn("label")

            orderDetailRepository.stub {
                on { getOrderById(defaultOrderValue.id) }.doReturn(order)
            }
            createUpdateOrderUseCase = mock {
                on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
            }

            createSut()

            assertTrue(sut.viewStateData.liveData.value!!.taxRateSelectorButtonState.isShown)
        }
    }

    @Test
    fun `given not editable order and containing at least one item, then add coupon button should be disabled`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val order = defaultOrderValue.copy(
            isEditable = false,
            items = listOf(
                Order.Item(
                    1L,
                    1L,
                    "name",
                    BigDecimal(1),
                    "",
                    1f,
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    BigDecimal(1),
                    1L,
                    listOf()
                )
            )
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever {
            lastReceivedState = it
        }

        assertFalse(lastReceivedState!!.isCouponButtonEnabled)
    }

    @Test
    fun `when coupon added, then should track event`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()

        sut.addCoupon("code ")

        verify(tracker).track(
            AnalyticsEvent.ORDER_COUPON_ADD,
            mapOf(AnalyticsTracker.KEY_FLOW to VALUE_FLOW_EDITING)
        )
    }

    @Test
    fun `when coupon removed, then should track event`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        createSut()

        sut.onCouponEditResult(OrderCreateCouponDetailsViewModel.CouponEditResult.RemoveCoupon("abc"))

        verify(tracker).track(
            AnalyticsEvent.ORDER_COUPON_REMOVE,
            mapOf(AnalyticsTracker.KEY_FLOW to VALUE_FLOW_EDITING)
        )
    }

    @Test
    fun `given 100_001 quantity, when onItemAmountChanged with increase, then do nothing`() {
        initMocksForAnalyticsWithOrder(defaultOrderValue)
        val item = Order.Item(
            1L,
            1L,
            "name",
            BigDecimal(1),
            "",
            1f,
            BigDecimal(1),
            BigDecimal(1),
            BigDecimal(1),
            BigDecimal(1),
            1L,
            listOf()
        )
        val order = defaultOrderValue.copy(
            isEditable = true,
            items = listOf(item)
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()

        var orderDraft: Order? = null
        sut.orderDraft.observeForever {
            orderDraft = it
        }

        val productInfo: ProductInfo = mock {
            on { productType }.thenReturn(ProductType.SIMPLE)
        }
        sut.onItemAmountChanged(
            OrderCreationProduct.ProductItem(
                item = item,
                productInfo = productInfo
            ),
            ProductAmountEvent.Change("100000")
        )

        sut.onItemAmountChanged(
            OrderCreationProduct.ProductItem(
                item = item.copy(quantity = 100_000f),
                productInfo = productInfo
            ),
            ProductAmountEvent.Increase
        )

        assertThat(orderDraft!!.items[0].quantity).isEqualTo(100_000f)
    }

    @Test
    fun `given an order in a non-default currency, when adding a product, then SelectItems carries that currency`() {
        isCurrencyQueryParamSupported.stub {
            on { invoke() } doReturn true
        }
        var lastReceivedEvent: Event? = null
        sut.event.observeForever {
            lastReceivedEvent = it
        }

        sut.onAddProductClicked()

        assertThat(lastReceivedEvent).isInstanceOf(OrderCreateEditNavigationTarget.SelectItems::class.java)
        val event = lastReceivedEvent as OrderCreateEditNavigationTarget.SelectItems
        assertThat(event.orderCurrency).isEqualTo("EUR")
    }

    @Test
    fun `given currency mismatch and store below the fix version, when editing, then the order is not editable`() {
        val order = defaultOrderValue.copy(isEditable = true)
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        isStoreCurrencyMatch.stub {
            on { invoke(any()) } doReturn CurrencyMatchResult(isMatch = false, storeCurrency = "USD")
        }
        isCurrencyQueryParamSupported.stub {
            on { invoke() } doReturn false
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever { lastReceivedState = it }

        assertThat(lastReceivedState?.isEditable).isEqualTo(false)
        assertThat(lastReceivedState?.currencyMismatch).isEqualTo(
            OrderCreateEditViewModel.CurrencyMismatch(orderCurrency = "EUR", storeCurrency = "USD")
        )
    }

    @Test
    fun `given currency mismatch and store on the fix version, when editing, then the order stays editable`() {
        val order = defaultOrderValue.copy(isEditable = true)
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        isStoreCurrencyMatch.stub {
            on { invoke(any()) } doReturn CurrencyMatchResult(isMatch = false, storeCurrency = "USD")
        }
        isCurrencyQueryParamSupported.stub {
            on { invoke() } doReturn true
        }
        createSut()
        var lastReceivedState: OrderCreateEditViewModel.ViewState? = null
        sut.viewStateData.liveData.observeForever { lastReceivedState = it }

        assertThat(lastReceivedState?.isEditable).isEqualTo(true)
        assertThat(lastReceivedState?.currencyMismatch).isNull()
    }

    @Test
    fun `given the store can't take the currency query param, when adding a product, then SelectItems drops it`() {
        isCurrencyQueryParamSupported.stub {
            on { invoke() } doReturn false
        }
        var lastReceivedEvent: Event? = null
        sut.event.observeForever {
            lastReceivedEvent = it
        }

        sut.onAddProductClicked()

        assertThat(lastReceivedEvent).isInstanceOf(OrderCreateEditNavigationTarget.SelectItems::class.java)
        val event = lastReceivedEvent as OrderCreateEditNavigationTarget.SelectItems
        assertThat(event.orderCurrency).isNull()
    }

    @Test
    fun `given editable order, when a gift card is applied, then reflect the synced total and discount`() = testBlocking {
        val order = defaultOrderValue.copy(isEditable = true)
        val discountedOrder = order.copy(
            total = BigDecimal("5.00"),
            giftCards = listOf(GiftCardSummary(id = 1L, code = "1234-5678-9012-3456", used = BigDecimal("10.00")))
        )
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(discountedOrder))
        }
        createSut()
        var orderDraft: Order? = null
        sut.orderDraft.observeForever { orderDraft = it }

        sut.onGiftCardSelected("1234-5678-9012-3456")

        assertThat(orderDraft?.selectedGiftCard).isEqualTo("1234-5678-9012-3456")
        assertThat(orderDraft?.giftCardDiscountedAmount).isEqualTo(BigDecimal("10.00"))
        assertThat(orderDraft?.total).isEqualTo(BigDecimal("5.00"))
    }

    @Test
    fun `given editable order, when the store rejects a used gift card, then clear it and notify the merchant`() =
        testBlocking {
            val order = defaultOrderValue.copy(isEditable = true)
            val syncResult = MutableSharedFlow<CreateUpdateOrder.OrderUpdateStatus>(replay = 1)
            orderDetailRepository.stub {
                on { getOrderById(defaultOrderValue.id) }.doReturn(order)
            }
            createUpdateOrderUseCase = mock {
                on { invoke(any(), any()) } doReturn syncResult
            }
            createSut()
            var orderDraft: Order? = null
            sut.orderDraft.observeForever { orderDraft = it }
            var lastEvent: Event? = null
            sut.event.observeForever { lastEvent = it }

            sut.onGiftCardSelected("9999-9999-9999-9999")
            // The store accepts the request but applies no gift card (used/invalid): giftCards stays empty.
            syncResult.emit(Succeeded(order))

            assertThat(orderDraft?.selectedGiftCard).isEmpty()
            assertThat(orderDraft?.giftCardDiscountedAmount).isNull()
            assertThat(lastEvent).isEqualTo(Event.ShowSnackbar(R.string.order_creation_gift_card_not_applied))
        }

    @Test
    fun `given an order with an applied gift card, when loaded, then show it from the synced order`() = testBlocking {
        val giftCard = GiftCardSummary(id = 1L, code = "1234-5678-9012-3456", used = BigDecimal("10.00"))
        val order = defaultOrderValue.copy(isEditable = true, giftCards = listOf(giftCard))
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn flowOf(Succeeded(order))
        }
        createSut()
        var orderDraft: Order? = null
        sut.orderDraft.observeForever { orderDraft = it }

        // The card is shown from the loaded order's giftCards, without any nav argument or user selection.
        assertThat(orderDraft?.selectedGiftCard).isEqualTo("1234-5678-9012-3456")
        assertThat(orderDraft?.giftCardDiscountedAmount).isEqualTo(BigDecimal("10.00"))
    }

    @Test
    fun `given an applied gift card, when a later sync still returns it, then keep it and show no snackbar`() =
        testBlocking {
            val giftCard = GiftCardSummary(id = 1L, code = "1234-5678-9012-3456", used = BigDecimal("10.00"))
            val order = defaultOrderValue.copy(isEditable = true)
            val orderWithGiftCard = order.copy(giftCards = listOf(giftCard))
            val syncResult = MutableSharedFlow<CreateUpdateOrder.OrderUpdateStatus>(replay = 1)
            orderDetailRepository.stub {
                on { getOrderById(defaultOrderValue.id) }.doReturn(order)
            }
            createUpdateOrderUseCase = mock {
                on { invoke(any(), any()) } doReturn syncResult
            }
            createSut()
            var orderDraft: Order? = null
            sut.orderDraft.observeForever { orderDraft = it }
            var lastEvent: Event? = null
            sut.event.observeForever { lastEvent = it }

            sut.onGiftCardSelected("1234-5678-9012-3456")
            syncResult.emit(Succeeded(orderWithGiftCard))
            // A later unrelated change syncs and the store still returns the applied card.
            syncResult.emit(Succeeded(orderWithGiftCard))

            assertThat(orderDraft?.selectedGiftCard).isEqualTo("1234-5678-9012-3456")
            assertThat(lastEvent).isNotEqualTo(Event.ShowSnackbar(R.string.order_creation_gift_card_not_applied))
        }

    //region Customer account

    @Test
    fun `when a customer is picked, then the order gets the account and its addresses`() {
        createSutWithCustomer(accountCustomer)
        val newBilling = BILLING.copy(firstName = "New", phone = "")
        val newShipping = SHIPPING.copy(firstName = "New", phone = "")

        sut.onCustomerSelected(Order.Customer(NEW_ID, billingAddress = newBilling, shippingAddress = newShipping))

        assertThat(sut.currentDraft.customer?.customerId).isEqualTo(NEW_ID)
        assertThat(sut.currentDraft.billingAddress).isEqualTo(newBilling)
        assertThat(sut.currentDraft.shippingAddress).isEqualTo(newShipping)
    }

    @Test
    fun `given a picked customer without addresses, when it is set, then the order keeps its addresses`() {
        createSutWithCustomer(accountCustomer)

        sut.onCustomerSelected(Order.Customer.EMPTY.copy(customerId = NEW_ID))

        assertThat(sut.currentDraft.customer?.customerId).isEqualTo(NEW_ID)
        assertThat(sut.currentDraft.billingAddress).isEqualTo(BILLING)
        assertThat(sut.currentDraft.shippingAddress).isEqualTo(SHIPPING)
    }

    @Test
    fun `given a picked customer without shipping address, when it is set, then only the shipping address is kept`() {
        createSutWithCustomer(accountCustomer)
        val newBilling = BILLING.copy(firstName = "New")

        sut.onCustomerSelected(Order.Customer(NEW_ID, billingAddress = newBilling, shippingAddress = Address.EMPTY))

        assertThat(sut.currentDraft.billingAddress).isEqualTo(newBilling)
        assertThat(sut.currentDraft.shippingAddress).isEqualTo(SHIPPING)
    }

    @Test
    fun `given shipping matches billing, when a customer without shipping is picked, then shipping follows billing`() {
        createSutWithCustomer(accountCustomer.copy(shippingAddress = BILLING.copy(email = "")))
        val newBilling = BILLING.copy(firstName = "New")

        sut.onCustomerSelected(Order.Customer(NEW_ID, billingAddress = newBilling, shippingAddress = Address.EMPTY))

        assertThat(sut.currentDraft.shippingAddress).isEqualTo(newBilling)
    }

    @Test
    fun `when the account is removed, then the store is asked for a guest order with the same addresses`() {
        createSutWithCustomer(accountCustomer)

        sut.onRemoveCustomerAccountClicked()

        assertThat(sut.currentDraft.customer).isEqualTo(
            Order.Customer(customerId = 0L, billingAddress = BILLING, shippingAddress = SHIPPING)
        )
    }

    @Test
    fun `when the addresses are edited, then the order keeps its account`() {
        createSutWithCustomer(accountCustomer)
        val newBilling = BILLING.copy(address1 = "Another street")

        sut.onCustomerAddressesEdited(billingAddress = newBilling, shippingAddress = SHIPPING)

        assertThat(sut.currentDraft.customer).isEqualTo(accountCustomer.copy(billingAddress = newBilling))
    }

    @Test
    fun `given an order in the store, when the customer is deleted, then the account and addresses are removed`() {
        createSutWithCustomer(accountCustomer)

        sut.onCustomerDeleted()

        assertThat(sut.currentDraft.customer).isEqualTo(Order.Customer.EMPTY.copy(customerId = 0L))
        assertThat(sut.currentDraft.customer?.hasInfo()).isFalse()
    }

    @Test
    fun `when the tax rate is no longer used, then the order keeps its account`() {
        createSutWithCustomer(accountCustomer)

        sut.onStopUsingTaxRateClicked()

        assertThat(sut.currentDraft.customer).isEqualTo(Order.Customer.EMPTY.copy(customerId = ACCOUNT_ID))
    }

    @Test
    fun `given an account and no addresses, when checking for customer info, then there is some to show`() {
        assertThat(Order.Customer.EMPTY.copy(customerId = ACCOUNT_ID).hasInfo()).isTrue()
    }

    @Test
    fun `when change is clicked, then the customer selector is opened`() {
        sut.onChangeCustomerAccountClicked()

        assertThat(sut.event.value).isEqualTo(OrderCreateEditNavigationTarget.ChangeCustomer)
    }

    @Test
    fun `given a guest order, when the account is observed, then there is none`() = testBlocking {
        createSutWithCustomer(accountCustomer.copy(customerId = null))

        val descriptions = sut.customerAccountDescription.runAndCaptureValues { }

        assertThat(descriptions).containsExactly(null)
    }

    @Test
    fun `when the account changes while details load, then the late details are ignored`() = testBlocking {
        val oldAccount = MutableSharedFlow<String>(replay = 1).apply { emit("Customer #5") }
        whenever(observeCustomerAccountDescription(ACCOUNT_ID)).thenReturn(oldAccount)
        whenever(observeCustomerAccountDescription(NEW_ID)).thenReturn(flowOf("Customer #9"))
        createSutWithCustomer(accountCustomer)

        val descriptions = sut.customerAccountDescription.runAndCaptureValues {
            sut.onCustomerSelected(accountCustomer.copy(customerId = NEW_ID))
            oldAccount.emit("Old account")
        }

        assertThat(descriptions).contains("Customer #5")
        assertThat(descriptions).doesNotContain("Old account")
        assertThat(descriptions.last()).isEqualTo("Customer #9")
    }

    @Test
    fun `when the account is removed while details load, then the late details are ignored`() = testBlocking {
        val oldAccount = MutableSharedFlow<String>(replay = 1).apply { emit("Customer #5") }
        whenever(observeCustomerAccountDescription(ACCOUNT_ID)).thenReturn(oldAccount)
        createSutWithCustomer(accountCustomer)

        val descriptions = sut.customerAccountDescription.runAndCaptureValues {
            sut.onRemoveCustomerAccountClicked()
            oldAccount.emit("Old account")
        }

        assertThat(descriptions).contains("Customer #5")
        assertThat(descriptions.last()).isNull()
    }

    private fun createSutWithCustomer(customer: Order.Customer) {
        val order = defaultOrderValue.copy(customer = customer, isEditable = true)
        orderDetailRepository.stub {
            on { getOrderById(defaultOrderValue.id) }.doReturn(order)
        }
        createUpdateOrderUseCase = mock {
            on { invoke(any(), any()) } doReturn emptyFlow()
        }
        createSut()
    }

    //endregion

    private companion object {
        const val ACCOUNT_ID = 5L
        const val NEW_ID = 9L
        val BILLING = Address.EMPTY.copy(
            firstName = "Ann",
            address1 = "Billing street",
            phone = "123",
            email = "ann@example.com"
        )
        val SHIPPING = Address.EMPTY.copy(firstName = "Bob", address1 = "Shipping street", phone = "456")
        val accountCustomer = Order.Customer(ACCOUNT_ID, billingAddress = BILLING, shippingAddress = SHIPPING)
    }
}
