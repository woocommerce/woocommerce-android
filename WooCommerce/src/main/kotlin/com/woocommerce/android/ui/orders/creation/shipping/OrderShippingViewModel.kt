package com.woocommerce.android.ui.orders.creation.shipping

import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.Order
import com.woocommerce.android.model.ShippingMethod
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import java.math.BigDecimal
import javax.inject.Inject

@HiltViewModel
class OrderShippingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val resourceProvider: ResourceProvider,
    private val getShippingMethodById: GetShippingMethodById,
    private val tracker: AnalyticsTrackerWrapper
) : ScopedViewModel(savedStateHandle) {

    private val navArgs: OrderShippingFragmentArgs by savedState.navArgs()
    val viewState: MutableStateFlow<ViewState>

    val isEditFlow = navArgs.currentShippingLine != null

    val orderCurrency: String? = navArgs.orderCurrency

    init {
        val state = if (navArgs.currentShippingLine == null) {
            ViewState.ShippingState(
                method = null,
                name = null,
                amount = BigDecimal.ZERO,
                isSaveChangesEnabled = false,
                orderCurrency = navArgs.orderCurrency
            )
        } else {
            ViewState.Loading
        }
        viewState = MutableStateFlow(state)
        navArgs.currentShippingLine?.let { shippingLine: Order.ShippingLine ->
            launch {
                viewState.value = ViewState.ShippingState(
                    method = getShippingMethodById(shippingLine.methodId, shippingLine.instanceId),
                    name = shippingLine.methodTitle,
                    amount = shippingLine.total,
                    instanceId = shippingLine.instanceId,
                    isSaveChangesEnabled = false,
                    orderCurrency = navArgs.orderCurrency
                )
            }
        }
    }

    fun onNameChanged(name: String) {
        (viewState.value as? ViewState.ShippingState)?.let {
            updateState(it.copy(name = name))
        }
    }

    fun onAmountChanged(amount: BigDecimal) {
        (viewState.value as? ViewState.ShippingState)?.let {
            updateState(it.copy(amount = amount))
        }
    }

    private fun updateState(state: ViewState.ShippingState) {
        viewState.value = state.copy(isSaveChangesEnabled = isSaveChangesEnabled(state))
    }

    private fun isSaveChangesEnabled(state: ViewState.ShippingState): Boolean {
        val canEditValues = navArgs.currentShippingLine?.let { shippingLine: Order.ShippingLine ->
            shippingLine.methodId != state.method?.id ||
                shippingLine.methodTitle != state.name ||
                shippingLine.total.compareTo(state.amount) != 0 ||
                shippingLine.instanceId != state.instanceId
        } ?: true
        return canEditValues
    }

    fun onSelectMethod() {
        val method = (viewState.value as? ViewState.ShippingState)?.method
        triggerEvent(SelectShippingMethod(currentMethodId = method?.id, currentInstanceId = method?.instanceId))
    }

    fun onMethodSelected(selected: ShippingMethod) {
        (viewState.value as? ViewState.ShippingState)?.let {
            tracker.track(
                AnalyticsEvent.ORDER_SHIPPING_METHOD_SELECTED,
                mapOf(AnalyticsTracker.KEY_SHIPPING_METHOD to selected.id)
            )
            val previous = it.method
            val newState = if (previous?.instanceId != null) {
                replaceZoneFilledValues(it, previous, selected)
            } else if (selected.instanceId != null) {
                it.copy(
                    method = selected,
                    name = selected.title,
                    amount = selected.cost ?: it.amount,
                    instanceId = selected.instanceId
                )
            } else {
                it.copy(method = selected, instanceId = instanceIdForNonZoneMethod())
            }
            updateState(newState)
        }
    }

    private fun replaceZoneFilledValues(
        state: ViewState.ShippingState,
        previous: ShippingMethod,
        selected: ShippingMethod
    ): ViewState.ShippingState {
        val isNameZoneFilled = state.name == previous.title
        val isAmountZoneFilled = state.amount.compareTo(previous.cost ?: BigDecimal.ZERO) == 0
        val isZoneMethod = selected.instanceId != null
        return state.copy(
            method = selected,
            name = when {
                !isNameZoneFilled -> state.name
                isZoneMethod -> selected.title
                else -> null
            },
            amount = when {
                !isAmountZoneFilled -> state.amount
                isZoneMethod -> selected.cost ?: BigDecimal.ZERO
                else -> BigDecimal.ZERO
            },
            instanceId = if (isZoneMethod) selected.instanceId else instanceIdForNonZoneMethod()
        )
    }

    private fun instanceIdForNonZoneMethod(): String? =
        navArgs.currentShippingLine?.instanceId?.let { ShippingZonesRepository.NO_INSTANCE_ID }

    fun onSaveChanges() {
        val state = viewState.value as? ViewState.ShippingState ?: return
        val id = navArgs.currentShippingLine?.itemId
        val name = if (state.name.isNullOrEmpty()) {
            resourceProvider.getString(R.string.order_creation_add_shipping_name_hint)
        } else {
            state.name
        }
        val event = UpdateShipping(
            ShippingUpdateResult(
                id = id,
                amount = state.amount,
                name = name,
                methodId = state.method?.id,
                instanceId = state.instanceId
            )
        )
        triggerEvent(event)
    }

    fun onRemove() {
        navArgs.currentShippingLine?.let { shippingLine: Order.ShippingLine ->
            triggerEvent(RemoveShipping(shippingLine.itemId))
        }
    }

    sealed class ViewState {
        data object Loading : ViewState()
        data class ShippingState(
            val method: ShippingMethod?,
            val name: String?,
            val amount: BigDecimal,
            val instanceId: String? = null,
            val orderCurrency: String? = null,
            val isSaveChangesEnabled: Boolean
        ) : ViewState()
    }
}

@Parcelize
data class ShippingUpdateResult(
    val id: Long?,
    val amount: BigDecimal,
    val name: String,
    val methodId: String?,
    val instanceId: String? = null
) : Parcelable

fun ShippingUpdateResult.getMethodIdOrDefault() = if (this.methodId.isNullOrEmpty()) {
    " " // Default should be N/A Id (""), but passing "" fails, so we add a space
} else {
    this.methodId
}

data class UpdateShipping(val shippingUpdate: ShippingUpdateResult) : MultiLiveEvent.Event()
data class RemoveShipping(val id: Long) : MultiLiveEvent.Event()
data class SelectShippingMethod(
    val currentMethodId: String?,
    val currentInstanceId: String? = null
) : MultiLiveEvent.Event()
