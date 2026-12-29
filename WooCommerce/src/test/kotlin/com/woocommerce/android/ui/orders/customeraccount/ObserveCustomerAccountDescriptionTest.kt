package com.woocommerce.android.ui.orders.customeraccount

import com.woocommerce.android.R
import com.woocommerce.android.ui.orders.creation.customerlist.CustomerListRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.LocalOrRemoteId.RemoteId
import org.wordpress.android.fluxc.model.customer.WCCustomerModel
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult

@ExperimentalCoroutinesApi
class ObserveCustomerAccountDescriptionTest : BaseUnitTest() {
    private val repository: CustomerListRepository = mock()
    private val resourceProvider: ResourceProvider = mock {
        on { getString(R.string.order_customer_account_number, "5") } doReturn "Customer #5"
    }
    private val sut = ObserveCustomerAccountDescription(repository, resourceProvider)

    @Before
    fun setup() = testBlocking {
        whenever(repository.getCustomerByRemoteId(5L)).thenReturn(null)
        whenever(repository.fetchCustomerByRemoteId(5L)).thenReturn(ERROR)
    }

    @Test
    fun `given details are not stored, when they are fetched, then the number is replaced by them`() = testBlocking {
        val customer = customer("Ann", "Lee", "ann@example.com")
        whenever(repository.fetchCustomerByRemoteId(5L)).thenReturn(WooResult(customer))

        assertThat(sut(5L).toList()).containsExactly("Customer #5", "Ann Lee\nann@example.com")
    }

    @Test
    fun `given details are stored, when fetching fails, then the stored details are kept`() = testBlocking {
        whenever(repository.getCustomerByRemoteId(5L)).thenReturn(customer("Ann", "", "ann@example.com"))

        assertThat(sut(5L).toList()).containsExactly("Customer #5", "Ann\nann@example.com")
    }

    @Test
    fun `when details can't be loaded, then the number is shown`() = testBlocking {
        assertThat(sut(5L).toList()).containsExactly("Customer #5")
    }

    @Test
    fun `given a customer without name and email, when it is fetched, then the number is shown`() = testBlocking {
        whenever(repository.fetchCustomerByRemoteId(5L)).thenReturn(WooResult(customer("", "", "")))

        assertThat(sut(5L).toList()).containsExactly("Customer #5")
    }

    private fun customer(firstName: String, lastName: String, email: String) = WCCustomerModel(
        localSiteId = LocalId(1),
        remoteCustomerId = RemoteId(5L),
        firstName = firstName,
        lastName = lastName,
        email = email
    )

    private companion object {
        val ERROR = WooResult<WCCustomerModel>(
            WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)
        )
    }
}
