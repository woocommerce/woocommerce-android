package com.woocommerce.android.ui.woopos.parkedcarts.park

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventSender
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkCartRequest
import com.woocommerce.android.ui.woopos.parkedcarts.WooPosParkedCartsRepository
import com.woocommerce.android.ui.woopos.root.navigation.WooPosNavigationEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.format.WooPosFormatPrice
import com.woocommerce.android.viewmodel.ResourceProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosParkCartViewModel @Inject constructor(
    private val repository: WooPosParkedCartsRepository,
    private val childrenToParentEventSender: WooPosChildrenToParentEventSender,
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val formatPrice: WooPosFormatPrice,
    private val resourceProvider: ResourceProvider,
) : ViewModel() {
    private var request: WooPosParkCartRequest? = null
    private var isParked = false

    private val _state = MutableStateFlow<WooPosParkCartState?>(null)
    val state: StateFlow<WooPosParkCartState?> = _state.asStateFlow()

    // A channel keeps GoBack until the screen collects it, so a park that ends during recreation still closes it.
    private val _navigationEvent = Channel<WooPosNavigationEvent>(Channel.BUFFERED)
    val navigationEvent: Flow<WooPosNavigationEvent> = _navigationEvent.receiveAsFlow()

    // The request comes from the route's back stack entry, which the view model cannot read itself, so the screen
    // hands it over. Later calls, after rotation for example, keep the merchant's input.
    fun start(request: WooPosParkCartRequest) {
        if (this.request != null) return
        this.request = request
        viewModelScope.launch {
            _state.value = WooPosParkCartState(
                itemCountText = resourceProvider.getQuantityString(
                    quantity = request.itemCount,
                    default = R.string.woopos_parked_carts_item_count_multiple,
                    zero = R.string.woopos_parked_carts_item_count_multiple,
                    one = R.string.woopos_parked_carts_item_count,
                ),
                totalText = request.heldOrder?.let { formatPrice(it.total) },
                name = "",
                isParking = false,
                errorMessage = null,
            )
        }
    }

    fun onUIEvent(event: WooPosParkCartUIEvent) {
        when (event) {
            is WooPosParkCartUIEvent.NameChanged -> _state.update { it?.copy(name = event.name) }
            WooPosParkCartUIEvent.ParkClicked -> park()
            WooPosParkCartUIEvent.BackClicked -> goBack()
        }
    }

    private fun park() {
        val request = request ?: return
        val current = _state.value ?: return
        if (current.isParking || isParked) return
        _state.value = current.copy(isParking = true, errorMessage = null)
        viewModelScope.launch {
            repository.park(request, current.name).fold(
                onSuccess = {
                    isParked = true
                    childrenToParentEventSender.sendToParent(ChildToParentEvent.CartParked)
                    analyticsTracker.track(WooPosAnalyticsEvent.Event.CartParked)
                    _navigationEvent.send(WooPosNavigationEvent.GoBack)
                },
                onFailure = {
                    _state.update {
                        it?.copy(
                            isParking = false,
                            errorMessage = resourceProvider.getString(R.string.woopos_parked_carts_park_error),
                        )
                    }
                }
            )
        }
    }

    // Leaving while parking would cancel the park half way, after the order may already be created. Once parked,
    // GoBack is already queued, and a second one would pop past the home screen.
    private fun goBack() {
        if (isParked || _state.value?.isParking == true) return
        viewModelScope.launch { _navigationEvent.send(WooPosNavigationEvent.GoBack) }
    }
}
