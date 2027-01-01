package com.woocommerce.android.ui.orders.creation

import com.woocommerce.android.model.Order
import com.woocommerce.android.ui.orders.OrderTestUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Test
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@ExperimentalCoroutinesApi
class AutoSyncPriceModifierStrategyTest : SyncStrategyTest() {
    private val sut: AutoSyncPriceModifier = AutoSyncPriceModifier(createUpdateOrderUseCase)

    @Test
    fun `WHEN the user commits a change NOT affecting the price THEN the change is NOT submitted to the API`() =
        testBlocking {
            val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
                .launchIn(this)
            val change = order.copy(customerNote = "testing")
            orderDraftChanges.value = change
            advanceUntilIdle()
            verify(
                orderCreateEditRepository,
                times(0)
            ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
            job.cancel()
        }

    @Test
    fun `WHEN the user commits a price modifier change THEN the change is submitted to the API`() = testBlocking {
        val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
            .launchIn(this)
        val change = order.copy(items = OrderTestUtils.generateTestOrderItems())
        orderDraftChanges.value = change
        advanceUntilIdle()
        verify(
            orderCreateEditRepository,
            times(1)
        ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
        job.cancel()
    }

    @Test
    fun `WHEN the order is NOT changed by the user THEN the change is NOT submitted to the API`() = testBlocking {
        val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
            .launchIn(this)
        val change = order.copy(number = "12354")
        orderDraftChanges.value = change
        advanceUntilIdle()
        verify(
            orderCreateEditRepository,
            times(0)
        ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
        job.cancel()
    }

    @Test
    fun `WHEN the user commits a change in fee line tax status THEN the change is submitted to the API`() =
        testBlocking {
            val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
                .launchIn(this)
            val updatedFeeLines = order.feesLines.map {
                it.taxStatus = Order.FeeLine.FeeLineTaxStatus.TAXABLE
                it
            }
            val change = order.copy(feesLines = updatedFeeLines)
            orderDraftChanges.value = change
            advanceUntilIdle()
            verify(
                orderCreateEditRepository,
                times(1)
            ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
            job.cancel()
        }

    @Test
    fun `given the draft was emptied, when the same item is added again, then the change is submitted again`() =
        testBlocking {
            val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
                .launchIn(this)
            val change = order.copy(items = OrderTestUtils.generateTestOrderItems())
            orderDraftChanges.value = change
            advanceUntilIdle()
            orderDraftChanges.value = change.copy(
                items = emptyList(),
                feesLines = emptyList(),
                shippingLines = emptyList()
            )
            advanceUntilIdle()
            orderDraftChanges.value = change
            advanceUntilIdle()
            verify(
                orderCreateEditRepository,
                times(2)
            ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
            job.cancel()
        }

    @Test
    fun `given an order with an account, when only the account is removed, then the change is submitted`() = testBlocking {
        orderDraftChanges.value = order.copy(customer = Order.Customer.EMPTY.copy(customerId = 5L))
        val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
            .launchIn(this)
        advanceUntilIdle()
        val change = order.copy(customer = Order.Customer.EMPTY.copy(customerId = 0L))
        orderDraftChanges.value = change
        advanceUntilIdle()
        verify(
            orderCreateEditRepository,
            times(1)
        ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
        job.cancel()
    }

    @Test
    fun `given a removed account, when the store returns a guest order, then it is not submitted again`() = testBlocking {
        orderDraftChanges.value = order.copy(customer = Order.Customer.EMPTY.copy(customerId = 0L))
        val job = sut.syncOrderChanges(orderDraftChanges, retryTrigger)
            .launchIn(this)
        advanceUntilIdle()
        val change = order.copy(customer = Order.Customer.EMPTY)
        orderDraftChanges.value = change
        advanceUntilIdle()
        verify(
            orderCreateEditRepository,
            times(0)
        ).createOrUpdateOrder(change, source = OrderCreationSource.STORE_MANAGEMENT)
        job.cancel()
    }
}
