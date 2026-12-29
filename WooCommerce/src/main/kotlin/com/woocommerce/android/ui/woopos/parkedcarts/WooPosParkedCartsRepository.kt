package com.woocommerce.android.ui.woopos.parkedcarts

import com.woocommerce.android.model.Order
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.home.totals.WooPosTotalsRepository
import com.woocommerce.android.ui.woopos.scantopay.WooPosScanToPayRepository
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.WCMetaDataValue
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.order.OrderRestClient
import org.wordpress.android.fluxc.store.OrderUpdateStore
import org.wordpress.android.fluxc.store.WCOrderStore.OrderErrorType
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosParkedCartsRepository @Inject constructor(
    private val selectedSite: SelectedSite,
    private val totalsRepository: WooPosTotalsRepository,
    private val scanToPayRepository: WooPosScanToPayRepository,
    private val orderRestClient: OrderRestClient,
    private val orderUpdateStore: OrderUpdateStore,
    private val clock: Clock,
) {
    private val _parkedCount = MutableStateFlow<Int?>(null)
    val parkedCount: StateFlow<Int?> = _parkedCount.asStateFlow()

    private val _removingCartIds = MutableStateFlow<Set<Long>>(emptySet())

    /** Carts whose resume is being finished on the store: they can't be resumed or deleted again until it ends. */
    val removingCartIds: StateFlow<Set<Long>> = _removingCartIds.asStateFlow()

    fun markRemoving(orderId: Long) {
        _removingCartIds.update { it + orderId }
    }

    fun unmarkRemoving(orderId: Long) {
        _removingCartIds.update { it - orderId }
    }

    suspend fun park(request: WooPosParkCartRequest, name: String?): Result<Unit> {
        val site = selectedSite.getOrNull() ?: return Result.failure(SelectedSite.SelectedSiteResetException())

        // A held order that cannot be re-read is treated as neither paid nor pending
        val heldOrder = request.heldOrder?.let { scanToPayRepository.fetchOrderSnapshot(it.id) }
        if (heldOrder?.isOrderPaid == true) {
            return Result.failure(HeldOrderPaidException())
        }

        // One request creates the order already parked, so a failure leaves no half-parked order behind
        totalsRepository.createOrderFromCartItems(
            itemClickedDataList = request.items,
            status = Order.Status.Custom(PARKED_CART_STATUS),
            metaData = parkedCartMeta(request.snapshot, name),
        ).onFailure {
            WooLog.e(T.POS, "Parked carts: creating the parked order failed - ${it.message}")
            return Result.failure(it)
        }

        if (heldOrder?.status == Order.Status.Pending) {
            trashHeldOrder(site, heldOrder.id)
        }
        _parkedCount.update { count -> count?.plus(1) }
        return Result.success(Unit)
    }

    suspend fun loadParkedCarts(): Result<List<WooPosParkedCart>> {
        val site = selectedSite.getOrNull() ?: return Result.failure(SelectedSite.SelectedSiteResetException())
        val payload = orderRestClient.fetchOrders(
            site = site,
            count = PAGE_SIZE,
            page = 1,
            orderBy = OrderRestClient.OrderBy.DATE,
            sortOrder = OrderRestClient.SortOrder.DESCENDING,
            statusFilter = PARKED_CART_STATUS,
            createdVia = POS_CREATED_VIA,
        )
        if (payload.isError) {
            return Result.failure(Exception("[${payload.error.type}] ${payload.error.message}"))
        }
        // Parsing up to a page of line items and snapshots is too much work for the main thread
        val carts = withContext(Dispatchers.Default) {
            payload.ordersWithMeta
                .mapNotNull { (order, meta) -> WooPosParkedCart.from(order, meta) }
                .sortedByDescending { it.parkedAt }
        }
        _parkedCount.value = carts.size
        return Result.success(carts)
    }

    suspend fun checkStillParked(orderId: Long): Result<Boolean> {
        val site = selectedSite.getOrNull() ?: return Result.failure(SelectedSite.SelectedSiteResetException())
        val payload = orderRestClient.fetchSingleOrder(site, orderId)
        if (payload.isError) {
            val error = payload.error
            val isGone = error.type == OrderErrorType.INVALID_ID ||
                isOrderNotFound(error.networkError?.type, error.networkError?.errorCode)
            return if (isGone) Result.success(false) else Result.failure(Exception("[${error.type}] ${error.message}"))
        }
        val (order, meta) = payload.orderWithMeta
        return Result.success(WooPosParkedCart.from(order, meta) != null)
    }

    /**
     * Deletes the parked cart only if its order is still one, as it may have been resumed or paid on another device
     * since the list loaded. An order that is no longer parked leaves the count like a deleted one.
     */
    suspend fun deleteIfStillParked(orderId: Long): Result<DeleteOutcome> {
        val stillParked = checkStillParked(orderId).getOrElse { return Result.failure(it) }
        if (!stillParked) {
            onNoLongerParked()
            return Result.success(DeleteOutcome.NO_LONGER_PARKED)
        }
        return delete(orderId)
    }

    /** An order that is already gone counts as removed, as another device resumed or deleted it first. */
    suspend fun delete(orderId: Long): Result<DeleteOutcome> {
        val site = selectedSite.getOrNull() ?: return Result.failure(SelectedSite.SelectedSiteResetException())
        val result = orderUpdateStore.deleteOrder(site, orderId, trash = false)
        val error = result.error
        if (error != null && !isOrderNotFound(error.original, error.apiErrorCode)) {
            return Result.failure(Exception("[${error.type}] ${error.message}"))
        }
        decrementCount()
        return Result.success(if (error == null) DeleteOutcome.DELETED else DeleteOutcome.NO_LONGER_PARKED)
    }

    /** The order left the parked carts elsewhere, so the count drops as if it was deleted here. */
    fun onNoLongerParked() = decrementCount()

    // Direct REST reports a missing order as HTTP 404. The Jetpack tunnel may wrap it in another status, so only
    // WooCommerce's error code says the order is gone.
    private fun isOrderNotFound(type: GenericErrorType?, apiErrorCode: String?) =
        type == GenericErrorType.NOT_FOUND || apiErrorCode == ORDER_INVALID_ID_CODE

    private fun decrementCount() {
        _parkedCount.update { count -> count?.let { (it - 1).coerceAtLeast(0) } }
    }

    private fun parkedCartMeta(snapshot: WooPosParkedCartSnapshot, name: String?): List<WCMetaData> {
        val parkedAt = DateTimeFormatter.ISO_INSTANT.format(Instant.now(clock).truncatedTo(ChronoUnit.SECONDS))
        return listOfNotNull(
            stringMeta(WooPosParkedCartMetaKey.PARKED, "1"),
            name?.trim()?.takeIf { it.isNotEmpty() }?.let { stringMeta(WooPosParkedCartMetaKey.NAME, it) },
            stringMeta(WooPosParkedCartMetaKey.PARKED_AT, parkedAt),
            stringMeta(WooPosParkedCartMetaKey.CART, snapshot.encode()),
        )
    }

    // The String constructor of WCMetaData parses the value as JSON, which would send the cart as an object and "1"
    // as a number. iOS sends and reads every value as a string.
    private fun stringMeta(key: String, value: String) =
        WCMetaData(id = 0L, key = key, value = WCMetaDataValue.StringValue(value))

    private suspend fun trashHeldOrder(site: SiteModel, orderId: Long) {
        val result = orderUpdateStore.deleteOrder(site, orderId, trash = true)
        if (result.isError) {
            WooLog.e(T.POS, "Parked carts: trashing the held Scan to Pay order failed - ${result.error.message}")
        }
    }

    class HeldOrderPaidException : Exception("The held order is already paid")

    enum class DeleteOutcome { DELETED, NO_LONGER_PARKED }

    private companion object {
        const val PAGE_SIZE = 100
        const val POS_CREATED_VIA = "pos-rest-api"
        const val ORDER_INVALID_ID_CODE = "woocommerce_rest_shop_order_invalid_id"
    }
}
