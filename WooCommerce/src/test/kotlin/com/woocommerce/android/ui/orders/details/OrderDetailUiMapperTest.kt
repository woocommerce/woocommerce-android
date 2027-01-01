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
        on { formatMediumDate(any(), any()) } doReturn "MEDIUM"
        on { formatTime(any<Date>()) } doReturn "TIME"
        on { formatTime(any(), any()) } doReturn "TIME"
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
            timelineUiMapper = OrderDetailTimelineUiMapper(
                resourceProvider = resources,
                dateFormatter = dateFormatter,
                selectedSite = mock(),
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
    fun `when the skeleton is shown while an order is already loaded, then screen state is Loading`() {
        val state = map(viewState = loadedViewState().copy(isOrderDetailSkeletonShown = true))

        assertThat(state.screenState).isEqualTo(OrderDetailScreenState.Loading)
    }

    @Test
    fun `when only a previous order exists, then the toolbar enables only the previous arrow`() {
        val state = map(
            viewState = loadedViewState(),
            raw = OrderDetailRawUiInput(isOrderNavigationVisible = true, isPreviousOrderEnabled = true),
        )

        assertThat(state.toolbar.isOrderNavigationVisible).isTrue()
        assertThat(state.toolbar.isPreviousOrderEnabled).isTrue()
        assertThat(state.toolbar.isNextOrderEnabled).isFalse()
    }

    @Test
    fun `when only a next order exists, then the toolbar enables only the next arrow`() {
        val state = map(
            viewState = loadedViewState(),
            raw = OrderDetailRawUiInput(isOrderNavigationVisible = true, isNextOrderEnabled = true),
        )

        assertThat(state.toolbar.isOrderNavigationVisible).isTrue()
        assertThat(state.toolbar.isPreviousOrderEnabled).isFalse()
        assertThat(state.toolbar.isNextOrderEnabled).isTrue()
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
    fun `when the order is paid and not completed, then only mark order complete is visible in the products card`() {
        val raw = productsRaw(orderStatus = Order.OrderStatus(statusKey = "processing", label = "Processing"))

        val products = requireNotNull(content(raw).products)

        assertThat(products.isMarkOrderCompleteVisible).isTrue()
        assertThat(products.isCreateShippingLabelVisible).isFalse()
        assertThat(products.isProductMenuVisible).isFalse()
    }

    @Test
    fun `when shipping labels can be created, then only create shipping label is visible in the products card`() {
        val raw = productsRaw(isCreateShippingLabelButtonVisible = true)

        val products = requireNotNull(content(raw).products)

        assertThat(products.isCreateShippingLabelVisible).isTrue()
        assertThat(products.isMarkOrderCompleteVisible).isFalse()
        assertThat(products.isProductMenuVisible).isFalse()
    }

    @Test
    fun `when the product list menu is enabled, then only the menu is visible in the products card`() {
        val raw = productsRaw(isProductListMenuVisible = true)

        val products = requireNotNull(content(raw).products)

        assertThat(products.isProductMenuVisible).isTrue()
        assertThat(products.isMarkOrderCompleteVisible).isFalse()
        assertThat(products.isCreateShippingLabelVisible).isFalse()
    }

    @Test
    fun `when the AI thank-you note button is shown, then the AI thank-you card is visible`() {
        val raw = rawInput(viewState = loadedViewState().copy(isAIThankYouNoteButtonShown = true))

        assertThat(content(raw).isAiThankYouNoteVisible).isTrue()
    }

    @Test
    fun `when the AI thank-you note button is hidden, then the AI thank-you card is hidden`() {
        val raw = rawInput(viewState = loadedViewState().copy(isAIThankYouNoteButtonShown = false))

        assertThat(content(raw).isAiThankYouNoteVisible).isFalse()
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
    fun `when refunds have line items, then each refund row shows its products, amount, date and method`() {
        val order = testOrder.copy(refundTotal = BigDecimal("10"))
        val refund = refund(items = listOf(Refund.Item(productId = 10L, quantity = 2, orderItemId = 1L)))

        val payment = content(rawInput(order = order, refunds = listOf(refund))).payment

        val refundedProducts = "2 ${text(R.string.orderdetail_product_multiple, 2)}".lowercase()
        assertThat(requireNotNull(payment.refundSection).refunds).isEqualTo(
            OrderDetailPaymentRefundsUi.Items(
                rows = listOf(
                    OrderDetailPaymentRefundRowUi(
                        id = 1L,
                        title = text(R.string.orderdetail_refunded_line_with_info, refundedProducts),
                        formattedAmount = text(R.string.orderdetail_refund_amount, "\$10"),
                        subtitle = text(
                            R.string.orderdetail_refund_detail,
                            "MEDIUM",
                            "${text(R.string.order_refunds_manual_refund)} - Card",
                        ),
                    ),
                ),
            )
        )
    }

    @Test
    fun `when the order is paid and has no refunds, then issue refund is visible`() {
        val order = testOrder.copy(items = listOf(simpleItem(itemId = 1)))

        assertThat(content(rawInput(order = order)).payment.isIssueRefundVisible).isTrue()
    }

    @Test
    fun `when the order is not paid, then issue refund is hidden`() {
        val order = testOrder.copy(items = listOf(simpleItem(itemId = 1)), datePaid = null)

        assertThat(content(rawInput(order = order)).payment.isIssueRefundVisible).isFalse()
    }

    @Test
    fun `when only part of the quantity is refunded, then issue refund stays visible`() {
        val item = simpleItem(itemId = 1, quantity = 2f)
        val order = testOrder.copy(items = listOf(item), refundTotal = BigDecimal("10"))
        val refund = refund(items = listOf(Refund.Item(productId = 10L, quantity = 1, orderItemId = 1L)))

        val payment = content(rawInput(order = order, refunds = listOf(refund))).payment

        assertThat(payment.isIssueRefundVisible).isTrue()
    }

    @Test
    fun `when the order has fees, then the payment card shows the fees total`() {
        val order = testOrder.copy(feesLines = listOf(Order.FeeLine.EMPTY.copy(id = 1, total = BigDecimal("5"))))

        assertThat(content(rawInput(order = order)).payment.formattedFeesTotal).isEqualTo("\$5")
    }

    @Test
    fun `when the order has no fees, then the payment card hides the fees row`() {
        assertThat(content(rawInput()).payment.formattedFeesTotal).isNull()
    }

    @Test
    fun `when gift cards are used, then the payment card sums their amounts and lists their codes`() {
        val order = testOrder.copy(
            giftCards = listOf(
                GiftCardSummary(id = 1, code = "ABC", used = BigDecimal("3")),
                GiftCardSummary(id = 2, code = "XYZ", used = BigDecimal("2")),
            ),
        )

        val giftCardSummary = requireNotNull(content(rawInput(order = order)).payment.giftCardSummary)

        assertThat(giftCardSummary.formattedTotal).isEqualTo(text(R.string.negative_currency, "\$5"))
        assertThat(giftCardSummary.itemsText).isEqualTo(text(R.string.orderdetail_discount_items, "ABC,\nXYZ"))
    }

    @Test
    fun `when no gift card is used, then the payment card hides the gift card row`() {
        assertThat(content(rawInput()).payment.giftCardSummary).isNull()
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
    fun `when products are refunded, then the refunded products text uses the plural quantity string`() {
        val itemRefund = Refund.Item(productId = 10L, quantity = 2, orderItemId = 1L)

        val card = requireNotNull(
            content(rawInput(refunds = listOf(refund(items = listOf(itemRefund))))).refundedItems
        )

        assertThat(card.title).isEqualTo(text(R.string.order_refunds_refund_info_title))
        assertThat(card.refundedProductsText)
            .isEqualTo(text(R.string.order_refunds_refund_info_description_many, 2))
        assertThat(card.refundedShippingLines).isEmpty()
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
    fun `when the order has notes, refunds and shipping labels, then the timeline shows all of them`() {
        val label = requireNotNull(ShippingLabelSampleData.getShippingLabelUIModel(purchased = true).label)
            .copy(status = ShippingLabelStatus.PURCHASED, createdDate = Date())

        val timeline = content(
            rawInput(
                orderNotes = listOf(OrderNote(isCustomerNote = false, note = "Hello")),
                refunds = listOf(refund().copy(dateCreatedGmt = Date())),
                wooShippingLabels = listOf(label),
                shippingLabels = listOf(label),
            )
        ).timeline

        assertThat(timeline.groups.flatMap { it.entries }.map { it.content }).containsExactlyInAnyOrder(
            OrderDetailTimelineContentUi.Note(OrderDetailNoteType.Private, "Hello"),
            OrderDetailTimelineContentUi.Refund(text(R.string.order_detail_timeline_refunded, "\$10")),
            OrderDetailTimelineContentUi.ShippingLabel(
                text(R.string.order_detail_timeline_shipping_label_purchased)
            ),
            OrderDetailTimelineContentUi.ShippingLabel(
                text(R.string.order_detail_timeline_shipping_label_purchased)
            ),
        )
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
        wooShippingLabels: List<ShippingLabelModel> = emptyList(),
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
        wooShippingLabels = wooShippingLabels,
    )

    private fun productsRaw(
        orderStatus: Order.OrderStatus? = null,
        isCreateShippingLabelButtonVisible: Boolean = false,
        isProductListMenuVisible: Boolean = false,
    ) = rawInput(
        viewState = loadedViewState().copy(
            orderStatus = orderStatus,
            isProductListVisible = true,
            isCreateShippingLabelButtonVisible = isCreateShippingLabelButtonVisible,
            isProductListMenuVisible = isProductListMenuVisible,
        ),
        productList = listOf(OrderProduct.ProductItem(simpleItem(itemId = 1))),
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
