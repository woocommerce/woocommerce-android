package com.woocommerce.android.ui.orders.customeraccount

import com.woocommerce.android.R
import com.woocommerce.android.ui.orders.creation.customerlist.CustomerListRepository
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import org.wordpress.android.fluxc.model.customer.WCCustomerModel
import javax.inject.Inject

/**
 * Describes the customer account of an order. Starts with the customer number, so there is always something to show
 * while the details load or when they can't be loaded, and continues with the name and email of the account.
 */
class ObserveCustomerAccountDescription @Inject constructor(
    private val customerListRepository: CustomerListRepository,
    private val resourceProvider: ResourceProvider,
) {
    operator fun invoke(customerId: Long): Flow<String> = flow {
        emit(resourceProvider.getString(R.string.order_customer_account_number, customerId.toString()))

        customerListRepository.getCustomerByRemoteId(customerId)?.describe()?.let { emit(it) }

        val result = customerListRepository.fetchCustomerByRemoteId(customerId)
        if (!result.isError) {
            result.model?.describe()?.let { emit(it) }
        }
    }.distinctUntilChanged()

    private fun WCCustomerModel.describe(): String? =
        listOf("$firstName $lastName".trim(), email.trim())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .ifEmpty { null }
}
