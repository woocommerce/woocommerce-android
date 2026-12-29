package com.woocommerce.android.ui.orders.details.editing.address

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import androidx.core.view.updateMargins
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.switchmaterial.SwitchMaterial
import com.woocommerce.android.R
import com.woocommerce.android.databinding.FragmentBaseEditAddressBinding
import com.woocommerce.android.extensions.handleResult
import com.woocommerce.android.extensions.navigateSafely
import com.woocommerce.android.extensions.takeIfNotEqualTo
import com.woocommerce.android.model.Address
import com.woocommerce.android.model.Location
import com.woocommerce.android.model.UiDimen
import com.woocommerce.android.ui.compose.theme.WooTheme
import com.woocommerce.android.ui.orders.creation.views.bindEditFields
import com.woocommerce.android.ui.orders.creation.views.update
import com.woocommerce.android.ui.orders.customeraccount.CustomerAccountRow
import com.woocommerce.android.ui.orders.details.OrderDetailFragmentDirections
import com.woocommerce.android.ui.orders.details.editing.BaseOrderEditingFragment
import com.woocommerce.android.ui.searchfilter.SearchFilterItem
import com.woocommerce.android.util.UiHelpers.getPxOfUiDimen
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.combineWith
import dagger.hilt.android.AndroidEntryPoint
import org.wordpress.android.util.ActivityUtils

@AndroidEntryPoint
abstract class BaseAddressEditingFragment :
    BaseOrderEditingFragment(R.layout.fragment_base_edit_address) {
    companion object {
        const val TAG = "BaseEditAddressFragment"
        const val SELECT_COUNTRY_REQUEST = "select_country_request"
        const val SELECT_STATE_REQUEST = "select_state_request"
    }

    private val addressViewModel by viewModels<AddressViewModel>()

    abstract val storedAddress: Address
    abstract val customerId: Long
    abstract val addressType: AddressViewModel.AddressType
    abstract fun onViewBound(binding: FragmentBaseEditAddressBinding)

    private var _binding: FragmentBaseEditAddressBinding? = null
    protected val binding get() = _binding!!

    protected lateinit var replicateAddressSwitch: SwitchMaterial

    val addressDraft: Address
        get() = addressViewModel
            .viewStateData
            .liveData
            .value
            ?.addressSelectionStates
            ?.get(addressType)
            ?.address
            ?: Address.EMPTY

    protected val shouldRemoveCustomerAccount: Boolean
        get() = addressViewModel.shouldRemoveCustomerAccount.value ?: false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentBaseEditAddressBinding.bind(view)
        setupToolbar()
        if (customerId > 0L) {
            binding.form.root.addView(createCustomerAccountView(), 0)
        }
        replicateAddressSwitch = SwitchMaterial(requireContext())
        _binding?.form?.root?.addView(replicateAddressSwitch)
        replicateAddressSwitch.apply {
            val verticalMargin = getPxOfUiDimen(context, UiDimen.UiDimenRes(R.dimen.major_100))
            (layoutParams as ViewGroup.MarginLayoutParams).updateMargins(
                left = verticalMargin,
                right = verticalMargin
            )
        }

        replicateAddressSwitch.setOnCheckedChangeListener { _, isChecked ->
            sharedViewModel.onReplicateAddressSwitchChanged(isChecked)
        }
        onPrepareMenu()
        bindTextWatchers()

        binding.form.countrySpinner.setClickListener {
            addressViewModel.onCountrySpinnerClicked(addressType)
        }

        binding.form.stateSpinner.setClickListener {
            addressViewModel.onStateSpinnerClicked(addressType)
        }

        addressViewModel.start(
            initialState = mapOf(addressType to storedAddress),
            customerId = customerId
        )

        setupObservers()
        setupResultHandlers()
        onViewBound(binding)
    }

    private fun createCustomerAccountView() = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val viewState by addressViewModel.viewStateData.liveData.observeAsState()
            WooTheme {
                CustomerAccountRow(
                    accountDescription = viewState?.customerAccountDescription
                        ?.takeIf { viewState?.isCustomerAccountRemoved != true },
                    onRemoveClicked = addressViewModel::onRemoveCustomerAccountClicked,
                )
            }
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            onMenuItemSelected(menuItem)
        }
        // Set up the toolbar menu
        binding.toolbar.inflateMenu(R.menu.menu_done)
        doneMenuItem = binding.toolbar.menu.findItem(R.id.menu_done)
        setupToolbarMenu()
    }

    private fun setupToolbarMenu() {
        binding.toolbar.setNavigationOnClickListener {
            onExitRequested()
        }
    }

    override fun hasChanges() =
        (addressDraft != storedAddress) || replicateAddressSwitch.isChecked || shouldRemoveCustomerAccount

    override fun onStop() {
        sharedViewModel.onReplicateAddressSwitchChanged(false)
        activity?.let {
            ActivityUtils.hideKeyboard(it)
        }
        super.onStop()
    }

    override fun onDetach() {
        addressViewModel.onScreenDetached()
        super.onDetach()
    }

    private fun bindTextWatchers() {
        binding.form.bindEditFields(
            addressType,
            onFieldEdited = { addressType, field, value ->
                addressViewModel.onFieldEdited(addressType, field, value)
            }
        )
    }

    private fun showCountrySearchScreen(countries: List<Location>) {
        val action = OrderDetailFragmentDirections.actionSearchFilterFragment(
            items = countries.map {
                SearchFilterItem(
                    name = it.name,
                    value = it.code
                )
            }.toTypedArray(),
            hint = getString(R.string.shipping_label_edit_address_country_search_hint),
            requestKey = SELECT_COUNTRY_REQUEST,
            title = getString(R.string.shipping_label_edit_address_country)
        )
        findNavController().navigateSafely(action)
    }

    private fun showStateSearchScreen(states: List<Location>) {
        val action = OrderDetailFragmentDirections.actionSearchFilterFragment(
            items = states.map {
                SearchFilterItem(
                    name = it.name,
                    value = it.code
                )
            }.toTypedArray(),
            hint = getString(R.string.shipping_label_edit_address_state_search_hint),
            requestKey = SELECT_STATE_REQUEST,
            title = getString(R.string.shipping_label_edit_address_state)
        )
        findNavController().navigateSafely(action)
    }

    private fun setupObservers() {
        addressViewModel.viewStateData.observe(viewLifecycleOwner) { old, new ->
            val newCountryStatePair = new.addressSelectionStates[addressType]

            new.isLoading.takeIfNotEqualTo(old?.isLoading) {
                binding.progressBar.isVisible = it
            }
            newCountryStatePair?.let { binding.form.update(it) }
        }

        sharedViewModel.viewStateData.liveData.combineWith(
            addressViewModel.isAnyAddressEdited,
            addressViewModel.shouldRemoveCustomerAccount
        ) { sharedViewState, isAddressEdited, shouldRemoveCustomerAccount ->
            isAddressEdited == true ||
                sharedViewState?.replicateBothAddressesToggleActivated == true ||
                shouldRemoveCustomerAccount == true
        }.observe(viewLifecycleOwner) { shouldShowDoneButton ->
            doneMenuItem?.isVisible = shouldShowDoneButton
        }

        addressViewModel.event.observe(viewLifecycleOwner) { event ->
            when (event) {
                is AddressViewModel.ShowStateSelector -> showStateSearchScreen(event.states)
                is AddressViewModel.ShowCountrySelector -> showCountrySearchScreen(event.countries)
                is MultiLiveEvent.Event.ShowSnackbar -> {
                    uiMessageResolver.showSnack(event.message)
                }
                is AddressViewModel.Exit -> {
                    saveChanges()
                    navigateUp()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setupResultHandlers() {
        handleResult<String>(SELECT_COUNTRY_REQUEST) {
            addressViewModel.onCountrySelected(addressType, it)
        }
        handleResult<String>(SELECT_STATE_REQUEST) {
            addressViewModel.onStateSelected(addressType, it)
        }
    }
}
