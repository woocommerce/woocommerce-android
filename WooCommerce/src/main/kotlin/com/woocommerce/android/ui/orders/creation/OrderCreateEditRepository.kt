package com.woocommerce.android.ui.orders.creation

import com.woocommerce.android.WooException
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.extensions.orNullIfEmpty
import com.woocommerce.android.extensions.semverCompareTo
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.Order.ShippingLine
import com.woocommerce.android.model.Order.Status.Companion.AUTO_DRAFT
import com.woocommerce.android.model.OrderAttributionOrigin
import com.woocommerce.android.model.OrderMapper
import com.woocommerce.android.model.WooPlugin
import com.woocommerce.android.notifications.push.NewOrderNotificationSuppressionCache
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.BillingAddress
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.ShippingAddress
import com.woocommerce.android.ui.orders.creation.taxes.TaxBasedOnSetting.StoreAddress
import com.woocommerce.android.ui.products.RefreshProductsSignal
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.WCOrderStatusModel
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.order.FeeLineTaxStatus
import org.wordpress.android.fluxc.model.order.UpdateOrderRequest
import org.wordpress.android.fluxc.model.taxes.TaxBasedOnSettingEntity
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.CoreOrderStatus
import org.wordpress.android.fluxc.store.OrderUpdateStore
import org.wordpress.android.fluxc.store.WCOrderStore
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.math.BigDecimal
import javax.inject.Inject
import org.wordpress.android.fluxc.model.order.CouponLine as WCCouponLine
import org.wordpress.android.fluxc.model.order.FeeLine as WCFeeLine
import org.wordpress.android.fluxc.model.order.ShippingLine as WCShippingLine

class OrderCreateEditRepository @Inject constructor(
    private val selectedSite: SelectedSite,
    private val orderStore: WCOrderStore,
    private val orderUpdateStore: OrderUpdateStore,
    private val orderMapper: OrderMapper,
    private val dispatchers: CoroutineDispatchers,
    private val wooCommerceStore: WooCommerceStore,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val listItemMapper: ListItemMapper,
    private val getWooVersion: GetWooCorePluginCachedVersion,
    private val isCurrencyQueryParamSupported: IsCurrencyQueryParamSupported,
    private val refreshProductsSignal: RefreshProductsSignal,
    private val newOrderNotificationSuppressionCache: NewOrderNotificationSuppressionCache,
) {
    suspend fun createOrUpdateOrder(order: Order, source: OrderCreationSource, giftCard: String = ""): Result<Order> =
        submitOrder(order, source, giftCard, metaData = null)

    /**
     * Creates [order] with [metaData] in the same request, so the order never exists without it.
     */
    suspend fun createOrderWithMetaData(
        order: Order,
        source: OrderCreationSource,
        metaData: List<WCMetaData>,
    ): Result<Order> {
        check(order.id == 0L) { "Only a new order can be created with meta data" }
        return submitOrder(order, source, giftCard = "", metaData = metaData)
    }

    private suspend fun createUpdateOrderRequest(
        order: Order,
        source: OrderCreationSource,
        giftCard: String,
        metaData: List<WCMetaData>?,
    ): UpdateOrderRequest {
        // Blank addresses are omitted to keep the ones in the store, unless the customer was removed from the order
        val sendBlankAddresses = order.id != 0L && order.customer?.customerId == 0L
        return UpdateOrderRequest(
            customerId = order.customer?.customerId,
            status = order.status.toDataModel(),
            lineItems = order.items.map { item -> listItemMapper.toRawListItem(item) },
            shippingAddress = order.shippingAddress
                .takeIf { sendBlankAddresses || it != Address.EMPTY }?.toShippingAddressModel(),
            billingAddress = order.billingAddress
                .takeIf { sendBlankAddresses || it != Address.EMPTY }?.toBillingAddressModel(),
            customerNote = order.customerNote,
            shippingLines = order.shippingLines.map { it.toDataModel() },
            feeLines = order.feesLines.map { it.toDataModel() },
            couponLines = order.couponLines.map { it.toDataModel() },
            createdVia = source.value,
            giftCard = giftCard.orNullIfEmpty(),
            metaData = metaData,
        )
    }

    private suspend fun submitOrder(
        order: Order,
        source: OrderCreationSource,
        giftCard: String,
        metaData: List<WCMetaData>?,
    ): Result<Order> {
        val request = createUpdateOrderRequest(order, source, giftCard, metaData)
        val previousStatusKey = if (order.id != 0L) {
            orderStore.getOrderByIdAndSite(order.id, selectedSite.get())?.status
        } else {
            null
        }
        val result = if (order.id == 0L) {
            orderUpdateStore.createOrder(
                site = selectedSite.get(),
                createOrderRequest = request,
                attributionSourceType = OrderAttributionOrigin.Mobile.SOURCE_TYPE_VALUE
            )
        } else {
            orderUpdateStore.updateOrder(
                site = selectedSite.get(),
                orderId = order.id,
                updateRequest = request,
                orderCurrency = order.currency.takeIf { isCurrencyQueryParamSupported() }
            )
        }

        return when {
            result.isError -> Result.failure(WooException(result.error))
            else -> {
                val updatedOrder = orderMapper.toAppModel(result.model!!)
                if (order.id == 0L) {
                    newOrderNotificationSuppressionCache.onOrderCreated(
                        siteId = selectedSite.get().siteId,
                        orderId = updatedOrder.id,
                        statusKey = updatedOrder.status.value,
                    )
                } else {
                    newOrderNotificationSuppressionCache.onOrderStatusChanged(
                        siteId = selectedSite.get().siteId,
                        orderId = updatedOrder.id,
                        previousStatusKey = previousStatusKey,
                        newStatusKey = updatedOrder.status.value,
                    )
                }
                // Creating/editing a non-draft order can change its products' stock server-side; refresh those rows.
                // Draft syncs (AUTO_DRAFT) don't affect stock, so skip the needless refresh.
                if (updatedOrder.status.value != AUTO_DRAFT) {
                    refreshProductsSignal.notifyProductsChanged(updatedOrder.getProductIds())
                }
                Result.success(updatedOrder)
            }
        }
    }

    suspend fun createSimplePaymentOrder(
        currentPrice: BigDecimal,
        customerNote: String? = null,
        isTaxable: Boolean = true
    ): Result<Order> {
        val status = if (isAutoDraftSupported()) {
            WCOrderStatusModel(statusKey = AUTO_DRAFT)
        } else {
            null
        }

        val result = orderUpdateStore.createSimplePayment(
            site = selectedSite.get(),
            amount = currentPrice.toString(),
            isTaxable = isTaxable,
            status = status,
            customerNote = customerNote
        )

        return when {
            result.isError -> {
                WooLog.e(T.ORDERS, "${result.error.type.name}: ${result.error.message}")
                analyticsTrackerWrapper.track(
                    AnalyticsEvent.PAYMENTS_FLOW_FAILED,
                    mapOf(
                        AnalyticsTracker.KEY_SOURCE to AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_SOURCE_AMOUNT,
                        AnalyticsTracker.KEY_FLOW to AnalyticsTracker.VALUE_SIMPLE_PAYMENTS_FLOW
                    )
                )
                Result.failure(WooException(result.error))
            }

            else -> Result.success(orderMapper.toAppModel(result.model!!))
        }
    }

    suspend fun deleteDraftOrder(order: Order) {
        // Make sure the request is not cancelled after leaving the screen
        withContext(NonCancellable) {
            WooLog.d(T.ORDERS, "Send a request to delete draft order")
            orderUpdateStore.deleteOrder(
                site = selectedSite.get(),
                orderId = order.id,
                trash = false
            ).let {
                when {
                    it.isError -> WooLog.w(
                        T.ORDERS,
                        "Deleting the order draft failed, error: ${it.error.message}"
                    )

                    else -> WooLog.d(T.ORDERS, "Draft order deleted successfully")
                }
            }
        }
    }

    suspend fun fetchTaxBasedOnSetting(): TaxBasedOnSetting? {
        return wooCommerceStore.fetchTaxBasedOnSettings(selectedSite.get()).model?.getTaxBasedOnSetting()
    }

    suspend fun getTaxBasedOnSetting(): TaxBasedOnSetting? {
        return wooCommerceStore.getTaxBasedOnSettings(selectedSite.get())?.getTaxBasedOnSetting()
    }

    suspend fun fetchOrderSupportedPlugins() =
        wooCommerceStore.getSitePlugins(
            site = selectedSite.get(),
            plugins = listOf(WooCommerceStore.WooPlugin.WOO_GIFT_CARDS)
        ).associateBy { it.name }
            .mapValues { (_, plugin) ->
                WooPlugin(
                    isInstalled = true,
                    isActive = plugin.isActive,
                    version = plugin.version
                )
            }

    private fun TaxBasedOnSettingEntity.getTaxBasedOnSetting() =
        when (selectedOption) {
            "shipping" -> ShippingAddress
            "billing" -> BillingAddress
            "base" -> StoreAddress
            else -> null
        }

    private var isAutoDraftSupported: Boolean? = null
    private suspend fun isAutoDraftSupported(): Boolean {
        isAutoDraftSupported?.let { return it }
        val version = withContext(dispatchers.io) { getWooVersion() ?: "0.0" }
        val isSupported = version.semverCompareTo(AUTO_DRAFT_SUPPORTED_VERSION) >= 0
        isAutoDraftSupported = isSupported
        return isSupported
    }

    private suspend fun Order.Status.toDataModel(): WCOrderStatusModel {
        val key = this.value
        return when {
            key == AUTO_DRAFT && isAutoDraftSupported() -> WCOrderStatusModel(statusKey = AUTO_DRAFT)
            // If AUTO_DRAFT is not supported, use PENDING state
            key == AUTO_DRAFT && isAutoDraftSupported().not() -> WCOrderStatusModel(
                statusKey = CoreOrderStatus.PENDING.value
            )
            else -> withContext(dispatchers.io) {
                // Currently this query will run on the current thread, so forcing the usage of IO dispatcher
                orderStore.getOrderStatusForSiteAndKey(selectedSite.get(), key)
                    ?: WCOrderStatusModel(statusKey = key, label = key)
            }
        }
    }

    private fun ShippingLine.toDataModel() = WCShippingLine(
        id = itemId.takeIf { it != 0L },
        methodId = methodId,
        methodTitle = methodTitle.takeIf { it.isNotEmpty() },
        total = total.toPlainString(),
        instanceId = instanceId
    )

    private fun Order.FeeLine.toDataModel() = WCFeeLine().also {
        it.id = id
        it.name = name
        it.total = total.toPlainString()
        it.taxStatus = when (taxStatus) {
            Order.FeeLine.FeeLineTaxStatus.TAXABLE -> FeeLineTaxStatus.Taxable
            Order.FeeLine.FeeLineTaxStatus.NONE -> FeeLineTaxStatus.None
            else -> FeeLineTaxStatus.None
        }
    }

    private fun Order.CouponLine.toDataModel() =
        WCCouponLine(code = code, id = null, discount = null, discountTax = null)

    companion object {
        const val AUTO_DRAFT_SUPPORTED_VERSION = "6.3.0"
    }
}

enum class OrderCreationSource(val value: String?) {
    STORE_MANAGEMENT(null),
    POINT_OF_SALE("pos-rest-api")
}
