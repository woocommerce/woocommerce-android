package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.ui.orders.creation.shipping.OrderShippingMethodsViewModel.ShippingMethodUI
import com.woocommerce.android.ui.orders.creation.shipping.OrderShippingMethodsViewModel.ViewState
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class OrderShippingMethodsViewModelTest : BaseUnitTest() {
    private lateinit var viewModel: OrderShippingMethodsViewModel
    private val noSelectedArgs
        get() = OrderShippingMethodsFragmentArgs(null)

    private val selectedArgs
        get() = OrderShippingMethodsFragmentArgs("other")

    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue = mock()

    private val refreshShippingMethods: RefreshShippingMethods = mock()

    private val shippingZonesRepository: ShippingZonesRepository = mock()

    private val refreshShippingZones: RefreshShippingZones = mock()

    private val featureFlagRepository: FeatureFlagRepository = mock()

    private val defaultShippingMethods = listOf(
        ShippingMethod(id = "free_shipping", "Free Shipping"),
        ShippingMethod(id = ShippingMethodsRepository.OTHER_ID, "Other"),
        ShippingMethod(id = "local_pickup", "Local Pick Up"),
    )

    private val savedZones = listOf(
        ShippingZone(
            id = 1L,
            name = "US",
            methods = listOf(
                ShippingMethod(id = "flat_rate", title = "2-Day", instanceId = "3"),
                ShippingMethod(id = "flat_rate", title = "Per item", instanceId = "4"),
            )
        )
    )

    fun setup(args: OrderShippingMethodsFragmentArgs) {
        viewModel = OrderShippingMethodsViewModel(
            savedStateHandle = args.toSavedStateHandle(),
            getShippingMethodsWithOtherValue = getShippingMethodsWithOtherValue,
            refreshShippingMethods = refreshShippingMethods,
            shippingZonesRepository = shippingZonesRepository,
            refreshShippingZones = refreshShippingZones,
            featureFlagRepository = featureFlagRepository
        )
    }

    private fun enableZoneMethods() {
        whenever(featureFlagRepository.isEnabled(FeatureFlag.ORDER_CREATION_SHIPPING_ZONE_METHODS)).doReturn(true)
    }

    @Test
    fun `given there is no shipping method selected, make sure selection is empty`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        setup(noSelectedArgs)
        val viewState = viewModel.viewState.first()
        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingMethodsViewModel.ViewState.ShippingMethodsState::class.java)
        val selectedItems = (viewState as OrderShippingMethodsViewModel.ViewState.ShippingMethodsState)
            .methods.filter { it.isSelected }
        assertThat(selectedItems.size).isEqualTo(0)
    }

    @Test
    fun `given there is a shipping method selected, make sure the item is marked as selected`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        setup(selectedArgs)
        val viewState = viewModel.viewState.first()
        assertThat(viewState).isNotNull
        assertThat(viewState).isInstanceOf(OrderShippingMethodsViewModel.ViewState.ShippingMethodsState::class.java)
        val selectedItems = (viewState as OrderShippingMethodsViewModel.ViewState.ShippingMethodsState)
            .methods.filter { it.isSelected }
        assertThat(selectedItems.size).isEqualTo(1)
    }

    @Test
    fun `given there is no shipping method selected, if the selection changes, the the item is marked as selected`() =
        testBlocking {
            whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))

            setup(noSelectedArgs)

            val selected = OrderShippingMethodsViewModel.ShippingMethodUI(
                ShippingMethod("other", "Other"),
                isSelected = false
            )
            viewModel.onMethodSelected(selected)
            val viewState = viewModel.viewState.first()
            assertThat(viewState).isNotNull
            assertThat(viewState).isInstanceOf(OrderShippingMethodsViewModel.ViewState.ShippingMethodsState::class.java)
            val selectedItem = (viewState as OrderShippingMethodsViewModel.ViewState.ShippingMethodsState)
                .methods.firstOrNull { it.method.id == selected.method.id && it.isSelected }
            assertThat(selectedItem).isNotNull
        }

    @Test
    fun `given refresh is called and succeed then update view state`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(refreshShippingMethods.invoke()).doReturn(Result.success(emptyList()))
        setup(noSelectedArgs)

        viewModel.refresh()
        val viewState = viewModel.viewState.first()

        assertThat(viewState).isNotNull
        assertThat(viewState)
            .isInstanceOf(OrderShippingMethodsViewModel.ViewState.ShippingMethodsState::class.java)
        val isRefreshing = (viewState as OrderShippingMethodsViewModel.ViewState.ShippingMethodsState).isRefreshing
        assertThat(isRefreshing).isTrue()
    }

    @Test
    fun `verify data is refreshed on init`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(refreshShippingMethods.invoke()).doReturn(Result.success(emptyList()))
        setup(noSelectedArgs)

        verify(refreshShippingMethods).invoke()
    }

    @Test
    fun `given flag on, when the zone fetch has not ended, then saved zones are shown`() = testBlocking {
        enableZoneMethods()
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))
        whenever(refreshShippingZones.invoke()).doSuspendableAnswer { awaitCancellation() }

        setup(noSelectedArgs)

        val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
        assertThat(viewState.zones).hasSize(1)
        assertThat(viewState.zones.first().name).isEqualTo("US")
        assertThat(viewState.zones.first().methods.map { it.method.title }).containsExactly("2-Day", "Per item")
        assertThat(viewState.methods.map { it.method }).isEqualTo(defaultShippingMethods)
    }

    @Test
    fun `given flag on, when the zone fetch saves new zones, then the zones are updated`() = testBlocking {
        enableZoneMethods()
        val zonesFlow = MutableStateFlow(savedZones)
        val fetchedZones = listOf(
            savedZones.first().copy(
                methods = listOf(ShippingMethod(id = "flat_rate", title = "Express", instanceId = "3"))
            )
        )
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(zonesFlow)
        whenever(refreshShippingZones.invoke()).doSuspendableAnswer {
            zonesFlow.value = fetchedZones
            Result.success(fetchedZones)
        }

        setup(noSelectedArgs)

        val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
        assertThat(viewState.zones.first().methods.map { it.method.title }).containsExactly("Express")
    }

    @Test
    fun `given flag on, when the zone fetch fails, then saved zones and method types are shown`() = testBlocking {
        enableZoneMethods()
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))
        whenever(refreshShippingZones.invoke()).doReturn(Result.failure(Exception()))

        setup(noSelectedArgs)

        val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
        assertThat(viewState.zones.first().methods).hasSize(2)
        assertThat(viewState.methods.map { it.method }).isEqualTo(defaultShippingMethods)
    }

    @Test
    fun `given flag on, when the picker refreshes, then zones are fetched again`() = testBlocking {
        enableZoneMethods()
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))
        whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))
        setup(noSelectedArgs)

        viewModel.refresh()
        viewModel.retry()

        verify(refreshShippingZones, times(3)).invoke()
    }

    @Test
    fun `given flag off, when the picker opens, then zones are neither observed nor fetched`() = testBlocking {
        whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(flowOf(defaultShippingMethods))

        setup(noSelectedArgs)
        viewModel.refresh()

        val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
        assertThat(viewState.zones).isEmpty()
        verifyNoInteractions(shippingZonesRepository)
        verify(refreshShippingZones, never()).invoke()
    }

    @Test
    fun `given flag on and a method type selected, when the picker opens, then no zone method is selected`() =
        testBlocking {
            enableZoneMethods()
            whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(
                flowOf(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"))
            )
            whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))

            setup(OrderShippingMethodsFragmentArgs("flat_rate"))

            val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
            assertThat(viewState.zones.flatMap { it.methods }.none { it.isSelected }).isTrue()
            assertThat(viewState.methods.single { it.isSelected }.method.title).isEqualTo("Flat rate")
        }

    @Test
    fun `given flag on, when a zone method is selected, then only that instance is marked as selected`() =
        testBlocking {
            enableZoneMethods()
            whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(
                flowOf(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"))
            )
            whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))
            setup(noSelectedArgs)

            viewModel.onMethodSelected(ShippingMethodUI(savedZones.first().methods[1]))

            val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
            val selected = (viewState.zones.flatMap { it.methods } + viewState.methods).filter { it.isSelected }
            assertThat(selected.map { it.method }).containsExactly(savedZones.first().methods[1])
            assertThat(viewModel.event.value).isEqualTo(ShippingMethodSelected(savedZones.first().methods[1]))
        }

    @Test
    fun `given flag on and a zone method selected, when the picker opens, then only that instance is selected`() =
        testBlocking {
            enableZoneMethods()
            whenever(getShippingMethodsWithOtherValue.invoke()).doReturn(
                flowOf(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"))
            )
            whenever(shippingZonesRepository.observeShippingZones()).doReturn(flowOf(savedZones))

            setup(OrderShippingMethodsFragmentArgs(selectedMethodId = "flat_rate", selectedInstanceId = "4"))

            val viewState = viewModel.viewState.value as ViewState.ShippingMethodsState
            val selected = (viewState.zones.flatMap { it.methods } + viewState.methods).filter { it.isSelected }
            assertThat(selected.map { it.method }).containsExactly(savedZones.first().methods[1])
        }
}
