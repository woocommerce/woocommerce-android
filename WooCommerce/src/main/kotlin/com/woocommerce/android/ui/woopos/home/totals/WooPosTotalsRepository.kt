package com.woocommerce.android.ui.woopos.home.totals

import com.woocommerce.android.model.Coupon
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.OrderMapper
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.coupons.CouponRepository
import com.woocommerce.android.ui.orders.creation.OrderCreateEditRepository
import com.woocommerce.android.ui.orders.creation.OrderCreationSource
import com.woocommerce.android.ui.woopos.common.data.WooPosGetProductById
import com.woocommerce.android.ui.woopos.common.data.WooPosGetVariationById
import com.woocommerce.android.ui.woopos.common.data.WooPosVariationMapper
import com.woocommerce.android.ui.woopos.common.data.getName
import com.woocommerce.android.ui.woopos.common.data.getNameForPOS
import com.woocommerce.android.ui.woopos.home.items.WooPosItemsViewModel
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.store.WCOrderStore
import java.math.BigDecimal
import java.util.Date
import javax.inject.Inject

class WooPosTotalsRepository @Inject constructor(
    private val orderCreateEditRepository: OrderCreateEditRepository,
    private val dateUtils: DateUtils,
    private val getProductById: WooPosGetProductById,
    private val getVariationById: WooPosGetVariationById,
    private val orderStore: WCOrderStore,
    private val selectedSite: SelectedSite,
    private val orderMapper: OrderMapper,
    private val resourceProvider: ResourceProvider,
    private val variationMapper: WooPosVariationMapper,
    private val couponRepository: CouponRepository,
) {
    private var orderCreationJob: Deferred<Result<Order>>? = null

    suspend fun createOrderFromCartItems(
        itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData>
    ): Result<Order> {
        check(itemClickedDataList.map { it.id }.isNotEmpty()) { "List of IDs is empty" }

        orderCreationJob?.cancel()

        return withContext(IO) {
            check(itemClickedDataList.all { it.id >= 0 }) { "Invalid item ID" }
            val job = async {
                val order = createOrder(itemClickedDataList)
                orderCreateEditRepository.createOrUpdateOrder(order, source = OrderCreationSource.POINT_OF_SALE)
            }
            orderCreationJob = job
            job.await()
        }
    }

    /**
     * Creates an order for the cart with [status] and [metaData] in a single request. Unlike the checkout order, it
     * does not replace an order creation in progress.
     */
    suspend fun createOrderFromCartItems(
        itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData>,
        status: Order.Status,
        metaData: List<WCMetaData>,
    ): Result<Order> {
        check(itemClickedDataList.isNotEmpty()) { "List of IDs is empty" }

        return withContext(IO) {
            check(itemClickedDataList.all { it.id >= 0 }) { "Invalid item ID" }
            val order = createOrder(itemClickedDataList).copy(status = status)
            orderCreateEditRepository.createOrderWithMetaData(
                order,
                source = OrderCreationSource.POINT_OF_SALE,
                metaData = metaData,
            )
        }
    }

    private suspend fun createOrder(itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData>): Order {
        val products = itemClickedDataList.filterIsInstance<WooPosItemsViewModel.ItemClickedData.Product>()
        val coupons = itemClickedDataList.filterIsInstance<WooPosItemsViewModel.ItemClickedData.Coupon>()
        val customAmounts = itemClickedDataList.filterIsInstance<WooPosItemsViewModel.ItemClickedData.CustomAmount>()
        return Order.getEmptyOrder(
            dateCreated = dateUtils.getCurrentDateInSiteTimeZone() ?: Date(),
            dateModified = dateUtils.getCurrentDateInSiteTimeZone() ?: Date()
        ).copy(
            status = Order.Status.Custom(Order.Status.AUTO_DRAFT),
            items = createProductItems(products),
            couponLines = createCouponLines(coupons),
            feesLines = createFeeLines(customAmounts),
        )
    }

    private fun createFeeLines(
        customAmounts: List<WooPosItemsViewModel.ItemClickedData.CustomAmount>
    ): List<Order.FeeLine> {
        return customAmounts.map { customAmount ->
            Order.FeeLine.EMPTY.copy(
                name = customAmount.name,
                total = customAmount.amount,
                totalTax = BigDecimal.ZERO,
                taxStatus = if (customAmount.isTaxable) {
                    Order.FeeLine.FeeLineTaxStatus.TAXABLE
                } else {
                    Order.FeeLine.FeeLineTaxStatus.NONE
                },
                taxes = emptyList(),
            )
        }
    }

    private suspend fun createProductItems(
        itemClickedDataList: List<WooPosItemsViewModel.ItemClickedData.Product>
    ): List<Order.Item> {
        return itemClickedDataList
            .groupingBy { it.id }
            .eachCount()
            .mapNotNull { (id, quantity) ->
                val itemData = requireNotNull(itemClickedDataList.find { it.id == id }) {
                    "Item with id $id missing from itemClickedDataList after grouping"
                }
                when (itemData) {
                    is WooPosItemsViewModel.ItemClickedData.Product.Simple -> createSimpleProductOrderItem(
                        quantity,
                        itemData
                    )
                    is WooPosItemsViewModel.ItemClickedData.Product.Variation -> createVariationOrderItem(
                        quantity,
                        itemData
                    )
                }
            }
    }

    private fun createCouponLines(coupons: List<WooPosItemsViewModel.ItemClickedData.Coupon>): List<Order.CouponLine> {
        return coupons.map { item ->
            Order.CouponLine(
                id = item.id,
                code = item.couponCode,
            )
        }
    }

    private suspend fun createSimpleProductOrderItem(
        quantity: Int,
        itemData: WooPosItemsViewModel.ItemClickedData.Product.Simple
    ): Order.Item? {
        val productResult = getProductById(itemData.id) ?: return null
        return Order.Item.EMPTY.copy(
            itemId = 0L,
            productId = itemData.id,
            variationId = 0L,
            quantity = quantity.toFloat(),
            total = EMPTY_TOTALS_SUBTOTAL_VALUE,
            subtotal = EMPTY_TOTALS_SUBTOTAL_VALUE,
            attributesList = emptyList(),
            name = productResult.name,
        )
    }

    private suspend fun createVariationOrderItem(
        quantity: Int,
        itemData: WooPosItemsViewModel.ItemClickedData.Product.Variation
    ): Order.Item? {
        val productResult = getProductById(itemData.productId)
        val variationResult = getVariationById(
            productId = itemData.productId,
            variationId = itemData.id
        )
        if (productResult == null || variationResult == null) return null
        variationResult.getNameForPOS(variationMapper, productResult, resourceProvider)
        return Order.Item.EMPTY.copy(
            itemId = 0L,
            productId = itemData.productId,
            variationId = variationResult.remoteVariationId,
            quantity = quantity.toFloat(),
            total = EMPTY_TOTALS_SUBTOTAL_VALUE,
            subtotal = EMPTY_TOTALS_SUBTOTAL_VALUE,
            attributesList = variationResult.attributes
                .filterNot { it.name.isNullOrEmpty() || it.option.isNullOrEmpty() }
                .map { Order.Item.Attribute(it.name!!, it.option!!) },
            name = variationResult.getName(variationMapper, productResult),
        )
    }

    suspend fun getCouponsByIds(couponIds: List<Long>): List<Coupon> = couponRepository.getCoupons(couponIds)

    suspend fun getOrderById(orderId: Long) = getOrderById(orderId, selectedSite.get())

    suspend fun getOrderById(orderId: Long, site: SiteModel) = withContext(IO) {
        orderStore.getOrderByIdAndSite(orderId, site)?.let {
            orderMapper.toAppModel(it)
        }
    }

    suspend fun fetchOrderById(orderId: Long): Order? = withContext(IO) {
        when (orderStore.fetchSingleOrder(selectedSite.get(), orderId).isError) {
            true -> null
            false -> getOrderById(orderId)
        }
    }

    private companion object {
        /**
         * This magic value used to indicate that we don't want to send subtotals and totals
         * And let the backend to calculate them.
         */
        val EMPTY_TOTALS_SUBTOTAL_VALUE = -Double.MAX_VALUE.toBigDecimal()
    }
}
