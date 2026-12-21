package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.util.getOrAwaitValue
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class OrderShippingViewModelTest : BaseUnitTest() {
    lateinit var viewModel: OrderShippingViewModel

    private val creationArgs
        get() = OrderShippingFragmentArgs(null, orderCurrency = "USD")

    private val editArgs
        get() = OrderShippingFragmentArgs(
            Order.ShippingLine(
                methodId = "other",
                total = BigDecimal.TEN,
                methodTitle = "Shipping"
            ),
            orderCurrency = "USD"
        )

    private val getShippingMethodById: GetShippingMethodById = mock()

    private val tracker: AnalyticsTrackerWrapper = mock()

    private val resourceProvider: ResourceProvider = mock {
        on { getString(R.string.order_creation_add_shipping_name_hint) } doReturn "Shipping"
    }

    private val zoneMethod = ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3", cost = BigDecimal(35))
    private val otherZoneMethod =
        ShippingMethod(id = "flat_rate", title = "Next day", instanceId = "5", cost = BigDecimal(50))
    private val noCostZoneMethod = ShippingMethod(id = "flat_rate", title = "Per item", instanceId = "6")
    private val flatRateType = ShippingMethod(id = "flat_rate", title = "Flat rate")

    fun setup(args: OrderShippingFragmentArgs) {
        viewModel = OrderShippingViewModel(
            savedStateHandle = args.toSavedStateHandle(),
            resourceProvider = resourceProvider,
            getShippingMethodById = getShippingMethodById,
            tracker = tracker
        )
    }

    private fun shippingState() = viewModel.viewState.value as OrderShippingViewModel.ViewState.ShippingState

    private fun saveAndGetUpdate(): ShippingUpdateResult {
        viewModel.onSaveChanges()
        return (viewModel.event.getOrAwaitValue() as UpdateShipping).shippingUpdate
    }

    private fun zoneLineArgs(total: BigDecimal = BigDecimal.TEN) = OrderShippingFragmentArgs(
        Order.ShippingLine(methodId = "flat_rate", total = total, methodTitle = "2-Day")
            .copy(itemId = 7L, instanceId = "3"),
        orderCurrency = "USD"
    )

    @Test
    fun `given this is creation flow, when the screen loads, make sure data is empty`() = testBlocking {
        setup(creationArgs)
        val viewState = viewModel.viewState.first()
        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingViewModel.ViewState.ShippingState::class.java)
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).name).isNull()
        assertThat(viewState.method).isNull()
        assertThat(viewState.amount).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(viewModel.isEditFlow).isFalse
    }

    @Test
    fun `given this is creation flow, when the screen loads, make sure order currency is populated`() = testBlocking {
        setup(creationArgs)

        val viewState = viewModel.viewState.first()

        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingViewModel.ViewState.ShippingState::class.java)
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).name).isNull()
        assertThat(viewState.orderCurrency).isEqualTo("USD")
    }

    @Test
    fun `given this is edit flow, when the screen loads, make sure order currency is populated`() = testBlocking {
        setup(editArgs)

        advanceTimeBy(1001)
        // When the screen load and
        val viewState = viewModel.viewState.value

        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingViewModel.ViewState.ShippingState::class.java)
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).name)
            .isEqualTo(editArgs.currentShippingLine?.methodTitle)
        assertThat(viewState.orderCurrency).isEqualTo("USD")
    }

    @Test
    fun `given this is edit flow, when the screen loads, make sure data matches the current shipping line`() = testBlocking {
        setup(editArgs)

        advanceTimeBy(1001)
        // When the screen load and
        val viewState = viewModel.viewState.value

        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingViewModel.ViewState.ShippingState::class.java)
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).name)
            .isEqualTo(editArgs.currentShippingLine?.methodTitle)
        assertThat(viewState.amount).isEqualByComparingTo(editArgs.currentShippingLine?.total)
        assertThat(viewModel.isEditFlow).isTrue
    }

    @Test
    fun `when editing the amount, then update the state`() {
        setup(creationArgs)
        viewModel.onAmountChanged(BigDecimal.TEN)

        val viewState = viewModel.viewState.value
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).amount)
            .isEqualByComparingTo(BigDecimal.TEN)
    }

    @Test
    fun `when editing name, then update the state`() {
        setup(creationArgs)
        val name = "shipping name"

        viewModel.onNameChanged(name)

        val viewState = viewModel.viewState.value
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).name)
            .isEqualTo(name)
    }

    @Test
    fun `when editing method, then update the state`() {
        setup(creationArgs)
        val selected = ShippingMethod(
            id = "other",
            title = "Other"
        )

        viewModel.onMethodSelected(selected)

        val viewState = viewModel.viewState.value
        assertThat((viewState as OrderShippingViewModel.ViewState.ShippingState).method)
            .isEqualTo(selected)
    }

    @Test
    fun `when editing method, then track the method selected`() {
        setup(creationArgs)
        val selected = ShippingMethod(
            id = "other",
            title = "Other"
        )

        viewModel.onMethodSelected(selected)

        verify(tracker).track(
            AnalyticsEvent.ORDER_SHIPPING_METHOD_SELECTED,
            mapOf(AnalyticsTracker.KEY_SHIPPING_METHOD to selected.id)
        )
    }

    @Test
    fun `when done button is clicked, then update shipping line data`() {
        setup(creationArgs)
        val amount = BigDecimal.TEN
        val name = "Shipping name"

        viewModel.onAmountChanged(amount)
        viewModel.onNameChanged(name)
        viewModel.onSaveChanges()

        val lastEvent = viewModel.event.getOrAwaitValue()
        assertThat(lastEvent).isInstanceOf(UpdateShipping::class.java)
        (lastEvent as UpdateShipping).let {
            assertThat(it.shippingUpdate.name).isEqualTo(name)
            assertThat(it.shippingUpdate.amount).isEqualByComparingTo(amount)
        }
    }

    @Test
    fun `given the edited line has an instance id, when only the amount changes, then save keeps the instance id`() =
        testBlocking {
            setup(zoneLineArgs())
            advanceTimeBy(1001)

            viewModel.onAmountChanged(BigDecimal(35))

            val update = saveAndGetUpdate()
            assertThat(update.id).isEqualTo(7L)
            assertThat(update.instanceId).isEqualTo("3")
            assertThat(update.amount).isEqualByComparingTo(BigDecimal(35))
        }

    @Test
    fun `when clicking on remove, then remove the shipping line`() {
        setup(editArgs)
        viewModel.onRemove()

        val lastEvent = viewModel.event.getOrAwaitValue()
        assertThat(lastEvent).isInstanceOf(RemoveShipping::class.java)
        assertThat((lastEvent as RemoveShipping).id).isEqualTo(editArgs.currentShippingLine?.itemId)
    }

    @Test
    fun `when a zone method is selected, then name, amount and instance id are filled from it`() {
        setup(creationArgs)

        viewModel.onMethodSelected(zoneMethod)

        val state = shippingState()
        assertThat(state.method).isEqualTo(zoneMethod)
        assertThat(state.name).isEqualTo("2-Day")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(35))
        assertThat(state.instanceId).isEqualTo("3")
        assertThat(saveAndGetUpdate().instanceId).isEqualTo("3")
    }

    @Test
    fun `when a zone method with a formula cost is selected, then the amount is kept`() {
        setup(creationArgs)
        viewModel.onAmountChanged(BigDecimal.TEN)

        viewModel.onMethodSelected(noCostZoneMethod)

        val state = shippingState()
        assertThat(state.name).isEqualTo("Per item")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.TEN)
        assertThat(state.instanceId).isEqualTo("6")
    }

    @Test
    fun `given the line has an instance id, when the screen loads, then the method is looked up by its instance id`() =
        testBlocking {
            whenever(getShippingMethodById("flat_rate", "3")).doReturn(zoneMethod)

            setup(zoneLineArgs())
            advanceTimeBy(1001)

            val state = shippingState()
            assertThat(state.method).isEqualTo(zoneMethod)
            assertThat(state.name).isEqualTo("2-Day")
            assertThat(state.amount).isEqualByComparingTo(BigDecimal.TEN)
            assertThat(state.isSaveChangesEnabled).isFalse()
        }

    @Test
    fun `given the line total is 40_50, when the amount changes to 40_5, then save stays disabled`() = testBlocking {
        whenever(getShippingMethodById("flat_rate", "3")).doReturn(zoneMethod)
        setup(zoneLineArgs(total = BigDecimal("40.50")))
        advanceTimeBy(1001)

        viewModel.onAmountChanged(BigDecimal("40.5"))

        assertThat(shippingState().isSaveChangesEnabled).isFalse()
    }

    @Test
    fun `given a zone method is selected, when select method is clicked, then the event carries its instance id`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)

        viewModel.onSelectMethod()

        assertThat(viewModel.event.getOrAwaitValue()).isEqualTo(
            SelectShippingMethod(currentMethodId = "flat_rate", currentInstanceId = "3")
        )
    }

    @Test
    fun `given a zone method filled name and amount, when a method type is selected, then name and amount are reset`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)

        viewModel.onMethodSelected(flatRateType)

        val state = shippingState()
        assertThat(state.method).isEqualTo(flatRateType)
        assertThat(state.name).isNull()
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(state.instanceId).isNull()
        assertThat(saveAndGetUpdate().instanceId).isNull()
    }

    @Test
    fun `given the name was edited after a zone method, when a method type is selected, then the name is kept and the amount is reset`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onNameChanged("Express")

        viewModel.onMethodSelected(flatRateType)

        val state = shippingState()
        assertThat(state.name).isEqualTo("Express")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `given the amount was edited after a zone method, when a method type is selected, then the amount is kept and the name is reset`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onAmountChanged(BigDecimal(12))

        viewModel.onMethodSelected(flatRateType)

        val state = shippingState()
        assertThat(state.name).isNull()
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(12))
    }

    @Test
    fun `given a zone method filled name and amount, when another zone method is selected, then both take the new method's values`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)

        viewModel.onMethodSelected(otherZoneMethod)

        val state = shippingState()
        assertThat(state.method).isEqualTo(otherZoneMethod)
        assertThat(state.name).isEqualTo("Next day")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(50))
        assertThat(state.instanceId).isEqualTo("5")
    }

    @Test
    fun `given the name was edited after a zone method, when another zone method is selected, then the name is kept`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onNameChanged("Express")

        viewModel.onMethodSelected(otherZoneMethod)

        val state = shippingState()
        assertThat(state.name).isEqualTo("Express")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(50))
        assertThat(state.instanceId).isEqualTo("5")
    }

    @Test
    fun `given a zone method filled the amount, when a zone method with a formula cost is selected, then the amount is reset to zero`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)

        viewModel.onMethodSelected(noCostZoneMethod)

        val state = shippingState()
        assertThat(state.name).isEqualTo("Per item")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `given the amount was edited after a zone method, when a zone method with a formula cost is selected, then the amount is kept`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onAmountChanged(BigDecimal(12))

        viewModel.onMethodSelected(noCostZoneMethod)

        assertThat(shippingState().amount).isEqualByComparingTo(BigDecimal(12))
    }

    @Test
    fun `given an empty-cost zone method left the amount at zero, when another zone method is selected, then the amount is filled`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onMethodSelected(noCostZoneMethod)

        viewModel.onMethodSelected(otherZoneMethod)

        val state = shippingState()
        assertThat(state.name).isEqualTo("Next day")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(50))
    }

    @Test
    fun `given the amount was edited after an empty-cost zone method, when another zone method is selected, then the amount is kept`() {
        setup(creationArgs)
        viewModel.onMethodSelected(noCostZoneMethod)
        viewModel.onAmountChanged(BigDecimal(12))

        viewModel.onMethodSelected(otherZoneMethod)

        assertThat(shippingState().amount).isEqualByComparingTo(BigDecimal(12))
    }

    @Test
    fun `given the amount was edited after an empty-cost zone method, when a method type is selected, then the amount is kept`() {
        setup(creationArgs)
        viewModel.onMethodSelected(noCostZoneMethod)
        viewModel.onAmountChanged(BigDecimal(12))

        viewModel.onMethodSelected(flatRateType)

        val state = shippingState()
        assertThat(state.name).isNull()
        assertThat(state.amount).isEqualByComparingTo(BigDecimal(12))
    }

    @Test
    fun `given an empty-cost zone method left the amount at zero, when a method type is selected, then name and amount are reset`() {
        setup(creationArgs)
        viewModel.onMethodSelected(noCostZoneMethod)

        viewModel.onMethodSelected(flatRateType)

        val state = shippingState()
        assertThat(state.name).isNull()
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(state.instanceId).isNull()
    }

    @Test
    fun `given an edited zone line, when a method type is selected, then name and amount are reset and the instance id is 0`() =
        testBlocking {
            whenever(getShippingMethodById("flat_rate", "3")).doReturn(zoneMethod)
            setup(zoneLineArgs(total = BigDecimal(35)))
            advanceTimeBy(1001)

            viewModel.onMethodSelected(flatRateType)

            val state = shippingState()
            assertThat(state.name).isNull()
            assertThat(state.amount).isEqualByComparingTo(BigDecimal.ZERO)
            assertThat(state.instanceId).isEqualTo(ShippingZonesRepository.NO_INSTANCE_ID)
            assertThat(state.isSaveChangesEnabled).isTrue()
            assertThat(saveAndGetUpdate().instanceId).isEqualTo(ShippingZonesRepository.NO_INSTANCE_ID)
        }

    @Test
    fun `given the zone cost is 35 and the amount is 35_00, when a method type is selected, then the amount is reset`() {
        setup(creationArgs)
        viewModel.onMethodSelected(zoneMethod)
        viewModel.onAmountChanged(BigDecimal("35.00"))

        viewModel.onMethodSelected(flatRateType)

        assertThat(shippingState().amount).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `given a method type was selected first, when another method type is selected, then name and amount are kept`() {
        setup(creationArgs)
        viewModel.onMethodSelected(flatRateType)
        viewModel.onNameChanged("Courier")
        viewModel.onAmountChanged(BigDecimal.TEN)

        viewModel.onMethodSelected(ShippingMethod(id = "other", title = "Other"))

        val state = shippingState()
        assertThat(state.name).isEqualTo("Courier")
        assertThat(state.amount).isEqualByComparingTo(BigDecimal.TEN)
    }
}
