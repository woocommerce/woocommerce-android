package com.woocommerce.android.ui.orders.creation.shipping

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OrderShippingMethodsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeShippingPickerOptions: ObserveShippingPickerOptions,
    private val refreshShippingPickerOptions: RefreshShippingPickerOptions,
    featureFlagRepository: FeatureFlagRepository
) : ScopedViewModel(savedStateHandle) {
    private val navArgs: OrderShippingMethodsFragmentArgs by savedState.navArgs()
    val viewState: MutableStateFlow<ViewState>
    private val areZonesEnabled = featureFlagRepository.isEnabled(FeatureFlag.WOO_ORDER_SHIPPING_ZONE_METHODS)
    private val expectZones = MutableStateFlow(areZonesEnabled)
    private val isRefreshing = MutableStateFlow(false)
    private val hasRefreshFailed = MutableStateFlow(false)

    init {
        viewState = MutableStateFlow(ViewState.Loading)
        launch {
            getShippingMethods()
        }
        launch {
            val result = refreshShippingPickerOptions()
            expectZones.value = result.hasZones
            result.methods.onFailure {
                if ((viewState.value is ViewState.ShippingMethodsState).not()) {
                    hasRefreshFailed.value = true
                }
            }
        }
    }

    fun retry() {
        launch {
            expectZones.value = areZonesEnabled
            refreshOptions()
        }
    }

    fun refresh() {
        launch { refreshOptions() }
    }

    private suspend fun refreshOptions() {
        hasRefreshFailed.value = false
        isRefreshing.value = true
        try {
            val result = refreshShippingPickerOptions()
            hasRefreshFailed.value = result.methods.isFailure
            expectZones.value = result.hasZones
        } finally {
            isRefreshing.value = false
        }
    }

    private suspend fun getShippingMethods() {
        combine(
            observeShippingPickerOptions().onStart<ShippingPickerOptions?> { emit(null) },
            expectZones,
            isRefreshing,
            hasRefreshFailed
        ) { options, zonesExpected, refreshing, failed ->
            when {
                failed -> ViewState.Error
                options == null -> ViewState.Loading
                else -> options.toViewState(refreshing, zonesExpected)
            }
        }.collect { viewState.value = it }
    }

    private fun ShippingPickerOptions.toViewState(refreshing: Boolean, zonesExpected: Boolean): ViewState {
        val selectedKey = navArgs.selectedMethodId?.let {
            MethodKey(id = it, instanceId = navArgs.selectedInstanceId)
        }
        return ViewState.ShippingMethodsState(
            methods = methods.map { ShippingMethodUI(it) }.withSelection(selectedKey),
            zones = zones.map { zone ->
                ZoneUI(
                    id = zone.id,
                    name = zone.name,
                    methods = zone.methods.map { ShippingMethodUI(it) }.withSelection(selectedKey)
                )
            },
            isRefreshing = refreshing,
            isLoadingZones = zonesExpected && zones.isEmpty()
        )
    }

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
            val zones: List<ZoneUI> = emptyList(),
            val isLoadingZones: Boolean = false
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
