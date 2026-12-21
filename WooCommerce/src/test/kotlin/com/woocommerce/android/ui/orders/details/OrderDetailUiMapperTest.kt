package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.R
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.OrderShipmentTracking
import com.woocommerce.android.model.Refund
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.model.SubscriptionPeriod
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.orders.creation.shipping.ShippingLineDetails
import com.woocommerce.android.ui.orders.details.adapter.OrderDetailRefundsLineBuilder
import com.woocommerce.android.ui.orders.wooshippinglabels.ShippingLabelSampleData
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelStatus
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.viewmodel.ResourceProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.wordpress.android.fluxc.model.OrderAttributionInfo
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

class OrderDetailUiMapperTest {
    private val resources: ResourceProvider = mock {
        on { getString(any()) } doAnswer { text(it.arguments[0] as Int) }
        on { getString(any(), any()) } doAnswer { text(it.arguments[0] as Int, it.arguments[1] as Any) }
        on { getString(any(), any(), any()) } doAnswer {
            text(it.arguments[0] as Int, it.arguments[1] as Any, it.arguments[2] as Any)
        }
        on { getQuantityString(any(), any(), anyOrNull(), anyOrNull()) } doAnswer { invocation ->
            val quantity = invocation.arguments[0] as Int
            val default = invocation.arguments[1] as Int
            val one = invocation.arguments[3] as Int?
            text(if (quantity == 1 && one != null) one else default, quantity)
        }
    }

    private val currencyFormatter: CurrencyFormatter = mock {
        on { buildBigDecimalFormatter(any()) } doReturn { amount: BigDecimal -> "\$${amount.toPlainString()}" }
        on { formatCurrency(any<BigDecimal>(), any<String>(), any<Boolean>()) } doAnswer {
            "\$${(it.arguments[0] as BigDecimal).toPlainString()}"
        }
    }

    private val dateFormatter: DateFormatter = mock {
        on { formatMediumDate(any()) } doReturn "MEDIUM"
        on { formatTime(any<Date>()) } doReturn "TIME"
    }

    private lateinit var mapper: OrderDetailUiMapper

    private val testOrder = OrderTestUtils.generateTestOrder(ORDER_ID).copy(
        currency = "USD",
        total = BigDecimal("100"),
        productsTotal = BigDecimal("100"),
        datePaid = Date(),
        paymentMethodTitle = "Card",
    )

    @Before
    fun setup() {
        mapper = OrderDetailUiMapper(
            resourceProvider = resources,
            currencyFormatter = currencyFormatter,
            dateFormatter = dateFormatter,
            paymentUiMapper = OrderDetailPaymentUiMapper(
                resourceProvider = resources,
                dateFormatter = dateFormatter,
                refundsLineBuilder = OrderDetailRefundsLineBuilder(resources),
            ),
        )
    }

    @Test
    fun `when order detail is empty, then screen state is Empty even with an order loaded`() {
        val state = map(viewState = loadedViewState().copy(isOrderDetailEmpty = true))

        assertThat(state.screenState).isEqualTo(OrderDetailScreenState.Empty)
    }

    @Test
    fun `when skeleton is shown without an order, then screen state is Loading`() {
        val state = map(viewState = OrderDetailViewState(isOrderDetailSkeletonShown = true))

        assertThat(state.screenState).isEqualTo(OrderDetailScreenState.Loading)
    }

    @Test
    fun `when no order is available and no skeleton is shown, then screen state is None`() {
        val state = map(viewState = OrderDetailViewState(isOrderDetailSkeletonShown = false))

        assertThat(state.screenState).isEqualTo(OrderDetailScreenState.None)
    }

    @Test
    fun `when an order is loaded, then screen state is Content and edit is enabled`() {
        val state = map(viewState = loadedViewState(toolbarTitle = "Order #1"))

        assertThat(state.screenState).isInstanceOf(OrderDetailScreenState.Content::class.java)
        assertThat(state.toolbar.title).isEqualTo("Order #1")
        assertThat(state.toolbar.isEditEnabled).isTrue()
    }

    @Test
    fun `when an order is loaded, then the content carries the order id`() {
        val sections = content(rawInput())

        assertThat(sections.orderId).isEqualTo(ORDER_ID)
    }

    @Test
    fun `when no order is loaded, then toolbar edit is disabled`() {
        val state = map(viewState = OrderDetailViewState(toolbarTitle = "Order"))

        assertThat(state.toolbar.isEditEnabled).isFalse()
    }

    @Test
    fun `when product list is not visible, then products section is hidden`() {
        val raw = rawInput(
            viewState = loadedViewState().copy(isProductListVisible = false),
            productList = listOf(OrderProduct.ProductItem(simpleItem(itemId = 1))),
        )

        assertThat(content(raw).products).isNull()
    }

    @Test
    fun `when products are visible, then the section title is plural for many products`() {
        val raw = rawInput(
            productList = listOf(
                OrderProduct.ProductItem(simpleItem(itemId = 1)),
                OrderProduct.ProductItem(simpleItem(itemId = 2)),
            ),
        )

        assertThat(requireNotNull(content(raw).products).sectionTitle).isEqualTo(
            text(R.string.orderdetail_product_multiple_uppercase, 2)
        )
    }

    @Test
    fun `when a simple product has addons, then only that top-level row reports addons`() {
        val addon = simpleItem(itemId = 1)
        val raw = rawInput(
            productList = listOf(OrderProduct.ProductItem(addon)),
            addonProductItemIds = setOf(1L),
        )

        val row = requireNotNull(content(raw).products).items.single() as OrderDetailProductRowUi.Simple
        assertThat(row.item.hasAddons).isTrue()
    }

    @Test
    fun `when a grouped product is mapped, then children never report addons and the group total is formatted`() {
        val parent = simpleItem(itemId = 1, total = BigDecimal("20"))
        val child = simpleItem(itemId = 2, total = BigDecimal.ZERO, parent = 1L)
        val raw = rawInput(
            productList = listOf(
                OrderProduct.GroupedProductItem(
                    product = parent,
                    children = listOf(OrderProduct.ProductItem(child)),
                    groupedProductTotal = BigDecimal("20"),
                )
            ),
            addonProductItemIds = setOf(1L, 2L),
        )

        val row = requireNotNull(content(raw).products).items.single() as OrderDetailProductRowUi.Grouped
        assertThat(row.parent.hasAddons).isTrue()
        assertThat(row.children.single().hasAddons).isFalse()
        assertThat(row.children.single().isZeroTotal).isTrue()
        assertThat(row.formattedGroupTotal).isEqualTo("\$20")
    }

    @Test
    fun `when product images are known, then each product takes the image of its unique id`() {
        val item = simpleItem(itemId = 1, productId = 10)
        val raw = rawInput(productList = listOf(OrderProduct.ProductItem(item)))

        val row = requireNotNull(
            content(raw, productImageUrls = mapOf(item.uniqueId to "https://img")).products
        ).items.single()
        assertThat((row as OrderDetailProductRowUi.Simple).item.imageUrl).isEqualTo("https://img")
    }

    @Test
    fun `when the order total is zero, then only the core breakdown is hidden`() {
        val order = testOrder.copy(total = BigDecimal("0.00"), discountTotal = BigDecimal("5"))

        val payment = content(rawInput(order = order)).payment

        assertThat(payment.showCoreBreakdown).isFalse()
        assertThat(requireNotNull(payment.discount).formattedTotal).isEqualTo(text(R.string.negative_currency, "\$5"))
    }

    @Test
    fun `when the order has no payment date, then the payment summary is on hold`() {
        val order = testOrder.copy(datePaid = null, paymentMethodTitle = "")

        val paidSummary = content(rawInput(order = order)).payment.paidSummary

        assertThat(paidSummary).isEqualTo(
            OrderDetailPaidSummaryUi.OnHold(message = text(R.string.orderdetail_payment_summary_onhold_plain))
        )
    }

    @Test
    fun `when the order is paid, then the payment summary shows the date and method`() {
        val paidSummary = content(rawInput()).payment.paidSummary

        assertThat(paidSummary).isEqualTo(
            OrderDetailPaidSummaryUi.Paid(
                formattedPaidAmount = "\$100",
                message = text(R.string.orderdetail_payment_summary_completed, "MEDIUM", "Card"),
            )
        )
    }

    @Test
    fun `when refunds have no line items, then the refund section shows the total only`() {
        val order = testOrder.copy(refundTotal = BigDecimal("10"))

        val refundSection = requireNotNull(content(rawInput(order = order)).payment.refundSection)

        assertThat(refundSection.formattedNewTotal).isEqualTo("\$90")
        assertThat(refundSection.refunds).isEqualTo(OrderDetailPaymentRefundsUi.TotalOnly("\$10"))
    }

    @Test
    fun `when all quantities are already refunded, then issue refund is hidden`() {
        val item = simpleItem(itemId = 1, quantity = 1f)
        val order = testOrder.copy(items = listOf(item), refundTotal = BigDecimal("10"))
        val refund = refund(items = listOf(Refund.Item(productId = 10L, quantity = 1, orderItemId = 1L)))

        val payment = content(rawInput(order = order, refunds = listOf(refund))).payment

        assertThat(payment.isIssueRefundVisible).isFalse()
        assertThat(
            requireNotNull(payment.refundSection).refunds
        ).isInstanceOf(OrderDetailPaymentRefundsUi.Items::class.java)
    }

    @Test
    fun `when refunded shipping lines exist, then the card uses the refunded items title and negated amounts`() {
        val shippingRefund = Refund.ShippingLine(
            itemId = 1,
            methodId = "flat_rate",
            methodTitle = "Flat rate",
            total = BigDecimal("5"),
            totalTax = BigDecimal.ZERO,
        )

        val card = content(rawInput(refunds = listOf(refund(shippingLines = listOf(shippingRefund))))).refundedItems

        assertThat(requireNotNull(card).title).isEqualTo(text(R.string.order_refunds_refunded_items))
        assertThat(card.refundedShippingLines.single().formattedAmount).isEqualTo("\$-5")
        assertThat(card.refundedProductsText).isNull()
    }

    @Test
    fun `when a shipping label has no id, then it maps to unpackaged products`() {
        val label = legacyLabel(labelId = 0L, refund = null)

        val mapped = content(rawInput(shippingLabels = listOf(label))).legacyShippingLabels.single()

        assertThat(mapped).isInstanceOf(OrderDetailShippingLabelUi.UnpackagedProducts::class.java)
    }

    @Test
    fun `when a shipping label is refunded, then its tracking state is the refunded subtitle`() {
        val label = legacyLabel(labelId = 7L, refund = ShippingLabelModel.Refund(status = null, requestDate = null))

        val mapped = content(rawInput(shippingLabels = listOf(label))).legacyShippingLabels.single()

        val purchased = mapped as OrderDetailShippingLabelUi.PurchasedLabel
        assertThat(purchased.trackingState).isInstanceOf(OrderDetailShippingLabelTrackingUi.Refunded::class.java)
    }

    @Test
    fun `when shipment tracking is not available, then the section is hidden`() {
        val raw = rawInput(
            viewState = loadedViewState().copy(isShipmentTrackingAvailable = false),
            shipmentTrackings = listOf(tracking(dateShipped = "2025-12-12")),
        )

        assertThat(content(raw).shipmentTrackings).isNull()
    }

    @Test
    fun `when a shipment date is malformed, then the formatted date is empty`() {
        val raw = rawInput(shipmentTrackings = listOf(tracking(dateShipped = "not-a-date")))

        val formatted = requireNotNull(content(raw).shipmentTrackings).items.single().formattedDateShipped

        assertThat(formatted).isEmpty()
    }

    @Test
    fun `when a shipment date is valid, then it is formatted with the long date`() {
        val raw = rawInput(shipmentTrackings = listOf(tracking(dateShipped = "2025-12-12")))

        val formatted = requireNotNull(content(raw).shipmentTrackings).items.single().formattedDateShipped

        assertThat(formatted)
            .isEqualTo(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(LocalDate.of(2025, 12, 12)))
    }

    @Test
    fun `when a shipment date has an out-of-range month, then the formatted date is empty`() {
        val raw = rawInput(shipmentTrackings = listOf(tracking(dateShipped = "2025-13-01")))

        val formatted = requireNotNull(content(raw).shipmentTrackings).items.single().formattedDateShipped

        assertThat(formatted).isEmpty()
    }

    @Test
    fun `when a shipment date has a day past the end of its month, then the formatted date is empty`() {
        val raw = rawInput(shipmentTrackings = listOf(tracking(dateShipped = "2025-02-31")))

        val formatted = requireNotNull(content(raw).shipmentTrackings).items.single().formattedDateShipped

        assertThat(formatted).isEmpty()
    }

    @Test
    fun `when a subscription is billed every interval of one, then the total uses the singular period`() {
        val subscription = subscription(billingInterval = 1, endDate = LocalDate.of(2026, 12, 12))

        val mapped = content(rawInput(subscriptions = listOf(subscription))).subscriptions.single()

        assertThat(mapped.formattedStartDate).isEqualTo(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(subscription.startDate)
        )
        assertThat(mapped.formattedEndDate).isEqualTo(
            text(
                R.string.subscription_end_date,
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(requireNotNull(subscription.endDate)),
            )
        )
        assertThat(mapped.formattedTotalWithPeriod).isEqualTo(
            text(
                R.string.subscription_total,
                "\$12",
                text(R.string.subscription_period_interval_single, text(R.string.subscription_period_month, 1)),
            )
        )
    }

    @Test
    fun `when a subscription is billed every two intervals, then the total uses the plural period`() {
        val subscription = subscription(billingInterval = 2, endDate = null)

        val mapped = content(rawInput(subscriptions = listOf(subscription))).subscriptions.single()

        assertThat(mapped.formattedTotalWithPeriod).isEqualTo(
            text(
                R.string.subscription_total,
                "\$12",
                text(
                    R.string.subscription_period_interval_multiple,
                    2,
                    text(R.string.subscription_period_multiple_months, 2),
                ),
            )
        )
    }

    @Test
    fun `when the order has populated checkout fields, then they are mapped to the customer and other sections`() {
        val other = AdditionalCheckoutField(label = "Gift", value = "Yes")
        val fields = AdditionalCheckoutFields(
            billing = listOf(AdditionalCheckoutField(label = "VAT", value = "123")),
            shipping = listOf(AdditionalCheckoutField(label = "Gate", value = "7")),
            other = listOf(other),
        )
        val order = testOrder.copy(
            customer = Order.Customer(
                customerId = 5L,
                billingAddress = Address.EMPTY.copy(phone = "5550100"),
                shippingAddress = Address.EMPTY,
            ),
            shippingMethods = listOf(
                Order.ShippingMethod(id = "flat", title = "Flat rate", total = BigDecimal.ZERO, tax = BigDecimal.ZERO)
            ),
        )

        val sections = content(rawInput(order = order), checkoutFields = fields)

        assertThat(sections.otherAdditionalCheckoutFields).containsExactly(other)
        assertThat(sections.customer.billingCheckoutFields).containsExactly(fields.billing.single())
        assertThat(sections.customer.shippingCheckoutFields).containsExactly(fields.shipping.single())
        assertThat(sections.customer.hasCustomerId).isTrue()
        assertThat(sections.customer.phone).isEqualTo("5550100")
        assertThat(sections.customer.shippingMethodTitle).isEqualTo("Flat rate")
    }

    @Test
    fun `when the billing phone is empty, then the customer phone is null`() {
        val order = testOrder.copy(
            customer = Order.Customer(
                customerId = 5L,
                billingAddress = Address.EMPTY.copy(phone = ""),
                shippingAddress = Address.EMPTY,
            ),
        )

        val sections = content(rawInput(order = order))

        assertThat(sections.customer.phone).isNull()
    }

    @Test
    fun `when a shipment date has a non-numeric segment, then the formatted date is empty`() {
        val raw = rawInput(shipmentTrackings = listOf(tracking(dateShipped = "2025-abc-12-05")))

        val formatted = requireNotNull(content(raw).shipmentTrackings).items.single().formattedDateShipped

        assertThat(formatted).isEmpty()
    }

    @Test
    fun `when a subscription has no end date, then the end date is absent`() {
        val subscription = Subscription(
            id = 9,
            status = Subscription.Status.Active,
            billingPeriod = SubscriptionPeriod.Month,
            billingInterval = 1,
            total = BigDecimal("12"),
            startDate = LocalDate.of(2025, 12, 12),
            endDate = null,
            currency = "USD",
        )

        val mapped = content(rawInput(subscriptions = listOf(subscription))).subscriptions.single()

        assertThat(mapped.formattedEndDate).isNull()
        assertThat(mapped.title).isEqualTo(text(R.string.subscription_id, 9L))
    }

    @Test
    fun `when a note is from the system, then its header has no author`() {
        val note = OrderNote(
            remoteNoteId = 3,
            author = "Store",
            isCustomerNote = false,
            isSystemNote = true,
            note = "<b>Status changed</b>",
        )

        val group = content(rawInput(orderNotes = listOf(note))).orderNotes.groups.single()

        assertThat(group.dateHeader).isEqualTo("MEDIUM")
        assertThat(group.notes.single().header).isEqualTo(
            "TIME (${text(R.string.orderdetail_note_system)})"
        )
        assertThat(group.notes.single().type).isEqualTo(OrderDetailNoteType.System)
        assertThat(group.notes.single().noteHtml).isEqualTo("<b>Status changed</b>")
    }

    @Test
    fun `when attribution is missing, then the attribution section is hidden`() {
        assertThat(content(rawInput(attribution = null)).attribution).isNull()
    }

    @Test
    fun `when attribution comes from a UTM source, then its origin label includes the source`() {
        val info = OrderAttributionInfo(sourceType = "utm", source = "newsletter")

        val attribution = requireNotNull(content(rawInput(attribution = info)).attribution)

        assertThat(attribution.originLabel).isEqualTo(text(R.string.order_detail_attribution_utm_origin, "newsletter"))
    }

    @Test
    fun `when the customer note is empty, then no formatted note is produced`() {
        val customer = content(rawInput(order = testOrder.copy(customerNote = ""))).customer

        assertThat(customer.formattedCustomerNote).isNull()
    }

    @Test
    fun `when shipping lines are not resolved, then the method name is absent`() {
        val lines = listOf(ShippingLineDetails(id = 1, name = "Flat", shippingMethod = null, amount = BigDecimal("4")))

        val mapped = content(rawInput(), shippingLines = lines).shippingLines.single()

        assertThat(mapped.methodName).isNull()
        assertThat(mapped.formattedTotal).isEqualTo("\$4")
    }

    @Test
    fun `when shipping lines are resolved, then the method name is the method title`() {
        val method = ShippingMethod(id = "flat_rate", title = "Flat rate")
        val lines = listOf(ShippingLineDetails(id = 1, name = "Flat", shippingMethod = method, amount = BigDecimal.ONE))

        val mapped = content(rawInput(), shippingLines = lines).shippingLines.single()

        assertThat(mapped.methodName).isEqualTo("Flat rate")
    }

    @Test
    fun `when gift cards are used, then each card shows the negated used amount`() {
        val order = testOrder.copy(giftCards = listOf(GiftCardSummary(id = 1, code = "ABC", used = BigDecimal("3"))))

        val card = content(rawInput(order = order)).giftCards.single()

        assertThat(card.code).isEqualTo("ABC")
        assertThat(card.formattedUsedAmount).isEqualTo(text(R.string.negative_currency, "\$3"))
    }

    @Test
    fun `when a shipment has a purchased label, then it reports purchased with its label and tracking`() {
        val shipment = ShippingLabelSampleData.getShippingLabelUIModel(purchased = true)

        val mapped = content(rawInput(wooShippingShipments = listOf(shipment))).wooShippingShipments.single()

        assertThat(mapped.purchased).isTrue()
        assertThat(mapped.refunded).isFalse()
        assertThat(mapped.trackingNumber).isEqualTo("TrackingNumber123")
        assertThat(
            mapped.itemsCountText
        ).isEqualTo(text(R.string.orderdetail_shipping_label_shipment_items_multiple, 2))
    }

    @Test
    fun `when a shipment has no label, then it is not purchased and has no label id`() {
        val shipment = ShippingLabelSampleData.getShippingLabelUIModel(purchased = false)

        val mapped = content(rawInput(wooShippingShipments = listOf(shipment))).wooShippingShipments.single()

        assertThat(mapped.purchased).isFalse()
        assertThat(mapped.labelId).isNull()
    }

    @Test
    fun `when the order is virtual, then the customer is marked virtual`() {
        val viewState = loadedViewState().copy(
            orderInfo = OrderDetailViewState.OrderInfo(testOrder, isVirtualOrder = true)
        )

        val customer = content(rawInput(viewState = viewState)).customer

        assertThat(customer.isVirtualOrder).isTrue()
    }

    @Test
    fun `when a customer note exists, then the note header shows the author and the public type`() {
        val note = OrderNote(remoteNoteId = 4, author = "Jane", isCustomerNote = true, note = "Hello")

        val mapped = content(rawInput(orderNotes = listOf(note))).orderNotes.groups.single().notes.single()

        assertThat(mapped.header).isEqualTo("TIME - Jane (${text(R.string.orderdetail_note_public)})")
        assertThat(mapped.type).isEqualTo(OrderDetailNoteType.Customer)
    }

    @Test
    fun `when the order is not paid, then collect payment is visible`() {
        val payment = content(rawInput(order = testOrder.copy(datePaid = null))).payment

        assertThat(payment.isCollectPaymentVisible).isTrue()
    }

    @Test
    fun `when attribution is direct, then the origin label is the direct origin text`() {
        val info = OrderAttributionInfo(sourceType = "typein")

        val attribution = requireNotNull(content(rawInput(attribution = info)).attribution)

        assertThat(attribution.originLabel).isEqualTo(text(R.string.order_detail_attribution_direct_origin))
    }

    private fun map(
        viewState: OrderDetailViewState,
        raw: OrderDetailRawUiInput = OrderDetailRawUiInput(viewState = viewState),
    ) = mapper.map(
        raw = raw.copy(viewState = viewState),
        shippingLines = emptyList(),
        checkoutFields = null,
        productImageUrls = emptyMap(),
    )

    private fun content(
        raw: OrderDetailRawUiInput,
        shippingLines: List<ShippingLineDetails> = emptyList(),
        productImageUrls: Map<Long, String> = emptyMap(),
        checkoutFields: AdditionalCheckoutFields? = null,
    ): OrderDetailContentUiState {
        val state = mapper.map(raw, shippingLines, checkoutFields, productImageUrls)
        return (state.screenState as OrderDetailScreenState.Content).sections
    }

    private fun loadedViewState(toolbarTitle: String = "") = OrderDetailViewState(
        orderInfo = OrderDetailViewState.OrderInfo(order = testOrder),
        toolbarTitle = toolbarTitle,
        isOrderDetailSkeletonShown = false,
    )

    private fun rawInput(
        order: Order = testOrder,
        viewState: OrderDetailViewState = loadedViewState().copy(
            orderInfo = OrderDetailViewState.OrderInfo(order = order),
            isProductListVisible = true,
            isShipmentTrackingAvailable = true,
        ),
        productList: List<OrderProduct> = emptyList(),
        addonProductItemIds: Set<Long> = emptySet(),
        refunds: List<Refund> = emptyList(),
        shippingLabels: List<ShippingLabelModel> = emptyList(),
        shipmentTrackings: List<OrderShipmentTracking> = emptyList(),
        subscriptions: List<Subscription> = emptyList(),
        orderNotes: List<OrderNote> = emptyList(),
        attribution: OrderAttributionInfo? = null,
        wooShippingShipments: List<ShipmentUIModel> = emptyList(),
    ) = OrderDetailRawUiInput(
        viewState = viewState,
        productList = productList,
        addonProductItemIds = addonProductItemIds,
        orderRefunds = refunds,
        shippingLabels = shippingLabels,
        shipmentTrackings = shipmentTrackings,
        subscriptions = subscriptions,
        orderNotes = orderNotes,
        orderAttributionInfo = attribution,
        wooShippingShipments = wooShippingShipments,
    )

    private fun simpleItem(
        itemId: Long,
        productId: Long = 10L,
        total: BigDecimal = BigDecimal("10"),
        quantity: Float = 1f,
        parent: Long? = null,
    ) = Order.Item.EMPTY.copy(
        itemId = itemId,
        productId = productId,
        name = "Item $itemId",
        price = BigDecimal("10"),
        total = total,
        quantity = quantity,
        sku = "",
        variationId = 0L,
        attributesList = emptyList(),
        parent = parent,
    )

    private fun refund(
        items: List<Refund.Item> = emptyList(),
        shippingLines: List<Refund.ShippingLine> = emptyList(),
    ) = Refund(
        id = 1L,
        dateCreated = Date(),
        amount = BigDecimal("10"),
        reason = "",
        automaticGatewayRefund = false,
        items = items,
        shippingLines = shippingLines,
        feeLines = emptyList(),
    )

    private fun subscription(billingInterval: Int, endDate: LocalDate?) = Subscription(
        id = 9,
        status = Subscription.Status.Active,
        billingPeriod = SubscriptionPeriod.Month,
        billingInterval = billingInterval,
        total = BigDecimal("12"),
        startDate = LocalDate.of(2025, 12, 12),
        endDate = endDate,
        currency = "USD",
    )

    private fun tracking(dateShipped: String) = OrderShipmentTracking(
        remoteTrackingId = "1",
        trackingNumber = "123",
        trackingProvider = "UPS",
        dateShipped = dateShipped,
    )

    private fun legacyLabel(labelId: Long, refund: ShippingLabelModel.Refund?) =
        requireNotNull(ShippingLabelSampleData.getShippingLabelUIModel(purchased = true).label).copy(
            labelId = labelId,
            status = ShippingLabelStatus.PURCHASED,
            refund = refund,
            products = listOf(simpleItem(itemId = 5)),
            originAddress = null,
            destinationAddress = null,
        )

    private fun text(id: Int, vararg args: Any) = "$id(${args.joinToString(", ")})"

    private companion object {
        const val ORDER_ID = 1L
    }
}
