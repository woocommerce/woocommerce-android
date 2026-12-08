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
    featureFlagRepository: FeatureFlagRepository,
    private val selectedSite: SelectedSite,
    private val rateLimiter: WooPosLocalRateLimiter,
    private val analytics: WooPosRolesAnalyticsTracker,
    private val lockSettings: WooPosLockSettings,
) {
    private val flagEnabled = featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ROLES)
    private val _state = MutableStateFlow<WooPosAccessSessionState>(
        if (flagEnabled) {
            WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Initializing)
        } else {
            WooPosAccessSessionState.Unprotected
        }
    )
    val state = _state.asStateFlow()

    // Store commit guards read the session off main; mutations stay on main.
    @Volatile private var localSiteId: Int? = null
    private var hasReportedLock = false
    private var hasStartedSiteSession = false
    private val generation = MutableStateFlow(0L)
    private val logoutVersion = rateLimiter.logoutVersion
    private val initialLogoutVersion = logoutVersion.value
    internal val approvalScopeChanges = combine(state, generation, logoutVersion) { _, _, _ -> Unit }

    val isEnabled: Boolean get() = flagEnabled && _state.value != WooPosAccessSessionState.Unprotected

    internal fun canSetUpPINs(): Boolean = flagEnabled && allows(WooPosCapability.MANAGE_STORE_SETTINGS)

    @AnyThread
    fun allows(capability: WooPosCapability): Boolean =
        !flagEnabled || (isSessionCurrent && _state.value.allows(capability))

    /** Retains presentation state through a lock; this does not authorize actions while locked. */
    @AnyThread
    internal fun canRetainProtectedState(capability: WooPosCapability): Boolean =
        isSessionCurrent && (_state.value.isLocked || allows(capability))

    @get:AnyThread
    private val isSessionCurrent: Boolean
        get() = initialLogoutVersion == logoutVersion.value && localSiteId == selectedSite.getOrNull()?.id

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

    suspend fun initialize() {
        if (!flagEnabled) return
        val wasUnlocked = isSessionCurrent && _state.value is WooPosAccessSessionState.Unlocked
        val id = selectedSite.getOrNull()?.id
        if (id != localSiteId) {
            hasReportedLock = false
            localSiteId = id
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Initializing)
        }
        val request = ++generation.value
        if (id == null) {
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            if (!hasStartedSiteSession) reportLock(LockReason.ENTRY)
            return
        }
        hasStartedSiteSession = true
        val protection = rateLimiter.isProtectionEnabled(id)
        if (!isCurrent(request, id)) return
        _state.value = stateAfterProtectionRead(protection)
        if (_state.value.isLocked) {
            refreshWait()
            if (isCurrent(request, id)) {
                reportLock(if (wasUnlocked && protection.isFailure) LockReason.FAIL_CLOSED else LockReason.ENTRY)
            }
        } else {
            hasReportedLock = false
        }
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
        if (wasUnlocked) reportLock(reason)
        refreshWait()
    }

    private fun reportLock(reason: LockReason) {
        if (hasReportedLock || !isSessionCurrent || !_state.value.isLocked) return
        hasReportedLock = true
        analytics.track(Event.Locked(reason))
    }

    suspend fun unlock(pin: String) {
        if (!flagEnabled || _state.value is WooPosAccessSessionState.Unlocked) return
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
        if (!isCurrent(request, id) || _state.value != current) return
        _state.value = WooPosAccessSessionState.Locked(
            when {
                wait.isFailure -> WooPosPINEntryStatus.StorageUnavailable
                wait.getOrThrow() > 0 -> WooPosPINEntryStatus.Wait(wait.getOrThrow())
                current.status == WooPosPINEntryStatus.Incorrect -> WooPosPINEntryStatus.Incorrect
                current.status == WooPosPINEntryStatus.StorageUnavailable -> WooPosPINEntryStatus.StorageUnavailable
                else -> WooPosPINEntryStatus.Idle
            },
        )
    }

    private suspend fun authenticate(action: suspend (Int) -> WooPosLocalRateLimiterResult) {
        val previous = _state.value
        val request = ++generation.value
        val id = localSiteId ?: selectedSite.getOrNull()?.id
        if (id == null || !isCurrent(request, id)) {
            _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.StorageUnavailable)
            return
        }
        localSiteId = id
        if (previous.isLocked) _state.value = WooPosAccessSessionState.Locked(WooPosPINEntryStatus.Checking)
        val result = try {
            action(id)
        } catch (e: CancellationException) {
            if (isCurrent(request, id)) _state.value = previous
            throw e
        }
        currentCoroutineContext().ensureActive()
        if (!isCurrent(request, id)) return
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
        trackUnlockResult(previous.isLocked, result, request, id)
    }

    private suspend fun trackUnlockResult(
        wasLocked: Boolean,
        result: WooPosLocalRateLimiterResult,
        request: Long,
        id: Int,
    ) {
        if (!isSessionCurrent) return
        if (!_state.value.isLocked) hasReportedLock = false
        if (!wasLocked) return
        when (result) {
            is WooPosLocalRateLimiterResult.Authenticated -> {
                val preferences = lockSettings.preferences(id).first()
                if (isCurrent(request, id) && isSessionCurrent) {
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

    private fun isCurrent(request: Long, id: Int): Boolean =
        request == generation.value && id == selectedSite.getOrNull()?.id
}
