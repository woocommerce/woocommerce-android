package com.woocommerce.android.ui.woopos.settings.details.security

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_SECURITY_DOC_URL
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.approval.WooPosApprovalAction
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.roles.lock.WooPosInactivityLockTimeout
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockSettings
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.settings.SETTINGS_SECURITY_SOURCE_KEY
import com.woocommerce.android.ui.woopos.settings.details.security.WooPosSettingsSecurityState.Protected
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.SecurityOpenSource
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.analyticsProperties
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Shows the saved PINs, so the toggle only turns off after storage confirms that they are gone. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WooPosSettingsSecurityViewModel @Inject constructor(
    private val selectedSite: SelectedSite,
    private val store: WooPosLocalPINStore,
    private val accessSession: WooPosAccessSession,
    private val lockSettings: WooPosLockSettings,
    private val analytics: WooPosRolesAnalyticsTracker,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow<WooPosSettingsSecurityState>(WooPosSettingsSecurityState.Loading)
    val state: StateFlow<WooPosSettingsSecurityState> = combine(
        _state,
        selectedSite.observe().map { it?.id }.distinctUntilChanged(),
    ) { security, siteId -> security to siteId }
        .flatMapLatest { (security, siteId) ->
            when {
                security !is Protected -> flowOf(security)
                siteId == null -> flowOf(WooPosSettingsSecurityState.Unavailable)
                else -> lockSettings.preferences(siteId).map { security.copy(lockPreferences = it) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WooPosSettingsSecurityState.Loading)
    private var readJob: Job? = null
    private var removalJob: Job? = null

    init {
        viewModelScope.launch { accessSession.state.collect { refresh() } }
    }

    fun onSecurityOpened(): Job = viewModelScope.launch {
        accessSession.state.first { canManagePINs() }
        val source = savedState.get<String>(SETTINGS_SECURITY_SOURCE_KEY)
            ?.let { SecurityOpenSource.valueOf(it) } ?: SecurityOpenSource.SETTINGS
        savedState[SETTINGS_SECURITY_SOURCE_KEY] = SecurityOpenSource.SETTINGS.name
        analytics.track(Event.SecurityOpened(source))
    }

    fun onLearnMoreClicked(): String? {
        if (!canManagePINs()) return null
        analytics.track(Event.RolesLearnMoreTapped)
        return WOO_POS_SECURITY_DOC_URL
    }

    fun refresh() {
        readJob?.cancel()
        readJob = viewModelScope.launch { read()?.let { _state.value = it } }
    }

    fun updateBackgroundLock(enabled: Boolean) = updateLockPreferences { it.copy(locksInBackground = enabled) }

    fun updateAfterSaleLock(enabled: Boolean) = updateLockPreferences { it.copy(locksAfterSale = enabled) }

    fun updateInactivityTimeout(timeout: WooPosInactivityLockTimeout) =
        updateLockPreferences { it.copy(inactivityTimeout = timeout) }

    private fun updateLockPreferences(change: (WooPosLockPreferences) -> WooPosLockPreferences) {
        val id = selectedSite.getOrNull()?.id ?: return
        if (_state.value !is Protected || !canManagePINs()) return
        viewModelScope.launch {
            var changes: Map<String, Any> = emptyMap()
            val saved = lockSettings.update(id) { previous ->
                val updated = change(previous)
                val previousProperties = previous.analyticsProperties
                changes = updated.analyticsProperties.filter { (key, value) -> previousProperties[key] != value }
                updated
            }
            if (saved && isSelected(id)) {
                changes.forEach { (setting, value) ->
                    analytics.track(Event.LockSettingChanged(setting, value.toString()))
                }
            }
            if (isSelected(id) && canManagePINs()) {
                _state.update { state ->
                    if (state is Protected) state.copy(lockPreferencesSaveFailed = !saved) else state
                }
            }
        }
    }

    suspend fun removeProtection(): Boolean = removePIN(WooPosLocalRole.ADMIN)

    internal fun approvalForPINChange(role: WooPosLocalRole): WooPosApprovalAction? = when (role) {
        WooPosLocalRole.ADMIN -> WooPosApprovalAction.ChangeAdminPIN
        WooPosLocalRole.CASHIER -> null
    }

    fun deleteCashierPIN() {
        if (removalJob?.isActive == true) return
        removalJob = viewModelScope.launch { removePIN(WooPosLocalRole.CASHIER) }
    }

    private suspend fun removePIN(role: WooPosLocalRole): Boolean {
        val scope = accessSession.approvalScope() ?: return false
        val requestJob = currentCoroutineContext()[Job] ?: return false
        if (!canRemovePINs(requestJob)) return false
        removalJob = requestJob
        readJob?.cancel()
        val removed = persistRemoval(role, scope, requestJob)
        val protectionRemoved = removed && role == WooPosLocalRole.ADMIN
        try {
            currentCoroutineContext().ensureActive()
            read()?.let { current ->
                _state.value = if (!removed && isSelected(scope.siteId) && current is Protected) {
                    current.copy(removalFailed = true)
                } else {
                    current
                }
            }
            return removed && isSelected(scope.siteId)
        } finally {
            if (protectionRemoved && !requestJob.isActive && isSelected(scope.siteId)) {
                withContext(NonCancellable) { accessSession.initialize() }
            }
        }
    }

    private fun canRemovePINs(requestJob: Job): Boolean {
        val anotherRemovalPending = removalJob?.isActive == true && removalJob !== requestJob
        return _state.value is Protected && canManagePINs() && !anotherRemovalPending
    }

    private suspend fun persistRemoval(
        role: WooPosLocalRole,
        scope: WooPosAccessSession.ApprovalScope,
        requestJob: Job,
    ): Boolean = withContext(NonCancellable) {
        store.removePIN(scope.siteId, role) {
            requestJob.isActive && accessSession.approvalScope() == scope && canManagePINs()
        }.isSuccess.also { removed ->
            if (removed && accessSession.approvalScope() == scope) analytics.track(Event.PINRemoved(role))
        }
    }

    private suspend fun read(): WooPosSettingsSecurityState? {
        if (!canManagePINs()) return WooPosSettingsSecurityState.Restricted
        val id = selectedSite.getOrNull()?.id ?: return WooPosSettingsSecurityState.Unavailable
        val pins = store.getPINs(id)
        currentCoroutineContext().ensureActive()
        if (!isSelected(id)) return null
        val saved = pins.getOrNull()
        return when {
            !canManagePINs() -> WooPosSettingsSecurityState.Restricted
            saved == null -> WooPosSettingsSecurityState.Unavailable
            saved.isEmpty() -> WooPosSettingsSecurityState.Off
            else -> Protected(
                hasCashierPIN = WooPosLocalRole.CASHIER in saved,
                removalFailed = false,
                lockPreferences = WooPosLockPreferences(),
            )
        }
    }

    private fun canManagePINs() = accessSession.allows(WooPosCapability.MANAGE_STORE_SETTINGS)

    private fun isSelected(localSiteId: Int) = localSiteId == selectedSite.getOrNull()?.id
}
