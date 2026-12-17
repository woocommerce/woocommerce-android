package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.R
import com.woocommerce.android.extensions.formatToLocalizedMediumWithTime
import com.woocommerce.android.extensions.formatToString
import com.woocommerce.android.extensions.isEqualTo
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.model.GiftCardSummary
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderAttributionOrigin
import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.model.Refund
import com.woocommerce.android.model.Subscription
import com.woocommerce.android.model.getRefundedShippingLines
import com.woocommerce.android.model.origin
import com.woocommerce.android.ui.orders.creation.shipping.ShippingLineDetails
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShipmentUIModel
import com.woocommerce.android.ui.orders.wooshippinglabels.models.ShippingLabelModel
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.util.PhoneUtils
import com.woocommerce.android.viewmodel.ResourceProvider
import org.wordpress.android.fluxc.model.OrderAttributionInfo
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.GregorianCalendar
import javax.inject.Inject

class OrderDetailUiMapper @Inject constructor(
    private val resourceProvider: ResourceProvider,
    private val currencyFormatter: CurrencyFormatter,
    private val dateFormatter: DateFormatter,
    private val paymentUiMapper: OrderDetailPaymentUiMapper,
) {
    fun map(
        raw: OrderDetailRawUiInput,
        shippingLines: List<ShippingLineDetails>,
        checkoutFields: AdditionalCheckoutFields?,
        productImageUrls: Map<Long, String>,
    ): OrderDetailUiState {
        val viewState = raw.viewState
        val order = viewState.orderInfo?.order
        return OrderDetailUiState(
            toolbar = OrderDetailToolbarUiState(
                title = viewState.toolbarTitle,
                isEditEnabled = order != null,
                isOrderNavigationVisible = raw.isOrderNavigationVisible,
                isPreviousOrderEnabled = raw.isPreviousOrderEnabled,
                isNextOrderEnabled = raw.isNextOrderEnabled,
            ),
            screenState = when {
                viewState.isOrderDetailEmpty -> OrderDetailScreenState.Empty
                viewState.isOrderDetailSkeletonShown == true -> OrderDetailScreenState.Loading
                order != null -> OrderDetailScreenState.Content(
                    content(order, raw, shippingLines, checkoutFields, productImageUrls)
                )
                else -> OrderDetailScreenState.None
            },
            isRefreshing = viewState.isRefreshing == true,
        )
    }

    @Suppress("LongParameterList")
    private fun content(
        order: Order,
        raw: OrderDetailRawUiInput,
        shippingLines: List<ShippingLineDetails>,
        checkoutFields: AdditionalCheckoutFields?,
        images: Map<Long, String>,
    ): OrderDetailContentUiState {
        val viewState = raw.viewState
        val format = currencyFormatter.buildBigDecimalFormatter(order.currency)
        return OrderDetailContentUiState(
            header = header(order),
            orderStatus = viewState.orderStatus?.let {
                OrderDetailStatusUiState(statusLabel = it.label, statusKey = it.statusKey)
            },
            isAiThankYouNoteVisible = viewState.isAIThankYouNoteButtonShown,
            products = products(raw, images, format),
            customAmounts = raw.feeLines.map { customAmount(it, format) },
            shippingLines = shippingLines.map { shippingLine(it, format) },
            refundedItems = refundedItems(raw.orderRefunds, format),
            wooShippingShipments = raw.wooShippingShipments.mapIndexed { index, shipment ->
                wooShippingShipment(shipment, index, raw.wooShippingShipments.size)
            },
            legacyShippingLabels = raw.shippingLabels.mapIndexed { index, label ->
                shippingLabel(label, index, images, format)
            },
            otherAdditionalCheckoutFields = checkoutFields?.other.orEmpty(),
            payment = paymentUiMapper.map(
                order = order,
                refunds = raw.orderRefunds,
                receiptButtonStatus = viewState.orderInfo?.receiptButtonStatus
                    ?: OrderDetailViewState.ReceiptButtonStatus.Hidden,
                format = format,
            ),
            customer = customer(order, viewState.orderInfo?.isVirtualOrder == true, checkoutFields),
            subscriptions = raw.subscriptions.map { subscription(it) },
            giftCards = order.giftCards.map { giftCard(it, order.currency) },
            shipmentTrackings = shipmentTrackings(raw),
            attribution = attribution(raw.orderAttributionInfo),
            orderNotes = OrderDetailNotesUiState(groups = noteGroups(raw.orderNotes)),
        )
    }

    private fun header(order: Order) = OrderDetailHeaderUiState(
        dateTimeSubtitle = "${dateFormatter.formatMediumDate(order.dateCreated)}, " +
            dateFormatter.formatTime(order.dateCreated),
        billingName = order.getBillingName(resourceProvider.getString(R.string.orderdetail_customer_name_default)),
        isPosOrder = order.salesChannel == Order.SalesChannel.POS,
    )

    private fun customAmount(feeLine: Order.FeeLine, format: (BigDecimal) -> String) = OrderDetailCustomAmountUi(
        id = feeLine.id,
        name = feeLine.name.orEmpty(),
        formattedTotal = format(feeLine.total),
    )

    private fun shippingLine(details: ShippingLineDetails, format: (BigDecimal) -> String) =
        OrderDetailShippingLineUi(
            id = details.id,
            name = details.name,
            methodName = details.shippingMethod?.title,
            formattedTotal = format(details.amount),
        )

    private fun giftCard(giftCard: GiftCardSummary, currency: String) = OrderDetailGiftCardUi(
        code = giftCard.code,
        formattedUsedAmount = resourceProvider.getString(
            R.string.negative_currency,
            currencyFormatter.formatCurrency(
                amount = giftCard.used,
                currencyCode = currency,
                applyDecimalFormatting = true,
            ),
        ),
    )

    private fun shipmentTrackings(raw: OrderDetailRawUiInput): OrderDetailShipmentTrackingUiState? {
        if (raw.viewState.isShipmentTrackingAvailable != true) return null
        return OrderDetailShipmentTrackingUiState(
            items = raw.shipmentTrackings.map {
                OrderDetailShipmentTrackingItemUi(
                    remoteTrackingId = it.remoteTrackingId,
                    provider = it.trackingProvider,
                    trackingNumber = it.trackingNumber,
                    formattedDateShipped = formatShipmentDate(it.dateShipped),
                    trackingLink = it.trackingLink,
                )
            },
        )
    }

    private fun products(
        raw: OrderDetailRawUiInput,
        images: Map<Long, String>,
        format: (BigDecimal) -> String,
    ): OrderDetailProductsUiState? {
        if (raw.viewState.isProductListVisible != true || raw.productList.isEmpty()) return null
        return OrderDetailProductsUiState(
            sectionTitle = resourceProvider.getQuantityString(
                quantity = raw.productList.size,
                default = R.string.orderdetail_product_multiple_uppercase,
                one = R.string.orderdetail_product_uppercase,
            ),
            items = raw.productList.map { product ->
                when (product) {
                    is OrderProduct.GroupedProductItem -> OrderDetailProductRowUi.Grouped(
                        parent = productItem(
                            item = product.product,
                            hasAddons = product.product.itemId in raw.addonProductItemIds,
                            images = images,
                            format = format,
                        ),
                        children = product.children.map { productItem(it.product, hasAddons = false, images, format) },
                        formattedGroupTotal = format(product.groupedProductTotal),
                    )
                    is OrderProduct.ProductItem -> OrderDetailProductRowUi.Simple(
                        productItem(product.product, product.product.itemId in raw.addonProductItemIds, images, format)
                    )
                }
            },
            isMarkOrderCompleteVisible = raw.viewState.isMarkOrderCompleteButtonVisible == true,
            isCreateShippingLabelVisible = raw.viewState.isCreateShippingLabelButtonVisible == true,
            isProductMenuVisible = raw.viewState.isProductListMenuVisible == true,
        )
    }

    private fun productItem(
        item: Order.Item,
        hasAddons: Boolean,
        images: Map<Long, String>,
        format: (BigDecimal) -> String,
    ) = OrderDetailProductItemUi(
        itemId = item.itemId,
        productId = item.productId,
        variationId = item.variationId,
        uniqueId = item.uniqueId,
        isVariation = item.isVariation,
        name = item.name,
        formattedUnitPrice = format(item.price),
        formattedTotal = format(item.total),
        quantityAndPriceText = resourceProvider.getString(
            R.string.orderdetail_product_lineitem_quantity_and_price,
            item.quantity.formatToString(),
            format(item.price),
        ),
        skuText = item.sku.takeIf { it.isNotEmpty() }?.let {
            resourceProvider.getString(R.string.orderdetail_product_lineitem_sku_value, it)
        },
        attributesText = item.displayableAttributes.joinToString(separator = "\n") {
            resourceProvider.getString(R.string.orderdetail_product_lineitem_attribute, it.key, it.value)
        },
        hasAddons = hasAddons,
        isZeroTotal = item.total isEqualTo BigDecimal.ZERO,
        imageUrl = images[item.uniqueId],
    )

    private fun refundedItems(
        refunds: List<Refund>,
        format: (BigDecimal) -> String,
    ): OrderDetailRefundsCardUiState? {
        val refundedProductsCount = refunds.sumOf { refund -> refund.items.sumOf { it.quantity } }
        val refundedShippingLines = refunds.getRefundedShippingLines()
        if (refundedProductsCount <= 0 && refundedShippingLines.isEmpty()) return null
        return OrderDetailRefundsCardUiState(
            title = resourceProvider.getString(
                if (refundedShippingLines.isEmpty()) {
                    R.string.order_refunds_refund_info_title
                } else {
                    R.string.order_refunds_refunded_items
                }
            ),
            refundedProductsText = if (refundedProductsCount > 0) {
                resourceProvider.getQuantityString(
                    quantity = refundedProductsCount,
                    default = R.string.order_refunds_refund_info_description_many,
                    one = R.string.order_refunds_refund_info_description_one,
                )
            } else {
                null
            },
            refundedShippingLines = refundedShippingLines.map {
                OrderDetailRefundedShippingLineUi(
                    methodTitle = it.methodTitle,
                    formattedAmount = format(-it.total),
                )
            },
        )
    }

    private fun wooShippingShipment(
        shipment: ShipmentUIModel,
        index: Int,
        count: Int,
    ) = OrderDetailWooShippingShipmentUi(
        localId = shipment.localId,
        position = index,
        count = count,
        purchased = shipment.label?.isPurchased == true,
        refunded = shipment.label?.refund != null,
        itemsCountText = resourceProvider.getQuantityString(
            quantity = shipment.items.size,
            default = R.string.orderdetail_shipping_label_shipment_items_multiple,
            one = R.string.orderdetail_shipping_label_shipment_items_one,
        ),
        items = shipment.items.map {
            OrderDetailWooShippingItemUi(
                title = it.title,
                quantity = it.quantity.toInt().toString(),
                imageUrl = it.imageUrl,
            )
        },
        labelId = shipment.label?.labelId,
        trackingNumber = shipment.label?.tracking.orEmpty(),
        trackingLink = shipment.label?.trackingLink.orEmpty(),
    )

    private fun shippingLabel(
        label: ShippingLabelModel,
        index: Int,
        images: Map<Long, String>,
        format: (BigDecimal) -> String,
    ): OrderDetailShippingLabelUi {
        val products = label.products.map { productItem(it, hasAddons = false, images, format) }
        if (label.labelId == 0L) {
            return OrderDetailShippingLabelUi.UnpackagedProducts(
                headerTitle = resourceProvider.getString(
                    R.string.orderdetail_shipping_label_unpackaged_products_header
                ),
                products = products,
            )
        }
        val refund = label.refund
        return OrderDetailShippingLabelUi.PurchasedLabel(
            labelId = label.labelId,
            packageTitle = resourceProvider.getString(
                R.string.orderdetail_shipping_label_item_header,
                index + 1,
            ),
            itemsCountText = resourceProvider.getQuantityString(
                quantity = products.size,
                default = R.string.shipping_label_package_details_items_count_many,
                one = R.string.shipping_label_package_details_items_count_one,
            ),
            products = products,
            originAddress = label.originAddress?.getFullAddress(),
            destinationAddress = label.destinationAddress?.getFullAddress(),
            packageName = label.packageName,
            carrierInfo = resourceProvider.getString(
                R.string.orderdetail_shipping_label_carrier_info,
                label.serviceName,
                format(label.rate),
            ),
            trackingState = if (refund == null) {
                OrderDetailShippingLabelTrackingUi.Active(
                    trackingNumber = label.tracking,
                    trackingLink = label.trackingLink,
                )
            } else {
                OrderDetailShippingLabelTrackingUi.Refunded(
                    title = resourceProvider.getString(
                        R.string.orderdetail_shipping_label_refund_title,
                        label.serviceName,
                    ),
                    subtitle = resourceProvider.getString(
                        R.string.orderdetail_shipping_label_refund_subtitle,
                        format(label.rate),
                        refund.requestDate?.formatToLocalizedMediumWithTime() ?: "",
                    ),
                )
            },
            hasCommercialInvoice = label.commercialInvoiceUrl.isNotNullOrEmpty(),
        )
    }

    private fun customer(
        order: Order,
        isVirtualOrder: Boolean,
        checkoutFields: AdditionalCheckoutFields?,
    ) = OrderDetailCustomerUiState(
        billingAddress = order.formatBillingInformationForDisplay(),
        shippingAddress = order.formatShippingInformationForDisplay(),
        isVirtualOrder = isVirtualOrder,
        shippingMethodTitle = order.shippingMethods.firstOrNull()?.title,
        formattedCustomerNote = order.customerNote.takeIf { it.isNotEmpty() }?.let {
            resourceProvider.getString(R.string.orderdetail_customer_note, it)
        },
        email = order.billingAddress.email,
        formattedPhone = PhoneUtils.formatPhone(order.billingAddress.phone),
        rawPhone = order.billingAddress.phone,
        billingCheckoutFields = checkoutFields?.billing.orEmpty(),
        shippingCheckoutFields = checkoutFields?.shipping.orEmpty(),
        hasCustomerId = (order.customer?.customerId ?: 0L) > 0L,
    )

    private fun subscription(subscription: Subscription) = OrderDetailSubscriptionUi(
        id = subscription.id,
        title = resourceProvider.getString(R.string.subscription_id, subscription.id),
        status = subscription.status,
        formattedStartDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(subscription.startDate),
        formattedEndDate = subscription.endDate?.let {
            resourceProvider.getString(
                R.string.subscription_end_date,
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(it),
            )
        },
        formattedTotalWithPeriod = resourceProvider.getString(
            R.string.subscription_total,
            currencyFormatter.formatCurrency(
                amount = subscription.total,
                currencyCode = subscription.currency,
                applyDecimalFormatting = true,
            ),
            subscription.billingPeriod.formatWithInterval(resourceProvider, subscription.billingInterval),
        ),
    )

    private fun attribution(info: OrderAttributionInfo?): OrderDetailAttributionUiState? {
        if (info == null) return null
        return OrderDetailAttributionUiState(
            originLabel = attributionOriginLabel(info.origin),
            sourceType = info.sourceType,
            campaign = info.campaign,
            source = info.source,
            medium = info.medium,
            deviceType = info.deviceType,
            sessionPageViews = info.sessionPageViews,
        )
    }

    private fun attributionOriginLabel(origin: OrderAttributionOrigin): String {
        val unknownSource = resourceProvider.getString(R.string.order_detail_attribution_unknown_origin)
        return when (origin) {
            is OrderAttributionOrigin.Utm -> resourceProvider.getString(
                R.string.order_detail_attribution_utm_origin,
                origin.source ?: unknownSource,
            )
            is OrderAttributionOrigin.Referral -> resourceProvider.getString(
                R.string.order_detail_attribution_referral_origin,
                origin.source ?: unknownSource,
            )
            is OrderAttributionOrigin.Organic -> resourceProvider.getString(
                R.string.order_detail_attribution_organic_origin,
                origin.source ?: unknownSource,
            )
            OrderAttributionOrigin.Direct -> resourceProvider.getString(R.string.order_detail_attribution_direct_origin)
            OrderAttributionOrigin.Admin -> resourceProvider.getString(R.string.order_detail_attribution_admin_origin)
            OrderAttributionOrigin.Mobile -> resourceProvider.getString(R.string.order_detail_attribution_mobile_origin)
            OrderAttributionOrigin.Unknown -> unknownSource
        }
    }

    private fun noteGroups(notes: List<OrderNote>): List<OrderDetailNoteGroupUi> =
        notes.groupBy(
            keySelector = { dateFormatter.formatMediumDate(it.dateCreated) },
            valueTransform = { noteUi(it) },
        ).map { (dateHeader, groupNotes) -> OrderDetailNoteGroupUi(dateHeader, groupNotes) }

    private fun noteUi(note: OrderNote): OrderDetailNoteUi {
        val time = dateFormatter.formatTime(note.dateCreated)
        val type = when {
            note.isCustomerNote -> OrderDetailNoteType.Customer
            note.isSystemNote -> OrderDetailNoteType.System
            else -> OrderDetailNoteType.Private
        }
        val typeLabel = resourceProvider.getString(
            when (type) {
                OrderDetailNoteType.Customer -> R.string.orderdetail_note_public
                OrderDetailNoteType.System -> R.string.orderdetail_note_system
                OrderDetailNoteType.Private -> R.string.orderdetail_note_private
            }
        )
        return OrderDetailNoteUi(
            id = note.remoteNoteId,
            header = if (note.isSystemNote) {
                "$time ($typeLabel)"
            } else {
                "$time - ${note.author} ($typeLabel)"
            },
            noteHtml = note.note,
            type = type,
        )
    }

    // Shipment dates are YYYY-MM-DD, parsed in the device time zone so they don't shift across midnight.
    private fun formatShipmentDate(dateShipped: String): String {
        val parts = dateShipped.split("-").takeIf { it.size == SHIPMENT_DATE_PARTS } ?: return ""
        val (year, month, day) = parts.mapNotNull { it.toIntOrNull() }
            .takeIf { it.size == SHIPMENT_DATE_PARTS } ?: return ""
        return dateFormatter.formatLongDate(GregorianCalendar(year, month - 1, day).time)
    }

    private companion object {
        const val SHIPMENT_DATE_PARTS = 3
    }
}
