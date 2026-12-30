package com.woocommerce.android.ui.orders.creation.shipping

import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.ui.orders.creation.shipping.OrderShippingMethodsViewModel.ShippingMethodUI
import com.woocommerce.android.ui.orders.creation.shipping.OrderShippingMethodsViewModel.ViewState
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class OrderShippingMethodsViewModelTest : BaseUnitTest() {
    private lateinit var viewModel: OrderShippingMethodsViewModel
    private val noSelectedArgs
        get() = OrderShippingMethodsFragmentArgs(null)

    private val selectedArgs
        get() = OrderShippingMethodsFragmentArgs("other")

    private val observeShippingPickerOptions: ObserveShippingPickerOptions = mock()

    private val refreshShippingPickerOptions: RefreshShippingPickerOptions = mock {
        on { invoke() } doReturn ShippingPickerRefreshResult(methods = Result.success(Unit), hasZones = false)
    }

    private val featureFlagRepository: FeatureFlagRepository = mock {
        on { isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS) } doReturn true
    }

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
            observeShippingPickerOptions = observeShippingPickerOptions,
            refreshShippingPickerOptions = refreshShippingPickerOptions,
            featureFlagRepository = featureFlagRepository
        )
    }

    @Test
    fun `given there is no shipping method selected, make sure selection is empty`() = testBlocking {
        givenOptions(defaultShippingMethods)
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
        givenOptions(defaultShippingMethods)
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
            givenOptions(defaultShippingMethods)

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
    fun `given zones still refreshing, when the methods are saved, then the picker keeps refreshing`() = testBlocking {
        val optionsFlow = givenOptionsFlow(savedZones)
        setup(noSelectedArgs)
        val zonesRefresh = CompletableDeferred<Unit>()
        whenever(refreshShippingPickerOptions.invoke()).doSuspendableAnswer {
            optionsFlow.value = ShippingPickerOptions(defaultShippingMethods.take(2), savedZones)
            zonesRefresh.await()
            succeededRefresh(hasZones = true)
        }

        viewModel.refresh()

        assertThat(state().methods).hasSize(2)
        assertThat(state().isRefreshing).isTrue()

        zonesRefresh.complete(Unit)

        assertThat(state().isRefreshing).isFalse()
    }

    @Test
    fun `verify data is refreshed on init`() = testBlocking {
        givenOptions(defaultShippingMethods)
        setup(noSelectedArgs)

        verify(refreshShippingPickerOptions).invoke()
    }

    @Test
    fun `when the refresh has not ended, then saved methods and zones are shown`() = testBlocking {
        givenOptions(defaultShippingMethods, savedZones)
        givenRefreshPending()

        setup(noSelectedArgs)

        assertThat(state().zones).hasSize(1)
        assertThat(state().zones.first().name).isEqualTo("US")
        assertThat(state().zones.first().methods.map { it.method.title }).containsExactly("2-Day", "Per item")
        assertThat(state().methods.map { it.method }).isEqualTo(defaultShippingMethods)
        assertThat(state().isLoadingZones).isFalse()
    }

    @Test
    fun `when the saved options change, then the zones are updated`() = testBlocking {
        val optionsFlow = givenOptionsFlow(savedZones)
        val fetchedZones = listOf(
            savedZones.first().copy(
                methods = listOf(ShippingMethod(id = "flat_rate", title = "Express", instanceId = "3"))
            )
        )
        whenever(refreshShippingPickerOptions.invoke()).doSuspendableAnswer {
            optionsFlow.value = ShippingPickerOptions(defaultShippingMethods, fetchedZones)
            succeededRefresh(hasZones = true)
        }

        setup(noSelectedArgs)

        assertThat(state().zones.first().methods.map { it.method.title }).containsExactly("Express")
    }

    @Test
    fun `given no saved options, when the refresh fails, then the error is shown`() = testBlocking {
        whenever(observeShippingPickerOptions.invoke()).doReturn(emptyFlow())
        whenever(refreshShippingPickerOptions.invoke()).doReturn(failedRefresh)

        setup(noSelectedArgs)

        assertThat(viewModel.viewState.value).isEqualTo(ViewState.Error)
    }

    @Test
    fun `given saved options, when the refresh on open fails, then saved options stay shown`() = testBlocking {
        givenOptions(defaultShippingMethods, savedZones)
        whenever(refreshShippingPickerOptions.invoke()).doReturn(failedRefresh)

        setup(noSelectedArgs)

        assertThat(state().zones.first().methods).hasSize(2)
        assertThat(state().methods.map { it.method }).isEqualTo(defaultShippingMethods)
    }

    @Test
    fun `given saved options, when the pull to refresh fails, then the error stays shown`() = testBlocking {
        val optionsFlow = givenOptionsFlow(savedZones)
        setup(noSelectedArgs)
        whenever(refreshShippingPickerOptions.invoke()).doReturn(failedRefresh)

        viewModel.refresh()
        optionsFlow.value = ShippingPickerOptions(defaultShippingMethods.take(2), savedZones)

        assertThat(viewModel.viewState.value).isEqualTo(ViewState.Error)
    }

    @Test
    fun `given a failed pull to refresh, when retrying, then saved options show refreshing until the retry ends`() =
        testBlocking {
            givenOptions(defaultShippingMethods, savedZones)
            setup(noSelectedArgs)
            whenever(refreshShippingPickerOptions.invoke()).doReturn(failedRefresh)
            viewModel.refresh()
            val retryResult = CompletableDeferred<ShippingPickerRefreshResult>()
            whenever(refreshShippingPickerOptions.invoke()).doSuspendableAnswer { retryResult.await() }

            viewModel.retry()

            assertThat(state().isRefreshing).isTrue()
            assertThat(state().methods.map { it.method }).isEqualTo(defaultShippingMethods)

            retryResult.complete(succeededRefresh(hasZones = true))

            assertThat(state().isRefreshing).isFalse()
        }

    @Test
    fun `given saved options, when the retry fails, then the error is shown`() = testBlocking {
        givenOptions(defaultShippingMethods, savedZones)
        setup(noSelectedArgs)
        whenever(refreshShippingPickerOptions.invoke()).doReturn(failedRefresh)

        viewModel.retry()

        assertThat(viewModel.viewState.value).isEqualTo(ViewState.Error)
    }

    @Test
    fun `when the picker refreshes or retries, then the options are refreshed again`() = testBlocking {
        givenOptions(defaultShippingMethods, savedZones)
        setup(noSelectedArgs)

        viewModel.refresh()
        viewModel.retry()

        verify(refreshShippingPickerOptions, times(3)).invoke()
    }

    @Test
    fun `given a method type selected, when the picker opens, then no zone method is selected`() =
        testBlocking {
            givenOptions(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"), savedZones)

            setup(OrderShippingMethodsFragmentArgs("flat_rate"))

            assertThat(state().zones.flatMap { it.methods }.none { it.isSelected }).isTrue()
            assertThat(state().methods.single { it.isSelected }.method.title).isEqualTo("Flat rate")
        }

    @Test
    fun `when a zone method is selected, then only that instance is marked as selected`() =
        testBlocking {
            givenOptions(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"), savedZones)
            setup(noSelectedArgs)

            viewModel.onMethodSelected(ShippingMethodUI(savedZones.first().methods[1]))

            assertThat(selectedMethods()).containsExactly(savedZones.first().methods[1])
            assertThat(viewModel.event.value).isEqualTo(ShippingMethodSelected(savedZones.first().methods[1]))
        }

    @Test
    fun `given a zone method selected, when the picker opens, then only that instance is selected`() =
        testBlocking {
            givenOptions(defaultShippingMethods + ShippingMethod(id = "flat_rate", title = "Flat rate"), savedZones)

            setup(OrderShippingMethodsFragmentArgs(selectedMethodId = "flat_rate", selectedInstanceId = "4"))

            assertThat(selectedMethods()).containsExactly(savedZones.first().methods[1])
        }

    @Test
    fun `given no saved zones, when the refresh has not ended, then zones are loading`() = testBlocking {
        givenOptions(defaultShippingMethods)
        givenRefreshPending()

        setup(noSelectedArgs)

        assertThat(state().isLoadingZones).isTrue()
    }

    @Test
    fun `given the refresh found zones, when the zones are saved, then zones stop loading`() = testBlocking {
        val optionsFlow = givenOptionsFlow()
        whenever(refreshShippingPickerOptions.invoke()).doReturn(succeededRefresh(hasZones = true))
        setup(noSelectedArgs)
        assertThat(state().isLoadingZones).isTrue()

        optionsFlow.value = ShippingPickerOptions(defaultShippingMethods, savedZones)

        assertThat(state().isLoadingZones).isFalse()
        assertThat(state().zones).hasSize(1)
    }

    @Test
    fun `given no saved zones, when the refresh finds no zones, then zones stop loading`() = testBlocking {
        givenOptions(defaultShippingMethods)
        whenever(refreshShippingPickerOptions.invoke()).doReturn(succeededRefresh(hasZones = false))

        setup(noSelectedArgs)

        assertThat(state().isLoadingZones).isFalse()
    }

    @Test
    fun `given saved zones, when the picker is pulled to refresh, then zones are not loading`() = testBlocking {
        givenOptions(defaultShippingMethods, savedZones)
        setup(noSelectedArgs)
        givenRefreshPending()

        viewModel.refresh()

        assertThat(state().isRefreshing).isTrue()
        assertThat(state().isLoadingZones).isFalse()
    }

    @Test
    fun `given saved zones, when the pull to refresh finds no zones, then zones stop loading`() = testBlocking {
        val optionsFlow = givenOptionsFlow(savedZones)
        whenever(refreshShippingPickerOptions.invoke()).doReturn(succeededRefresh(hasZones = true))
        setup(noSelectedArgs)
        whenever(refreshShippingPickerOptions.invoke()).doSuspendableAnswer {
            optionsFlow.value = ShippingPickerOptions(defaultShippingMethods, emptyList())
            succeededRefresh(hasZones = false)
        }

        viewModel.refresh()

        assertThat(state().isLoadingZones).isFalse()
        assertThat(state().zones).isEmpty()
    }

    @Test
    fun `given the zone methods flag is off, when the picker opens or retries, then zones are not loading`() =
        testBlocking {
            whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS)).doReturn(false)
            val optionsFlow = givenOptionsFlow()
            givenRefreshPending()
            setup(noSelectedArgs)
            assertThat(state().isLoadingZones).isFalse()
            assertThat(state().methods.map { it.method }).isEqualTo(defaultShippingMethods)

            viewModel.retry()
            optionsFlow.value = ShippingPickerOptions(defaultShippingMethods.take(2), emptyList())

            assertThat(state().isLoadingZones).isFalse()
            assertThat(state().zones).isEmpty()
        }

    private val failedRefresh
        get() = ShippingPickerRefreshResult(methods = Result.failure(Exception()), hasZones = false)

    private fun succeededRefresh(hasZones: Boolean) =
        ShippingPickerRefreshResult(methods = Result.success(Unit), hasZones = hasZones)

    private fun state() = viewModel.viewState.value as ViewState.ShippingMethodsState

    private fun selectedMethods() =
        (state().zones.flatMap { it.methods } + state().methods).filter { it.isSelected }.map { it.method }

    private suspend fun givenRefreshPending() {
        whenever(refreshShippingPickerOptions.invoke()).doSuspendableAnswer { awaitCancellation() }
    }

    private fun givenOptions(methods: List<ShippingMethod>, zones: List<ShippingZone> = emptyList()) {
        whenever(observeShippingPickerOptions.invoke()).doReturn(flowOf(ShippingPickerOptions(methods, zones)))
    }

    private fun givenOptionsFlow(zones: List<ShippingZone> = emptyList()) =
        MutableStateFlow(ShippingPickerOptions(defaultShippingMethods, zones)).also {
            whenever(observeShippingPickerOptions.invoke()).doReturn(it)
        }
}
