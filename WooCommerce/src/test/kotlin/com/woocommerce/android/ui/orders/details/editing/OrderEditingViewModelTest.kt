package com.woocommerce.android.ui.orders.details.editing

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.model.Address
import com.woocommerce.android.tools.NetworkStatus
import com.woocommerce.android.ui.orders.OrderTestUtils
import com.woocommerce.android.ui.orders.details.OrderDetailRepository
import com.woocommerce.android.ui.orders.details.editing.address.testCountry
import com.woocommerce.android.ui.orders.details.editing.address.testState
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.store.WCOrderStore

@ExperimentalCoroutinesApi
class OrderEditingViewModelTest : BaseUnitTest() {
    private lateinit var sut: OrderEditingViewModel

    private val orderEditingRepository: OrderEditingRepository = mock()
    private val orderDetailRepository: OrderDetailRepository = mock {
        on { getOrderById(any()) } doReturn testOrder
    }
    private val networkStatus: NetworkStatus = mock {
        on { isConnected() } doReturn true
    }

    @Before
    fun setUp() {
        sut = createViewModel(
            SavedStateHandle().apply { set("orderId", 1L) }.apply { set("allOrderIds", LongArray(0)) }
        )
    }

    private fun createViewModel(savedState: SavedStateHandle) = OrderEditingViewModel(
        savedState,
        coroutinesTestRule.testDispatchers,
        orderDetailRepository,
        orderEditingRepository,
        networkStatus
    )

    @Test
    fun `when started, then order is loaded and OrderLoaded event is emitted`() =
        testBlocking {
            var orderLoadedEmitted = false

            sut.start()

            observeEvents { event ->
                if (event is OrderEditingViewModel.OrderLoaded) orderLoadedEmitted = true
            }

            assertThat(sut.isOrderLoaded).isTrue
            assertThat(sut.order).isEqualTo(testOrder)
            assertThat(orderLoadedEmitted).isTrue
        }

    @Test
    fun `given order not in database, when started, then OrderLoadFailed is emitted and no crash`() =
        testBlocking {
            orderDetailRepository.stub {
                on { getOrderById(any()) } doReturn null
            }
            var orderLoadFailedEmitted = false

            sut.start()

            observeEvents { event ->
                if (event is OrderEditingViewModel.OrderLoadFailed) orderLoadFailedEmitted = true
            }

            assertThat(orderLoadFailedEmitted).isTrue
            assertThat(sut.isOrderLoaded).isFalse
        }

    @Test
    fun `given two pane order id set before process death, when restored and started, then that order is loaded`() =
        testBlocking {
            // GIVEN
            val savedState = SavedStateHandle().apply { set("allOrderIds", LongArray(0)) }
            createViewModel(savedState).setOrderId(57L)

            // WHEN
            createViewModel(savedState).start()

            // THEN
            verify(orderDetailRepository).getOrderById(57L)
        }

    @Test
    fun `given order not loaded, when an update is requested, then nothing is dispatched`() =
        testBlocking {
            val dispatched = sut.updateShippingAddress(addressToUpdate)

            assertThat(dispatched).isFalse
            verify(orderEditingRepository, never()).updateOrderAddress(any(), any(), anyOrNull())
        }

    @Test
    fun `should replicate billing to shipping when toggle is activated`() =
        testBlocking {
            orderEditingRepository.stub {
                on {
                    updateBothOrderAddresses(any(), any(), any(), anyOrNull())
                } doReturn flowOf()
            }

            sut.apply {
                start()
                onReplicateAddressSwitchChanged(true)
                updateBillingAddress(addressToUpdate)
            }

            verify(orderEditingRepository)
                .updateBothOrderAddresses(
                    testOrder.id,
                    addressToUpdate.toShippingAddressModel(),
                    addressToUpdate.toBillingAddressModel("")
                )
        }

    @Test
    fun `should replicate shipping to billing when toggle is activated`() =
        testBlocking {
            orderEditingRepository.stub {
                on {
                    updateBothOrderAddresses(any(), any(), any(), anyOrNull())
                } doReturn flowOf()
            }

            sut.apply {
                start()
                onReplicateAddressSwitchChanged(true)
                updateShippingAddress(addressToUpdate)
            }

            verify(orderEditingRepository)
                .updateBothOrderAddresses(
                    testOrder.id,
                    addressToUpdate.toShippingAddressModel(),
                    addressToUpdate.toBillingAddressModel("")
                )
        }

    @Test
    fun `should NOT replicate shipping to billing when toggle is deactivated`() {
        var eventWasCalled = false

        sut.apply {
            start()
            onReplicateAddressSwitchChanged(false)
            updateShippingAddress(addressToUpdate)
        }

        observeEvents {
            eventWasCalled = when (it) {
                is OrderEditingViewModel.OrderEdited -> true
                else -> false
            }
        }

        assertThat(eventWasCalled).isFalse
    }

    @Test
    fun `should NOT replicate billing to shipping when toggle is deactivated`() {
        var eventWasCalled = false

        sut.apply {
            start()
            onReplicateAddressSwitchChanged(false)
            updateBillingAddress(addressToUpdate)
        }

        observeEvents {
            eventWasCalled = when (it) {
                is OrderEditingViewModel.OrderEdited -> true
                else -> false
            }
        }

        assertThat(eventWasCalled).isFalse
    }

    @Test
    fun `should replace email info with original one when empty`() =
        testBlocking {
            val originalOrder = testOrder.copy(
                customer = testOrder.customer!!.copy(
                    billingAddress = testOrder.customer.billingAddress.copy(email = "original@email.com")
                )
            )

            orderDetailRepository.stub {
                on { getOrderById(any()) } doReturn originalOrder
            }

            orderEditingRepository.stub {
                on {
                    updateBothOrderAddresses(any(), any(), any(), anyOrNull())
                } doReturn flowOf()
            }

            sut.apply {
                start()
                onReplicateAddressSwitchChanged(true)
                updateBillingAddress(addressToUpdate)
            }

            verify(orderEditingRepository)
                .updateBothOrderAddresses(
                    testOrder.id,
                    addressToUpdate.toShippingAddressModel(),
                    addressToUpdate.toBillingAddressModel("original@email.com")
                )
        }

    @Test
    fun `should execute updateBillingAddress only when connection is available`() {
        var eventWasCalled = false
        networkStatus.stub {
            on { isConnected() } doReturn false
        }

        sut.apply {
            start()
            updateBillingAddress(addressToUpdate)
        }

        observeEvents {
            eventWasCalled = when (it) {
                is OrderEditingViewModel.OrderEdited -> true
                else -> false
            }
        }

        assertThat(eventWasCalled).isFalse
    }

    @Test
    fun `should execute updateShippingAddress only when connection is available`() {
        var eventWasCalled = false
        networkStatus.stub {
            on { isConnected() } doReturn false
        }

        sut.apply {
            start()
            updateShippingAddress(addressToUpdate)
        }

        observeEvents {
            eventWasCalled = when (it) {
                is OrderEditingViewModel.OrderEdited -> true
                else -> false
            }
        }

        assertThat(eventWasCalled).isFalse
    }

    @Test
    fun `should execute updateCustomerOrderNote only when connection is available`() {
        var eventWasCalled = false
        networkStatus.stub {
            on { isConnected() } doReturn false
        }

        sut.apply {
            start()
            updateCustomerOrderNote("test note")
        }

        observeEvents {
            eventWasCalled = when (it) {
                is OrderEditingViewModel.OrderEdited -> true
                else -> false
            }
        }

        assertThat(eventWasCalled).isFalse
    }

    @Test
    fun `should emit success event if update was successful`() {
        var eventWasCalled = false
        orderEditingRepository.stub {
            on {
                updateOrderAddress(testOrder.id, addressToUpdate.toBillingAddressModel())
            } doReturn flowOf(
                WCOrderStore.UpdateOrderResult.OptimisticUpdateResult(
                    WCOrderStore.OnOrderChanged()
                )
            )
        }

        sut.apply {
            start()
            updateBillingAddress(addressToUpdate)
        }

        observeEvents { event ->
            eventWasCalled = true
            assertThat(event).isEqualTo(OrderEditingViewModel.OrderEdited)
        }

        assertThat(eventWasCalled).isTrue
    }

    @Test
    fun `given remote update succeeds, when note is updated, then OrderEdited is emitted for both the optimistic and remote results`() {
        val events = mutableListOf<MultiLiveEvent.Event>()
        orderEditingRepository.stub {
            on { updateCustomerOrderNote(testOrder.id, "test note") } doReturn flowOf(
                WCOrderStore.UpdateOrderResult.OptimisticUpdateResult(WCOrderStore.OnOrderChanged()),
                WCOrderStore.UpdateOrderResult.RemoteUpdateResult(WCOrderStore.OnOrderChanged())
            )
        }
        observeEvents { events.add(it) }

        sut.apply {
            start()
            updateCustomerOrderNote("test note")
        }

        assertThat(events.filterIsInstance<OrderEditingViewModel.OrderEdited>()).hasSize(2)
    }

    @Test
    fun `given remote update fails, when note is updated, then only the optimistic OrderEdited is emitted`() {
        val events = mutableListOf<MultiLiveEvent.Event>()
        orderEditingRepository.stub {
            on { updateCustomerOrderNote(testOrder.id, "test note") } doReturn flowOf(
                WCOrderStore.UpdateOrderResult.OptimisticUpdateResult(WCOrderStore.OnOrderChanged()),
                WCOrderStore.UpdateOrderResult.RemoteUpdateResult(
                    WCOrderStore.OnOrderChanged(orderError = WCOrderStore.OrderError())
                )
            )
        }
        observeEvents { events.add(it) }

        sut.apply {
            start()
            updateCustomerOrderNote("test note")
        }

        assertThat(events.filterIsInstance<OrderEditingViewModel.OrderEdited>()).hasSize(1)
        assertThat(events.last()).isInstanceOf(OrderEditingViewModel.OrderEditFailed::class.java)
    }

    @Test
    fun `should emit generic error event for errors other than empty billing mail error`() {
        orderEditingRepository.stub {
            on {
                updateOrderAddress(testOrder.id, addressToUpdate.toBillingAddressModel())
            } doReturn flowOf(
                WCOrderStore.UpdateOrderResult.RemoteUpdateResult(
                    WCOrderStore.OnOrderChanged(
                        orderError = WCOrderStore.OrderError(type = WCOrderStore.OrderErrorType.INVALID_RESPONSE)
                    )
                )
            )
        }

        sut.apply {
            start()
            updateBillingAddress(addressToUpdate)
        }

        observeEvents { event ->
            assertThat(event).isEqualTo(OrderEditingViewModel.OrderEditFailed(R.string.order_error_update_general))
        }
    }

    @Test
    fun `should emit empty mail failure if store returns empty billing mail error`() {
        orderEditingRepository.stub {
            on {
                updateOrderAddress(testOrder.id, addressToUpdate.toBillingAddressModel())
            } doReturn flowOf(
                WCOrderStore.UpdateOrderResult.RemoteUpdateResult(
                    WCOrderStore.OnOrderChanged(
                        orderError = WCOrderStore.OrderError(type = WCOrderStore.OrderErrorType.EMPTY_BILLING_EMAIL)
                    )
                )
            )
        }

        sut.apply {
            start()
            updateBillingAddress(addressToUpdate)
        }

        observeEvents { event ->
            assertThat(event).isEqualTo(OrderEditingViewModel.OrderEditFailed(R.string.order_error_update_empty_mail))
        }
    }

    private fun observeEvents(check: (MultiLiveEvent.Event) -> Unit) =
        sut.event.observeForever { check(it) }

    private companion object {
        val addressToUpdate = Address(
            company = "Automattic",
            firstName = "Joe",
            lastName = "Doe",
            phone = "123456789",
            country = testCountry,
            state = testState,
            address1 = "Address 1",
            address2 = "",
            city = "San Francisco",
            postcode = "12345",
            email = ""
        )

        val testOrder = OrderTestUtils.generateTestOrder()
    }

    @Test
    fun `given the account is kept, when an address is saved, then no customer ID is sent`() = testBlocking {
        givenAddressUpdatesSucceed()

        sut.start()
        sut.updateShippingAddress(addressToUpdate)

        verify(orderEditingRepository)
            .updateOrderAddress(testOrder.id, addressToUpdate.toShippingAddressModel(), customerId = null)
    }

    @Test
    fun `given the account was removed, when an address is saved, then customer ID 0 is sent with it`() = testBlocking {
        givenAddressUpdatesSucceed()

        sut.start()
        sut.updateShippingAddress(addressToUpdate, removeCustomerAccount = true)
        sut.updateBillingAddress(addressToUpdate, removeCustomerAccount = true)

        verify(orderEditingRepository)
            .updateOrderAddress(testOrder.id, addressToUpdate.toShippingAddressModel(), customerId = 0L)
        verify(orderEditingRepository)
            .updateOrderAddress(testOrder.id, addressToUpdate.toBillingAddressModel(), customerId = 0L)
    }

    @Test
    fun `given the account was removed, when both addresses are saved, then customer ID 0 is sent`() = testBlocking {
        givenAddressUpdatesSucceed()

        sut.start()
        sut.onReplicateAddressSwitchChanged(true)
        sut.updateShippingAddress(addressToUpdate, removeCustomerAccount = true)

        verify(orderEditingRepository).updateBothOrderAddresses(any(), any(), any(), eq(0L))
    }

    private suspend fun givenAddressUpdatesSucceed() {
        whenever(orderEditingRepository.updateOrderAddress(any(), any(), anyOrNull())).thenReturn(flowOf())
        whenever(orderEditingRepository.updateBothOrderAddresses(any(), any(), any(), anyOrNull())).thenReturn(flowOf())
    }
}
