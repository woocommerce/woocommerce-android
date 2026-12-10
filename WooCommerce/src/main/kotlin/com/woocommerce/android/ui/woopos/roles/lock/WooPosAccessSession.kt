package com.woocommerce.android.ui.woopos.roles.lock

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.LockReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.PINFailureReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.wooPosOperatorAnalyticsProperties
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@MainThread
@ActivityRetainedScoped
class WooPosAccessSession @Inject constructor(
    private val featureFlagRepository: FeatureFlagRepository,
    private val selectedSite: SelectedSite,
    private val rateLimiter: WooPosLocalRateLimiter,
    private val analytics: WooPosRolesAnalyticsTracker,
    private val lockSettings: WooPosLockSettings,
) {
    @Volatile private var rolesEnabledSnapshot: Boolean? = null
    private val _state = MutableStateFlow<WooPosAccessSessionState>(
        WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Initializing)
    )
    val state = _state.asStateFlow()

    // Store commit guards read the session off main; mutations stay on main.
    private val localSiteId: Int? = selectedSite.getOrNull()?.id

    @Volatile private var retired = false

    private val generation = MutableStateFlow(0L)
    private val logoutVersion = rateLimiter.logoutVersion
    private val initialLogoutVersion = logoutVersion.value
    internal val approvalScopeChanges = combine(state, generation, logoutVersion) { _, _, _ -> Unit }

    val rolesEnabled: Boolean get() = rolesEnabledSnapshot == true && isSessionCurrent

    val isEnabled: Boolean get() = _state.value != WooPosAccessSessionState.Unprotected

    internal fun canSetUpPINs(): Boolean = rolesEnabled && allows(WooPosCapability.MANAGE_STORE_SETTINGS)

    @AnyThread
    fun allows(capability: WooPosCapability): Boolean =
        isSessionCurrent && _state.value.allows(capability)

    /** Retains presentation state through a lock; this does not authorize actions while locked. */
    @AnyThread
    internal fun canRetainProtectedState(capability: WooPosCapability): Boolean =
        isSessionCurrent && (_state.value.isLocked || allows(capability))

    @get:AnyThread
    private val isSessionCurrent: Boolean
        get() = !retired && initialLogoutVersion == logoutVersion.value && localSiteId == selectedSite.getOrNull()?.id

    @AnyThread
    internal fun approvalScope(): ApprovalScope? {
        val id = localSiteId ?: return null
        return if (_state.value is WooPosAccessSessionState.Unlocked && isSessionCurrent) {
            ApprovalScope(id, generation.value)
        } else {
            null
        }
    }

    internal suspend fun approvalWait(scope: ApprovalScope): Result<Long> =
        rateLimiter.remainingSeconds(scope.siteId)

    internal suspend fun approve(
        scope: ApprovalScope,
        pin: String,
        capability: WooPosCapability,
    ): WooPosLocalRateLimiterResult {
        if (approvalScope() != scope) return WooPosLocalRateLimiterResult.Unavailable
        return rateLimiter.authenticate(scope.siteId, pin, capability)
    }

    internal data class ApprovalScope(val siteId: Int, val generation: Long)

    internal fun approvalAnalyticsProperties(): Map<String, Any> =
        if (approvalScope() != null) {
            wooPosOperatorAnalyticsProperties("local", _state.value.activeRole?.capabilities)
        } else {
            emptyMap()
        }

    suspend fun initialize() = initialize(retrying = false)

    private suspend fun initialize(retrying: Boolean) {
        if (rolesEnabledSnapshot == false || retired) return
        val id = localSiteId
        val initialEntry = id == null && !retrying && _state.value.status == WooPosPINEntryStatus.Initializing
        val request = ++generation.value
        if (id == null || !isSessionCurrent) {
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            if (initialEntry) trackLock(LockReason.ENTRY)
            return
        }
        val protection = rateLimiter.isProtectionEnabled(id)
        if (!isCurrent(request)) return
        if (resolveRolesEnabled(protection)) {
            val previous = _state.value
            _state.value = stateAfterProtectionRead(protection)
            val protect = protection.getOrDefault(true)
            val saved = lockSettings.setPOSActive(id, protect) { isCurrent(request) }
            if (!isCurrent(request)) return
            if (!saved && protect) {
                _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            }
            if (_state.value.isLocked) {
                trackInitializationLock(previous, retrying)
                refreshWait()
            }
        } else {
            _state.value = WooPosAccessSessionState.Unprotected
        }
    }

    private fun resolveRolesEnabled(protection: Result<Boolean>): Boolean {
        if (rolesEnabledSnapshot == null) {
            rolesEnabledSnapshot = protection.getOrDefault(true) ||
                featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ROLES)
        }
        return rolesEnabledSnapshot == true
    }

    internal suspend fun preparePINActivation(canCommit: () -> Boolean): Boolean {
        val id = localSiteId ?: return false
        return lockSettings.setPOSActive(id, true) {
            isSessionCurrent && state.value == WooPosAccessSessionState.Unprotected && canCommit()
        }
    }

    internal suspend fun end(): Boolean {
        if (retired) return false
        if (rolesEnabledSnapshot == false) {
            retired = true
            generation.value++
            return true
        }
        val protected = isEnabled
        val id = localSiteId ?: return !protected
        retired = true
        generation.value++
        val cleared = lockSettings.setPOSActive(id, false) {
            id == selectedSite.getOrNull()?.id && initialLogoutVersion == logoutVersion.value
        }
        if (!cleared && protected) {
            retired = false
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
        }
        return cleared || !protected
    }

    private fun stateAfterProtectionRead(protection: Result<Boolean>): WooPosAccessSessionState = when {
        protection.isFailure -> WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
        !protection.getOrThrow() -> WooPosAccessSessionState.Unprotected
        _state.value is WooPosAccessSessionState.Unlocked -> _state.value
        else -> WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
    }

    suspend fun lock(reason: LockReason = LockReason.MANUAL) {
        if (!isEnabled) return
        val wasUnlocked = _state.value is WooPosAccessSessionState.Unlocked
        generation.value++
        _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        if (wasUnlocked) trackLock(reason)
        refreshWait()
    }

    internal suspend fun retryStorage() {
        if (_state.value.status != WooPosPINEntryStatus.StorageUnavailable) return
        _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Initializing)
        initialize(retrying = true)
    }

    private fun trackLock(reason: LockReason) {
        if (rolesEnabled) analytics.track(Event.Locked(reason))
    }

    private fun trackInitializationLock(previous: WooPosAccessSessionState, retrying: Boolean) {
        when {
            previous is WooPosAccessSessionState.Unlocked -> trackLock(LockReason.FAIL_CLOSED)
            !retrying && (!previous.isLocked || previous.status == WooPosPINEntryStatus.Initializing) ->
                trackLock(LockReason.ENTRY)
        }
    }

    suspend fun unlock(pin: String) {
        if (rolesEnabledSnapshot != true || _state.value is WooPosAccessSessionState.Unlocked) return
        val status = _state.value.status
        if (status is WooPosPINEntryStatus.Wait || status == WooPosPINEntryStatus.StorageUnavailable) return
        authenticate { id -> rateLimiter.authenticate(id, pin) }
    }

    suspend fun refreshWait() {
        val current = _state.value as? WooPosAccessSessionState.Locked ?: return
        val id = localSiteId
        if (id == null) {
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            return
        }
        val request = generation.value
        val wait = rateLimiter.remainingSeconds(id)
        if (!isCurrent(request) || _state.value != current) return
        _state.value = WooPosAccessSessionState.Locked(
            when {
                wait.isFailure -> WooPosPINEntryStatus.StorageUnavailable
                current.status == WooPosPINEntryStatus.StorageUnavailable -> WooPosPINEntryStatus.StorageUnavailable
                wait.getOrThrow() > 0 -> WooPosPINEntryStatus.Wait(wait.getOrThrow())
                current.status == WooPosPINEntryStatus.Incorrect -> WooPosPINEntryStatus.Incorrect
                else -> WooPosPINEntryStatus.Idle
            },
        )
    }

    private suspend fun authenticate(action: suspend (Int) -> WooPosLocalRateLimiterResult) {
        val previous = _state.value
        val request = ++generation.value
        val id = localSiteId
        if (id == null || !isCurrent(request)) {
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            return
        }
        if (previous.isLocked) _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        val result = try {
            action(id)
        } catch (e: CancellationException) {
            if (isCurrent(request)) _state.value = previous
            throw e
        }
        currentCoroutineContext().ensureActive()
        if (!isCurrent(request)) return
        completeAuthentication(id, request, result, previous.isLocked)
    }

    private suspend fun completeAuthentication(
        id: Int,
        request: Long,
        result: WooPosLocalRateLimiterResult,
        wasLocked: Boolean,
    ) {
        if (result is WooPosLocalRateLimiterResult.Authenticated ||
            result == WooPosLocalRateLimiterResult.ProtectionOff
        ) {
            val saved = lockSettings.setPOSActive(id, result is WooPosLocalRateLimiterResult.Authenticated) {
                isCurrent(request)
            }
            if (!isCurrent(request)) return
            if (!saved) {
                _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
                return
            }
        }
        _state.value = when (result) {
            is WooPosLocalRateLimiterResult.Authenticated -> WooPosAccessSessionState.Unlocked(result.role)
            is WooPosLocalRateLimiterResult.Incorrect -> WooPosAccessSessionState.Locked(
                if (result.remainingSeconds > 0) {
                    WooPosPINEntryStatus.Wait(result.remainingSeconds)
                } else {
                    WooPosPINEntryStatus.Incorrect
                },
            )
            is WooPosLocalRateLimiterResult.Waiting ->
                WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Wait(result.remainingSeconds))
            WooPosLocalRateLimiterResult.ProtectionOff -> WooPosAccessSessionState.Unprotected
            WooPosLocalRateLimiterResult.Unavailable ->
                WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
        }
        trackUnlockResult(wasLocked, result, id)
    }

    private suspend fun trackUnlockResult(
        wasLocked: Boolean,
        result: WooPosLocalRateLimiterResult,
        id: Int,
    ) {
        if (!isSessionCurrent) return
        if (!wasLocked) return
        when (result) {
            is WooPosLocalRateLimiterResult.Authenticated -> {
                val preferences = lockSettings.preferences(id).first()
                if (id == selectedSite.getOrNull()?.id && isSessionCurrent) {
                    analytics.track(Event.UnlockSuccess(result.role, preferences))
                }
            }
            is WooPosLocalRateLimiterResult.Incorrect -> analytics.track(
                Event.UnlockFailed(
                    if (result.remainingSeconds > 0) PINFailureReason.RATE_LIMITED else PINFailureReason.INCORRECT_PIN,
                    result.remainingSeconds.takeIf { it > 0 },
                )
            )
            is WooPosLocalRateLimiterResult.Waiting -> analytics.track(
                Event.UnlockFailed(PINFailureReason.RATE_LIMITED, result.remainingSeconds)
            )
            WooPosLocalRateLimiterResult.Unavailable -> analytics.track(
                Event.UnlockFailed(PINFailureReason.VERIFICATION_ERROR)
            )
            WooPosLocalRateLimiterResult.ProtectionOff -> Unit
        }
    }

    private fun isCurrent(request: Long): Boolean = request == generation.value && isSessionCurrent
}
