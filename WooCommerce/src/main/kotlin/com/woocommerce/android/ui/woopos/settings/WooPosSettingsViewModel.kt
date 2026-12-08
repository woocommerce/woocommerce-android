package com.woocommerce.android.ui.woopos.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.home.ChildToParentEvent
import com.woocommerce.android.ui.woopos.home.ParentToChildrenEvent
import com.woocommerce.android.ui.woopos.home.WooPosChildrenToParentEventReceiver
import com.woocommerce.android.ui.woopos.home.WooPosParentToChildrenEventSender
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.settings.categories.WooPosSettingsCategory
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.HardwareTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.HelpTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.LocalCatalogTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.PaymentsTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.SettingsClosed
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.SettingsOpened
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event.StoreDetailsTapped
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.DeviceSecurityGuideSource
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosSettingsViewModel @Inject constructor(
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val rolesAnalytics: WooPosRolesAnalyticsTracker,
    private val childToParentEventReceiver: WooPosChildrenToParentEventReceiver,
    private val parentToChildEventSender: WooPosParentToChildrenEventSender,
    private val accessSession: WooPosAccessSession,
    private val selectedSite: SelectedSite,
    savedState: SavedStateHandle,
    featureFlagRepository: FeatureFlagRepository,
) : ViewModel() {
    private val _state: MutableStateFlow<WooPosSettingsState> = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = savedState.get<String>(SETTINGS_CATEGORY_KEY)
            ?.let { WooPosSettingsCategory.valueOf(it) }
            ?.let { WooPosSettingsState(selectedCategory = it, showingDetail = true) }
            ?: WooPosSettingsState(),
        key = KEY_STATE,
    )
    val state: StateFlow<WooPosSettingsState> = _state

    init {
        val isSecurityOpen = _state.value.currentDestination is WooPosSettingsDetailDestination.Security ||
            _state.value.dialogState is WooPosSettingsDialogState.AppPinningGuideDialog
        if (isSecurityOpen && !featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ROLES)) {
            _state.value = WooPosSettingsState()
        }
        if (_state.value.dialogState is WooPosSettingsDialogState.PinSetupDialog) hideDialog()
        listenToChildEvents()
        closeAppPinningGuideWithoutAccess()
    }

    private fun closeAppPinningGuideWithoutAccess() {
        viewModelScope.launch {
            combine(accessSession.approvalScopeChanges, selectedSite.observe()) { _, site -> site?.id }
                .collect { siteId ->
                    _state.update { current ->
                        val guide = current.dialogState as? WooPosSettingsDialogState.AppPinningGuideDialog
                        val canResume = accessSession.canRetainProtectedState(WooPosCapability.MANAGE_STORE_SETTINGS)
                        if (guide != null && (guide.siteId != siteId || !canResume)) {
                            WooPosSettingsState()
                        } else {
                            current
                        }
                    }
                }
        }
    }

    private fun listenToChildEvents() {
        viewModelScope.launch {
            childToParentEventReceiver.events.collect { event ->
                when (event) {
                    is ChildToParentEvent.SettingsEvent.ShowSyncErrorDialog -> {
                        showSyncErrorDialog(event.errorMessage, event.isServerPermissionsError)
                    }
                    is ChildToParentEvent.SettingsEvent.ShowCardReaderConnectionDialog -> {
                        showCardReaderConnectionDialog()
                    }
                    is ChildToParentEvent.SettingsEvent.ShowCardReaderUpdateDialog -> {
                        showCardReaderUpdateDialog()
                    }
                    is ChildToParentEvent.SettingsEvent.ShowReceiptPrinterSetupDialog -> {
                        showReceiptPrinterSetupDialog()
                    }
                    else -> Unit
                }
            }
        }
    }

    fun onRetrySyncFromDialogClicked() {
        hideDialog()
        viewModelScope.launch {
            parentToChildEventSender.sendToChildren(ParentToChildrenEvent.SettingsEvent.RetrySyncRequested)
        }
    }

    fun onCategorySelected(category: WooPosSettingsCategory) {
        trackCategorySelection(category)
        _state.update { currentState ->
            currentState.copy(
                selectedCategory = category,
                currentDestination = category.rootDestination,
                showingDetail = true,
            )
        }
    }

    fun dismissDetail() {
        _state.update { currentState ->
            currentState.copy(showingDetail = false)
        }
    }

    private fun trackCategorySelection(category: WooPosSettingsCategory) {
        val event = when (category) {
            WooPosSettingsCategory.SECURITY -> return
            WooPosSettingsCategory.STORE -> StoreDetailsTapped
            WooPosSettingsCategory.PAYMENTS -> PaymentsTapped
            WooPosSettingsCategory.LOCAL_CATALOG -> LocalCatalogTapped
            WooPosSettingsCategory.HARDWARE -> HardwareTapped
            WooPosSettingsCategory.HELP -> HelpTapped
        }
        viewModelScope.launch {
            analyticsTracker.track(event)
        }
    }

    fun navigateToDetail(destination: WooPosSettingsDetailDestination) {
        _state.update { currentState ->
            currentState.copy(currentDestination = destination)
        }
    }

    fun navigateBack() {
        _state.update { currentState ->
            val parentDestination = currentState.currentDestination.parentDestination
            if (parentDestination != null) {
                currentState.copy(currentDestination = parentDestination)
            } else {
                currentState
            }
        }
    }

    fun showPinSetupDialog(role: WooPosLocalRole, changingPIN: Boolean) {
        _state.update { it.copy(dialogState = WooPosSettingsDialogState.PinSetupDialog(role, changingPIN)) }
    }

    fun showAppPinningGuide() {
        if (_state.value.dialogState is WooPosSettingsDialogState.AppPinningGuideDialog) return
        val source = if (_state.value.dialogState is WooPosSettingsDialogState.PinSetupDialog) {
            DeviceSecurityGuideSource.PIN_SETUP
        } else {
            DeviceSecurityGuideSource.SECURITY
        }
        val siteId = selectedSite.getOrNull()?.id
        val dialog = if (siteId != null && accessSession.allows(WooPosCapability.MANAGE_STORE_SETTINGS)) {
            WooPosSettingsDialogState.AppPinningGuideDialog(WooPosAppPinningGuideSlide.SEARCH_SETTINGS, siteId)
        } else {
            WooPosSettingsDialogState.Hidden
        }
        _state.update { it.copy(dialogState = dialog) }
        if (dialog is WooPosSettingsDialogState.AppPinningGuideDialog) {
            rolesAnalytics.track(WooPosAnalyticsEvent.Event.DeviceSecurityGuideOpened(source))
        }
    }

    fun showAppPinningGuideSlide(slide: WooPosAppPinningGuideSlide) {
        _state.update {
            if (it.dialogState is WooPosSettingsDialogState.AppPinningGuideDialog) {
                it.copy(dialogState = it.dialogState.copy(slide = slide))
            } else {
                it
            }
        }
    }

    fun showProductInfoDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.ProductsInfoDialog)
        }
        viewModelScope.launch {
            analyticsTracker.track(WooPosAnalyticsEvent.Event.SimpleProductExplanationDialogShown)
        }
    }

    fun showScanningSetupDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.ScanningSetupDialog)
        }
    }

    fun showSyncErrorDialog(errorMessage: String, isServerPermissionsError: Boolean = false) {
        _state.update { currentState ->
            currentState.copy(
                dialogState = WooPosSettingsDialogState.SyncErrorDialog(errorMessage, isServerPermissionsError)
            )
        }
    }

    fun showCardReaderConnectionDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.CardReaderConnectionDialog)
        }
    }

    fun showCardReaderUpdateDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.CardReaderUpdateDialog)
        }
    }

    fun showReceiptPrinterSetupDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.ReceiptPrinterSetupDialog)
        }
    }

    fun hideDialog() {
        _state.update { currentState ->
            currentState.copy(dialogState = WooPosSettingsDialogState.Hidden)
        }
    }

    fun onSettingsOpened() {
        viewModelScope.launch {
            analyticsTracker.track(SettingsOpened)
        }
    }

    fun onSettingsClosed() {
        viewModelScope.launch {
            analyticsTracker.track(SettingsClosed)
        }
    }

    private companion object {
        const val KEY_STATE = "woo_pos_settings_view_state"
    }
}
