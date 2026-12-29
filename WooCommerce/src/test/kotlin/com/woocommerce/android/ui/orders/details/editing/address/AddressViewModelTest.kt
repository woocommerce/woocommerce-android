package com.woocommerce.android.ui.orders.details.editing.address

import androidx.lifecycle.Observer
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.AmbiguousLocation
import com.woocommerce.android.model.GetLocations
import com.woocommerce.android.model.Location
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.customeraccount.ObserveCustomerAccountDescription
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.AddressSelectionState
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.AddressType.BILLING
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.AddressType.SHIPPING
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.Field
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.ShowCountrySelector
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.ShowStateSelector
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.StateSpinnerStatus
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.ViewState
import com.woocommerce.android.ui.orders.shippinglabels.creation.CreateShippingLabelTestUtils
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.getOrAwaitValue
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.data.WCLocationModel
import org.wordpress.android.fluxc.store.WCDataStore

@ExperimentalCoroutinesApi
class AddressViewModelTest : BaseUnitTest() {
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
    private val selectedSite: SelectedSite = mock()

    private val newCountry = WCLocationModel(name = "Brazil", code = "BR")
    private val newState = WCLocationModel(name = "Acre", code = "AC", parentCode = "BR")
    private val newCountryWithoutStates = WCLocationModel(name = "Country without states", code = "123")

    private val dataStore: WCDataStore = mock {
        on { getCountries() } doReturn listOf(newCountry, newCountryWithoutStates)
        on { getStates(any()) } doReturn emptyList()
        on { getStates(newCountry.code) } doReturn listOf(newState)
    }
    private val featureFlagRepository: FeatureFlagRepository = mock()

    private val observeCustomerAccountDescription: ObserveCustomerAccountDescription = mock()

    private lateinit var addressViewModel: AddressViewModel

    private val viewStateObserver: Observer<ViewState> = mock()
    private val shippingAddress = CreateShippingLabelTestUtils.generateAddress().copy(
        country = testCountry,
        state = testState
    )

    @Before
    fun setup() {
        whenever(featureFlagRepository.isEnabled(any())).thenReturn(false)
        addressViewModel = AddressViewModel(
            savedStateHandle,
            selectedSite,
            dataStore,
            GetLocations(dataStore),
            featureFlagRepository,
            observeCustomerAccountDescription
        )
        addressViewModel.viewStateData.liveData.observeForever(viewStateObserver)
        addressViewModel.shouldEnableDoneButton.observeForever(mock())
    }

    @Test
    fun `Should fetch countries and states on start if they've never been fetched`() {
        testBlocking {
            whenever(dataStore.getCountries()).thenReturn(emptyList())
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            verify(dataStore).fetchCountriesAndStates(selectedSite.get())
        }
    }

    @Test
    fun `Should NOT execute start more than once`() {
        testBlocking {
            whenever(dataStore.getCountries()).thenReturn(emptyList())
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            verify(dataStore).fetchCountriesAndStates(selectedSite.get())
        }
    }

    @Test
    fun `Should execute start again after onScreenDetached is called`() {
        testBlocking {
            whenever(dataStore.getCountries()).thenReturn(emptyList())
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            addressViewModel.onScreenDetached()
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            verify(dataStore, times(2)).fetchCountriesAndStates(selectedSite.get())
        }
    }

    @Test
    fun `Should reset view state when onScreenDetached is called`() {
        addressViewModel.onScreenDetached()
        // Default view state is first emitted in the test setup (observeForever) and again on onScreenDetached.
        // That's why we're verifying if default view state was emitted 2 times.
        verify(viewStateObserver, times(2)).onChanged(expectedViewState())
    }

    @Test
    fun `Should NOT fetch countries and states on start if countries have already been fetched`() {
        testBlocking {
            addressViewModel.start(
                mapOf(SHIPPING to shippingAddress)
            )
            verify(dataStore, times(0)).fetchCountriesAndStates(selectedSite.get())
        }
    }

    @Test
    fun `Should apply country and state changes to view state safely on start if countries list is empty`() {
        testBlocking {
            whenever(dataStore.getCountries()).thenReturn(emptyList())
        }
        addressViewModel.start(
            mapOf(SHIPPING to shippingAddress)
        )
        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    SHIPPING to AddressSelectionState(
                        address = shippingAddress,
                        stateSpinnerStatus = StateSpinnerStatus.RAW_VALUE,
                    )
                ),
                isDifferentShippingAddressChecked = true,
            )
        )
    }

    @Test
    fun `Should update viewState with selected country, reset state and enable state selection on country selection`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress.copy(country = Location.EMPTY)))
        addressViewModel.onCountrySelected(SHIPPING, newCountry.code)

        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    SHIPPING to AddressSelectionState(
                        address = shippingAddress.copy(
                            country = newCountry.toAppModel(),
                            state = AmbiguousLocation.EMPTY,
                        ),
                        stateSpinnerStatus = StateSpinnerStatus.HAVING_LOCATIONS,
                    )
                ),
                isDifferentShippingAddressChecked = true,
            )
        )
    }

    @Test
    fun `Should update viewState with country code instead of name if country code is NOT on countries list`() {
        testBlocking {
            whenever(dataStore.getCountries()).thenReturn(emptyList())
        }
        val missingCountryCode = "countryCode"

        addressViewModel.start(mapOf(SHIPPING to shippingAddress))
        addressViewModel.onCountrySelected(SHIPPING, missingCountryCode)

        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    SHIPPING to AddressSelectionState(
                        address = shippingAddress.copy(
                            country = Location(missingCountryCode, missingCountryCode),
                            state = AmbiguousLocation.EMPTY
                        ),
                        stateSpinnerStatus = StateSpinnerStatus.RAW_VALUE,
                    ),
                ),
                isDifferentShippingAddressChecked = true,
            )
        )
    }

    @Test
    fun `Should update viewState with selected state on state selection`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress))

        addressViewModel.onCountrySelected(SHIPPING, newCountry.code)
        addressViewModel.onStateSelected(SHIPPING, newState.code)

        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    SHIPPING to AddressSelectionState(
                        address = shippingAddress.copy(
                            country = newCountry.toAppModel(),
                            state = AmbiguousLocation.Defined(newState.toAppModel())
                        ),
                        stateSpinnerStatus = StateSpinnerStatus.HAVING_LOCATIONS,
                    )
                ),
                isDifferentShippingAddressChecked = true,
            )
        )
    }

    @Test
    fun `Should update viewState with state code instead of name if state code is NOT on states list`() {
        testBlocking {
            whenever(dataStore.getStates(any())).thenReturn(emptyList())
        }
        val stateCode = "stateCode"

        addressViewModel.start(mapOf(SHIPPING to shippingAddress))
        addressViewModel.onStateSelected(SHIPPING, stateCode)

        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    SHIPPING to AddressSelectionState(
                        address = shippingAddress.copy(state = AmbiguousLocation.Raw(stateCode)),
                        stateSpinnerStatus = StateSpinnerStatus.RAW_VALUE,
                    )
                ),
                isDifferentShippingAddressChecked = true,
            )
        )
    }

    @Test
    fun `Should trigger country selection event if country selector clicked`() {
        addressViewModel.onCountrySpinnerClicked(SHIPPING)

        assertThat(addressViewModel.event.value).isEqualTo(
            ShowCountrySelector(
                SHIPPING,
                listOf(newCountry.toAppModel(), newCountryWithoutStates.toAppModel())
            )
        )
    }

    @Test
    fun `Should trigger state selection event if state selector clicked`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress))
        addressViewModel.onCountrySelected(SHIPPING, countryCode = newCountry.code)
        addressViewModel.onStateSpinnerClicked(SHIPPING)

        assertThat(addressViewModel.event.value).isEqualTo(ShowStateSelector(SHIPPING, listOf(newState.toAppModel())))
    }

    @Test
    fun `Should show done button if billing address has been edited`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress, BILLING to shippingAddress))

        assertThat(addressViewModel.shouldEnableDoneButton.value).isFalse
        addressViewModel.onFieldEdited(BILLING, Field.FirstName, "new first name")
        assertThat(addressViewModel.shouldEnableDoneButton.value).isTrue
    }

    @Test
    fun `Should show done button if shipping address has been edited`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress, BILLING to shippingAddress))

        assertThat(addressViewModel.shouldEnableDoneButton.value).isFalse
        addressViewModel.onFieldEdited(SHIPPING, Field.FirstName, "new first name")
        assertThat(addressViewModel.shouldEnableDoneButton.value).isTrue
    }

    @Test
    fun `Should show done button if adding different shipping address has been disabled`() {
        addressViewModel.start(
            mapOf(
                SHIPPING to shippingAddress.copy(firstName = "Different shipping"),
                BILLING to shippingAddress.copy(firstName = "Different billing")
            )
        )

        assertThat(addressViewModel.shouldEnableDoneButton.value).isFalse
        addressViewModel.onDifferentShippingAddressChecked(false)
        assertThat(addressViewModel.shouldEnableDoneButton.value).isTrue
    }

    @Test
    fun `given shipping differs from billing, when started, then different shipping address is checked`() {
        addressViewModel.start(
            mapOf(
                SHIPPING to shippingAddress,
                BILLING to shippingAddress.copy(firstName = "Different billing")
            )
        )

        assertThat(addressViewModel.isDifferentShippingAddressChecked.value).isTrue
    }

    @Test
    fun `given no separate shipping address, when started, then different shipping address is unchecked`() {
        addressViewModel.start(
            mapOf(
                SHIPPING to Address.EMPTY,
                BILLING to shippingAddress
            )
        )

        assertThat(addressViewModel.isDifferentShippingAddressChecked.value).isFalse
    }

    @Test
    fun `given different shipping address disabled, when a field is edited, then it stays disabled`() {
        addressViewModel.start(
            mapOf(
                SHIPPING to shippingAddress.copy(firstName = "Different shipping"),
                BILLING to shippingAddress.copy(firstName = "Different billing")
            )
        )
        addressViewModel.onDifferentShippingAddressChecked(false)

        addressViewModel.onFieldEdited(BILLING, Field.City, "New city")

        assertThat(addressViewModel.isDifferentShippingAddressChecked.value).isFalse
    }

    @Test
    fun `when different shipping address is toggled, then the choice is stored in the persisted view state`() {
        addressViewModel.start(
            mapOf(
                SHIPPING to shippingAddress.copy(firstName = "Different shipping"),
                BILLING to shippingAddress.copy(firstName = "Different billing")
            )
        )

        addressViewModel.onDifferentShippingAddressChecked(false)

        assertThat(addressViewModel.viewStateData.liveData.value?.isDifferentShippingAddressChecked).isFalse
    }

    @Test
    fun `given switch was disabled, when recreated after process death, then the choice is preserved`() {
        val initialState = mapOf(
            SHIPPING to shippingAddress,
            BILLING to shippingAddress.copy(firstName = "Different billing")
        )
        addressViewModel.start(initialState)
        addressViewModel.onDifferentShippingAddressChecked(false)

        // Simulate process death: a new ViewModel restores from the same SavedStateHandle, then start()
        // runs again with the populated shipping address still present in the draft. The stored choice
        // must win over re-deriving it from the shipping address.
        val recreatedViewModel = AddressViewModel(
            savedStateHandle,
            selectedSite,
            dataStore,
            GetLocations(dataStore),
            featureFlagRepository,
            observeCustomerAccountDescription
        )
        recreatedViewModel.shouldEnableDoneButton.observeForever(mock())
        recreatedViewModel.start(initialState)

        assertThat(recreatedViewModel.isDifferentShippingAddressChecked.value).isFalse
    }

    @Test
    fun `when clearSelectedAddress, then initialise with empty address`() = testBlocking {
        addressViewModel.clearSelectedAddress()

        assertThat(addressViewModel.viewStateData.liveData.value).isEqualTo(
            expectedViewState(
                addressSelectionStates = mapOf(
                    BILLING to AddressSelectionState(
                        address = Address.EMPTY,
                        stateSpinnerStatus = StateSpinnerStatus.DISABLED,
                    ),
                    SHIPPING to AddressSelectionState(
                        address = Address.EMPTY,
                        stateSpinnerStatus = StateSpinnerStatus.DISABLED,
                    )
                ),
                isDifferentShippingAddressChecked = false,
            )
        )
    }

    private fun expectedViewState(
        addressSelectionStates: Map<AddressViewModel.AddressType, AddressSelectionState> = emptyMap(),
        isLoading: Boolean = false,
        isDifferentShippingAddressChecked: Boolean? = null,
    ) = ViewState(
        addressSelectionStates = addressSelectionStates,
        isLoading = isLoading,
        isBetterCustomerSearchEnabled = false,
        isDifferentShippingAddressChecked = isDifferentShippingAddressChecked,
    )

    @Test
    fun `when onDeleteCustomerClicked, then emit DeleteCustomer event`() {
        addressViewModel.onDeleteCustomerClicked()

        assertThat(addressViewModel.event.value).isEqualTo(AddressViewModel.DeleteCustomer)
    }

    @Test
    fun `given an order with an account, when started, then the account is loaded`() = testBlocking {
        whenever(observeCustomerAccountDescription(5L)).thenReturn(flowOf("Customer #5", "Ann Lee"))

        addressViewModel.start(mapOf(SHIPPING to shippingAddress), customerId = 5L)

        assertThat(addressViewModel.viewStateData.liveData.value?.customerAccountDescription).isEqualTo("Ann Lee")
        assertThat(addressViewModel.shouldRemoveCustomerAccount.getOrAwaitValue()).isFalse()
    }

    @Test
    fun `given a guest order, when started, then no account is loaded`() {
        addressViewModel.start(mapOf(SHIPPING to shippingAddress))

        verify(observeCustomerAccountDescription, never()).invoke(any())
    }

    @Test
    fun `when the account is removed, then it is removed on save without editing the address`() {
        whenever(observeCustomerAccountDescription(5L)).thenReturn(flowOf("Customer #5"))
        addressViewModel.start(mapOf(SHIPPING to shippingAddress), customerId = 5L)

        addressViewModel.onRemoveCustomerAccountClicked()

        assertThat(addressViewModel.shouldRemoveCustomerAccount.getOrAwaitValue()).isTrue()
        assertThat(addressViewModel.isAnyAddressEdited.getOrAwaitValue()).isFalse()
    }

    @Test
    fun `given the account was removed, when the screen is closed, then the removal is discarded`() {
        whenever(observeCustomerAccountDescription(5L)).thenReturn(flowOf("Customer #5"))
        addressViewModel.start(mapOf(SHIPPING to shippingAddress), customerId = 5L)
        addressViewModel.onRemoveCustomerAccountClicked()

        addressViewModel.onScreenDetached()

        assertThat(addressViewModel.shouldRemoveCustomerAccount.getOrAwaitValue()).isFalse()
    }

    @Test
    fun `given the states are loading, when the account changes, then the changes are kept`() = testBlocking {
        val states = CompletableDeferred<List<WCLocationModel>>()
        dataStore.stub { on { getStates(any()) }.doSuspendableAnswer { states.await() } }
        whenever(observeCustomerAccountDescription(5L)).thenReturn(flowOf("Customer #5", "Ann Lee"))
        addressViewModel.start(mapOf(SHIPPING to shippingAddress), customerId = 5L)
        addressViewModel.onRemoveCustomerAccountClicked()

        states.complete(emptyList())

        val viewState = addressViewModel.viewStateData.liveData.value
        assertThat(viewState?.customerAccountDescription).isEqualTo("Ann Lee")
        assertThat(viewState?.isCustomerAccountRemoved).isTrue()
        assertThat(viewState?.addressSelectionStates).isNotEmpty()
    }
}
