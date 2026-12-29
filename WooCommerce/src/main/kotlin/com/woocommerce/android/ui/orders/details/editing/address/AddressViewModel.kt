package com.woocommerce.android.ui.orders.details.editing.address

import android.os.Parcelable
import androidx.lifecycle.LiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.map
import com.woocommerce.android.R
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.AmbiguousLocation
import com.woocommerce.android.model.GetLocations
import com.woocommerce.android.model.Location
import com.woocommerce.android.model.toAppModel
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.customeraccount.ObserveCustomerAccountDescription
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.StateSpinnerStatus.DISABLED
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.StateSpinnerStatus.HAVING_LOCATIONS
import com.woocommerce.android.ui.orders.details.editing.address.AddressViewModel.StateSpinnerStatus.RAW_VALUE
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.StringUtils
import com.woocommerce.android.viewmodel.LiveDataDelegate
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.combineWith
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import org.wordpress.android.fluxc.store.WCDataStore
import javax.inject.Inject

typealias LocationCode = String

@HiltViewModel
class AddressViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val selectedSite: SelectedSite,
    private val dataStore: WCDataStore,
    private val getLocations: GetLocations,
    private val featureFlagRepository: FeatureFlagRepository,
    private val observeCustomerAccountDescription: ObserveCustomerAccountDescription,
) : ScopedViewModel(savedState) {
    /**
     * Saving more data than necessary into the SavedState has associated risks which were not known at the time this
     * field was implemented - after we ensure we don't save unnecessary data, we can replace @Suppress("OPT_IN_USAGE")
     * with @OptIn(LiveDelegateSavedStateAPI::class).
     */
    @Suppress("OPT_IN_USAGE")
    val viewStateData = LiveDataDelegate(savedState, defaultViewState())
    private var viewState by viewStateData

    private suspend fun getCountries(): List<Location> =
        dataStore.getCountries().map { it.toAppModel() }

    private suspend fun statesAvailableFor(type: AddressType): List<Location> {
        return viewState.addressSelectionStates[type]?.address?.country?.code?.let { locationCode ->
            dataStore.getStates(locationCode)
                .map { it.toAppModel() }
        }.orEmpty()
    }

    private suspend fun statesFor(countryCode: LocationCode): List<Location> {
        return dataStore.getStates(countryCode)
            .map { it.toAppModel() }
    }

    private var hasStarted = false
    private var customerAccountJob: Job? = null
    private var initialState = emptyMap<AddressType, Address>()

    val isAnyAddressEdited: LiveData<Boolean> = viewStateData.liveData.map { viewState ->
        viewState.addressSelectionStates.isNotEmpty() &&
            viewState.addressSelectionStates.mapValues { it.value.address } != initialState
    }

    /**
     * Waits for the address to be loaded, because the address is always saved together with the removal.
     */
    val shouldRemoveCustomerAccount: LiveData<Boolean> = viewStateData.liveData.map { viewState ->
        viewState.isCustomerAccountRemoved && viewState.addressSelectionStates.isNotEmpty()
    }

    val isDifferentShippingAddressChecked: LiveData<Boolean> =
        viewStateData.liveData.map { it.isDifferentShippingAddressChecked ?: false }

    val shouldEnableDoneButton = isAnyAddressEdited.combineWith(
        isDifferentShippingAddressChecked,
        viewStateData.liveData.map { it.addressSelectionStates[AddressType.SHIPPING]?.address }
    ) { isAnyAddressEdited, isDifferentShippingAddressChecked, shippingAddress ->
        val isDifferentShippingAddressDisabled =
            isDifferentShippingAddressChecked == false && (shippingAddress != Address.EMPTY)

        isAnyAddressEdited == true || isDifferentShippingAddressDisabled
    }

    /**
     * The start method is called when the view is created. When the view is recreated (e.g. navigating to country
     * search and back) we don't want this method to be called again, otherwise the ViewModel will replace the newly
     * selected country or state with the previously saved values.
     */
    fun start(initialState: Map<AddressType, Address>, customerId: Long = 0L) {
        if (hasStarted) {
            return
        }
        hasStarted = true
        this.initialState = initialState
        initialize(initialState)
        if (customerId > 0L) {
            customerAccountJob = launch {
                observeCustomerAccountDescription(customerId).collect {
                    viewState = viewState.copy(customerAccountDescription = it)
                }
            }
        }
    }

    fun onRemoveCustomerAccountClicked() {
        viewState = viewState.copy(isCustomerAccountRemoved = true)
    }

    private fun initialize(initialState: Map<AddressType, Address>) {
        // Seed the switch only on a fresh start. When the value is already present (e.g. restored from
        // SavedState after process death) we keep the user's choice instead of re-deriving it.
        if (viewState.isDifferentShippingAddressChecked == null) {
            viewState = viewState.copy(
                isDifferentShippingAddressChecked = initialState[AddressType.SHIPPING]?.let { it != Address.EMPTY }
                    ?: false
            )
        }
        launch {
            if (getCountries().isEmpty()) {
                viewState = viewState.copy(isLoading = true)
                dataStore.fetchCountriesAndStates(selectedSite.get())
                viewState = viewState.copy(isLoading = false)
            }
            // Suspends, so it can't run inside copy(): changes made to the view state in the meantime would be lost
            val addressSelectionStates = initialState.mapValues { initialSingleAddressState ->
                AddressSelectionState(
                    address = initialSingleAddressState.value,
                    stateSpinnerStatus = getStateSpinnerStatus(
                        initialSingleAddressState.value.country.code
                    )
                )
            }
            viewState = viewState.copy(addressSelectionStates = addressSelectionStates)
        }
    }

    fun onDifferentShippingAddressChecked(checked: Boolean) {
        viewState = viewState.copy(isDifferentShippingAddressChecked = checked)
    }

    /**
     * Even when the [BaseAddressEditingFragment] instance is destroyed the instance of [AddressViewModel] will still
     * be alive. That means if the user have selected a country or state, discarded the change and navigated again to
     * [BaseAddressEditingFragment] the discarded values of country and state will be used. Because of that, when the
     * Fragment is detached we must clear these values from the ViewModel. We should also allow the [start] method
     * to be called again.
     */
    fun onScreenDetached() {
        hasStarted = false
        customerAccountJob?.cancel()
        viewState = defaultViewState()
    }

    private fun defaultViewState() = ViewState(
        isBetterCustomerSearchEnabled = featureFlagRepository.isEnabled(FeatureFlag.BETTER_CUSTOMER_SEARCH_M2)
    )

    private suspend fun getStateSpinnerStatus(countryCode: String): StateSpinnerStatus {
        return when {
            countryCode.isBlank() -> DISABLED
            statesFor(countryCode).isNotEmpty() -> HAVING_LOCATIONS
            else -> RAW_VALUE
        }
    }

    fun onCountrySelected(type: AddressType, countryCode: LocationCode) {
        launch {
            val selectedCountry = dataStore.getCountries().firstOrNull { it.code == countryCode }?.toAppModel()
                ?: Location(countryCode, countryCode)
            val stateSpinnerStatus = getStateSpinnerStatus(countryCode)

            viewState = viewState.copy(
                addressSelectionStates = viewState.addressSelectionStates.mapValues { entry ->
                    if (entry.key == type) {
                        entry.value.copy(
                            address = entry.value.address.copy(
                                country = selectedCountry,
                                state = AmbiguousLocation.EMPTY
                            ),
                            stateSpinnerStatus = stateSpinnerStatus
                        )
                    } else {
                        entry.value
                    }
                },
            )
        }
    }

    fun onStateSelected(type: AddressType, selectedStateCode: LocationCode) {
        launch {
            val (_, selectedState) = getLocations(
                countryCode = viewState.addressSelectionStates.getValue(type).address.country.code,
                stateCode = selectedStateCode,
            )

            viewState = viewState.copy(
                addressSelectionStates = viewState.addressSelectionStates.mapValues { entry ->
                    if (entry.key == type) {
                        entry.value.copy(
                            address = entry.value.address.copy(
                                state = selectedState
                            )
                        )
                    } else {
                        entry.value
                    }
                }
            )
        }
    }

    fun onCountrySpinnerClicked(type: AddressType) {
        launch {
            val event = ShowCountrySelector(type, getCountries())
            triggerEvent(event)
        }
    }

    fun onStateSpinnerClicked(type: AddressType) {
        launch {
            val event = ShowStateSelector(type, statesAvailableFor(type))
            triggerEvent(event)
        }
    }

    fun onDeleteCustomerClicked() {
        triggerEvent(DeleteCustomer)
    }

    fun onDoneSelected(addDifferentShippingChecked: Boolean? = null) {
        // order creation/editing will fail if billing email address is invalid
        viewState.addressSelectionStates.get(AddressType.BILLING)?.address?.email?.let { billingEmail ->
            if (billingEmail.isNotEmpty() && !StringUtils.isValidEmail(billingEmail)) {
                triggerEvent(MultiLiveEvent.Event.ShowSnackbar(R.string.email_invalid))
                return
            }
        }

        triggerEvent(
            Exit(
                addresses = viewState.addressSelectionStates.mapValues { statePair ->
                    if (addDifferentShippingChecked == false && statePair.key == AddressType.SHIPPING) {
                        Address.EMPTY
                    } else {
                        statePair.value.address
                    }
                }
            )
        )
    }

    fun onFieldEdited(
        addressType: AddressType,
        field: Field,
        value: String
    ) {
        val currentAddress = viewState.addressSelectionStates.getValue(addressType).address
        val newAddress = when (field) {
            Field.FirstName -> currentAddress.copy(firstName = value)
            Field.LastName -> currentAddress.copy(lastName = value)
            Field.Company -> currentAddress.copy(company = value)
            Field.Phone -> currentAddress.copy(phone = value)
            Field.Address1 -> currentAddress.copy(address1 = value)
            Field.Address2 -> currentAddress.copy(address2 = value)
            Field.City -> currentAddress.copy(city = value)
            Field.State -> currentAddress.copy(state = AmbiguousLocation.Raw(value))
            Field.Zip -> currentAddress.copy(postcode = value)
            Field.Email -> currentAddress.copy(email = value.trim())
        }
        viewState = viewState.copy(
            addressSelectionStates = viewState.addressSelectionStates.mapValues { entry ->
                if (entry.key == addressType) {
                    entry.value.copy(address = newAddress)
                } else {
                    entry.value
                }
            }
        )
    }

    fun clearSelectedAddress() {
        hasStarted = true
        this.initialState = mapOf(
            AddressType.BILLING to Address.EMPTY,
            AddressType.SHIPPING to Address.EMPTY,
        )
        viewState = defaultViewState()
        initialize(initialState)
    }

    @Parcelize
    data class ViewState(
        val customerAccountDescription: String? = null,
        val isCustomerAccountRemoved: Boolean = false,
        val addressSelectionStates: Map<AddressType, AddressSelectionState> = emptyMap(),
        val isLoading: Boolean = false,
        val isBetterCustomerSearchEnabled: Boolean = FeatureFlag.BETTER_CUSTOMER_SEARCH_M2.localValue,
        val isDifferentShippingAddressChecked: Boolean? = null,
    ) : Parcelable

    enum class AddressType {
        SHIPPING, BILLING
    }

    enum class StateSpinnerStatus {
        HAVING_LOCATIONS, RAW_VALUE, DISABLED
    }

    @Parcelize
    data class AddressSelectionState(
        val address: Address,
        val stateSpinnerStatus: StateSpinnerStatus
    ) : Parcelable

    data class ShowCountrySelector(
        val type: AddressType,
        val countries: List<Location>
    ) : MultiLiveEvent.Event()

    data class ShowStateSelector(
        val type: AddressType,
        val states: List<Location>
    ) : MultiLiveEvent.Event()

    data class Exit(
        val addresses: Map<AddressType, Address>
    ) : MultiLiveEvent.Event()

    object DeleteCustomer : MultiLiveEvent.Event()

    enum class Field {
        FirstName, LastName, Company, Phone, Address1, Address2, City, State, Zip, Email
    }
}
