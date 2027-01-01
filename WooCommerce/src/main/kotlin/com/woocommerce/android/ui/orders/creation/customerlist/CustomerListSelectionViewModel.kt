package com.woocommerce.android.ui.orders.creation.customerlist

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.Order
import com.woocommerce.android.ui.customer.CustomerListViewModel
import com.woocommerce.android.util.StringUtils
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.model.customer.WCCustomerModel
import javax.inject.Inject

@HiltViewModel
open class CustomerListSelectionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: CustomerListRepository,
    private val mapper: CustomerListViewModelMapper,
    isAdvancedSearchSupported: CustomerListIsAdvancedSearchSupported,
    getSupportedSearchModes: CustomerListGetSupportedSearchModes,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    stringUtils: StringUtils,
) : CustomerListViewModel(
    savedState,
    repository,
    mapper,
    isAdvancedSearchSupported,
    getSupportedSearchModes,
    analyticsTracker,
    stringUtils,
    trackingSource = if (OrderCustomerListFragmentArgs.fromSavedStateHandle(savedState).allowGuests) {
        AnalyticsTracker.VALUE_CUSTOMER_LIST_SOURCE_ORDER_FORM
    } else {
        AnalyticsTracker.VALUE_CUSTOMER_LIST_SOURCE_ORDER_LIST_FILTER
    },
) {
    @StringRes
    val titleRes: Int = if (allowGuests && !allowCustomerCreation) {
        R.string.order_creation_change_customer
    } else {
        R.string.order_creation_add_customer
    }

    private var loadingMoreInfoAboutCustomerJob: Job? = null

    override fun onCustomerSelected(customerModel: WCCustomerModel) {
        analyticsTracker.track(
            AnalyticsEvent.ORDER_CREATION_CUSTOMER_ADDED,
            mapOf("is_customer_registered" to (customerModel.remoteCustomerId.value > 0L).toString())
        )
        when {
            customerModel.remoteCustomerId.value > 0L -> {
                // this customer is registered, so we may have more info on them
                tryLoadMoreInfo(customerModel)
            }

            allowGuests -> {
                launch {
                    exitWithCustomer(customerModel)
                }
            }

            else -> {
                triggerEvent(
                    ShowDialog(
                        messageId = R.string.customer_picker_guest_customer_not_allowed_message,
                        positiveButtonId = R.string.dialog_ok
                    )
                )
            }
        }
    }

    private fun tryLoadMoreInfo(customerModel: WCCustomerModel) {
        loadingMoreInfoAboutCustomerJob?.cancel()
        loadingMoreInfoAboutCustomerJob = launch {
            _viewState.value = _viewState.value!!.copy(partialLoading = true)
            val result = repository.fetchCustomerByRemoteId(customerModel.remoteCustomerId.value)
            _viewState.value = _viewState.value!!.copy(partialLoading = false)
            if (result.isError || result.model == null) {
                // just use what we have
                exitWithCustomer(customerModel)
            } else {
                exitWithCustomer(result.model!!)
            }
        }
    }

    private suspend fun exitWithCustomer(wcCustomer: WCCustomerModel) {
        val billingAddress = mapper.mapFromCustomerModelToBillingAddress(wcCustomer)
        val shippingAddress = mapper.mapFromCustomerModelToShippingAddress(wcCustomer)

        val shippingCountry = repository.getCountry(shippingAddress.country)
        val shippingState = repository.getState(shippingAddress.country, shippingAddress.state)

        val billingCountry = repository.getCountry(billingAddress.country)
        val billingState = repository.getState(billingAddress.country, billingAddress.state)

        exitWithCustomer(
            Order.Customer(
                customerId = wcCustomer.remoteCustomerId.value,
                firstName = wcCustomer.firstName,
                lastName = wcCustomer.lastName,
                email = wcCustomer.email,
                billingAddress = mapper.mapFromOrderAddressToAddress(
                    billingAddress,
                    billingCountry,
                    billingState
                ),
                shippingAddress = mapper.mapFromOrderAddressToAddress(
                    shippingAddress,
                    shippingCountry,
                    shippingState
                ),
                username = wcCustomer.username
            )
        )
    }

    protected open fun exitWithCustomer(customer: Order.Customer) {
        triggerEvent(
            CustomerSelected(customer)
        )
    }
}
