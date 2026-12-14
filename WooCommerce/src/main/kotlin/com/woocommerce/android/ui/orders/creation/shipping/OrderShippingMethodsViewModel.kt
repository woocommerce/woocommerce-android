package com.woocommerce.android.ui.orders.creation.shipping

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.model.ShippingZone
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OrderShippingMethodsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getShippingMethodsWithOtherValue: GetShippingMethodsWithOtherValue,
    private val refreshShippingMethods: RefreshShippingMethods,
    private val shippingZonesRepository: ShippingZonesRepository,
    private val refreshShippingZones: RefreshShippingZones,
    featureFlagRepository: FeatureFlagRepository
) : ScopedViewModel(savedStateHandle) {
    private val navArgs: OrderShippingMethodsFragmentArgs by savedState.navArgs()
    private val isZoneMethodsEnabled =
        featureFlagRepository.isEnabled(FeatureFlag.ORDER_CREATION_SHIPPING_ZONE_METHODS)
    val viewState: MutableStateFlow<ViewState>

    init {
        viewState = MutableStateFlow(ViewState.Loading)
        launch {
            getShippingMethods()
        }
        launch {
            refreshShippingMethods().onFailure {
                if ((viewState.value is ViewState.ShippingMethodsState).not()) {
                    viewState.value = ViewState.Error
                }
            }
        }
        launchZonesRefresh()
    }

    fun retry() {
        launchZonesRefresh()
        launch {
            viewState.value = ViewState.Loading
            refreshShippingMethods().onFailure { viewState.value = ViewState.Error }
        }
    }

    fun refresh() {
        launchZonesRefresh()
        launch {
            val refreshingState = when (val state = viewState.value) {
                is ViewState.ShippingMethodsState -> state.copy(isRefreshing = true)
                else -> ViewState.Loading
            }
            viewState.value = refreshingState
            refreshShippingMethods().onFailure { viewState.value = ViewState.Error }
        }
    }

    private fun launchZonesRefresh() {
        if (!isZoneMethodsEnabled) return
        launch { refreshShippingZones() }
    }

    private suspend fun getShippingMethods() {
        val shippingMethods = getShippingMethodsWithOtherValue()
            .withIndex()
            .filter { indexedFetchedShippingMethods ->
                indexedFetchedShippingMethods.index != 0 || indexedFetchedShippingMethods.value.size != 2
            }
            .map { it.value }

        shippingMethods.combine(observeShippingZones()) { methods, zones ->
            val selectedKey = navArgs.selectedMethodId?.let {
                MethodKey(id = it, instanceId = navArgs.selectedInstanceId)
            }
            ViewState.ShippingMethodsState(
                methods = methods.map { ShippingMethodUI(it) }.withSelection(selectedKey),
                zones = zones.map { zone ->
                    ZoneUI(
                        id = zone.id,
                        name = zone.name,
                        methods = zone.methods.map { ShippingMethodUI(it) }.withSelection(selectedKey)
                    )
                },
                isRefreshing = false
            )
        }.collect { viewState.value = it }
    }

    private fun observeShippingZones(): Flow<List<ShippingZone>> =
        if (isZoneMethodsEnabled) shippingZonesRepository.observeShippingZones() else flowOf(emptyList())

    fun onMethodSelected(selected: ShippingMethodUI) {
        val currentState = viewState.value as? ViewState.ShippingMethodsState ?: return
        val selectedKey = selected.method.key
        viewState.value = currentState.copy(
            methods = currentState.methods.withSelection(selectedKey),
            zones = currentState.zones.map { zone -> zone.copy(methods = zone.methods.withSelection(selectedKey)) }
        )
        triggerEvent(ShippingMethodSelected(selected.method))
    }

    private fun List<ShippingMethodUI>.withSelection(selectedKey: MethodKey?): List<ShippingMethodUI> =
        map { shippingMethod -> shippingMethod.copy(isSelected = shippingMethod.method.key == selectedKey) }

    private data class MethodKey(val id: String, val instanceId: String?)

    private val ShippingMethod.key get() = MethodKey(id = id, instanceId = instanceId)

    sealed class ViewState {
        data object Error : ViewState()
        data object Loading : ViewState()
        data class ShippingMethodsState(
            val isRefreshing: Boolean,
            val methods: List<ShippingMethodUI>,
            val zones: List<ZoneUI> = emptyList()
        ) : ViewState()
    }

    data class ZoneUI(
        val id: Long,
        val name: String,
        val methods: List<ShippingMethodUI>
    )

    data class ShippingMethodUI(
        val method: ShippingMethod,
        val isSelected: Boolean = false
    ) {
        val key: String get() = "${method.id}_${method.instanceId.orEmpty()}"
    }
}

data class ShippingMethodSelected(val selected: ShippingMethod) : MultiLiveEvent.Event()
