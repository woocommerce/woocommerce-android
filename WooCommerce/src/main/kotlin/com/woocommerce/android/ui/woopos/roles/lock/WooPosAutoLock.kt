package com.woocommerce.android.ui.woopos.roles.lock

import androidx.annotation.MainThread
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.LockReason
import com.woocommerce.android.ui.woopos.util.analytics.WooPosElapsedTime
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import javax.inject.Inject

@MainThread
@ActivityRetainedScoped
class WooPosAutoLock @Inject constructor(
    private val accessSession: WooPosAccessSession,
    private val lockSettings: WooPosLockSettings,
    private val selectedSite: SelectedSite,
    private val clock: WooPosElapsedTime,
) {
    private val userActivity = MutableStateFlow(0L)
    private val foregrounded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var inactivityDeadline: Long? = null
    internal class PaymentOwner

    internal enum class PaymentActivity { Idle, Collecting, TapToPay, Refund, Unconfirmed }

    private val activePayments = mutableMapOf<PaymentOwner, PaymentActivity>()
    private val _isPaymentInProgress = MutableStateFlow(false)
    val isPaymentInProgress: StateFlow<Boolean> = _isPaymentInProgress.asStateFlow()
    private val capturingPayments = mutableSetOf<PaymentOwner>()
    private val _isCapturingPayment = MutableStateFlow(false)

    // The card is being charged and it can't be cancelled.
    val isCapturingPayment: StateFlow<Boolean> = _isCapturingPayment.asStateFlow()
    private val _blocksExit = MutableStateFlow(false)
    internal val blocksExit = _blocksExit.asStateFlow()
    private val isUnlocked: Boolean get() = accessSession.state.value is WooPosAccessSessionState.Unlocked

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun lockAfterInactivity() {
        combine(selectedSite.observe(), accessSession.state) { site, session ->
            site?.id?.takeIf { session is WooPosAccessSessionState.Unlocked }
        }
            .distinctUntilChanged()
            .flatMapLatest { id ->
                if (id == null) {
                    flowOf(null)
                } else {
                    combine(lockSettings.preferences(id), isPaymentInProgress, userActivity) { preferences, paying, _ ->
                        preferences.inactivityTimeout.duration.takeUnless { paying }
                    }
                }
            }
            .map { timeout -> timeout?.let { clock.milliseconds() + it.inWholeMilliseconds } }
            .combine(foregrounded.onStart { emit(Unit) }) { deadline, _ -> deadline }
            .collectLatest { deadline ->
                inactivityDeadline = deadline
                if (deadline == null) return@collectLatest
                delay((deadline - clock.milliseconds()).coerceAtLeast(0))
                lockAfterDeadline()
            }
    }

    // The timer's delay pauses in deep sleep, so the deadline is checked again when the app returns.
    suspend fun onAppForegrounded() {
        if (inactivityDeadline?.let { clock.milliseconds() >= it } == true) {
            lockAfterDeadline()
        } else {
            foregrounded.emit(Unit)
        }
    }

    private suspend fun lockAfterDeadline() {
        inactivityDeadline = null
        if (!isUnlocked || isPaymentInProgress.value) return
        // Locking changes the state that restarts the timer, so it must finish first.
        withContext(NonCancellable) { accessSession.lock(LockReason.INACTIVITY) }
    }

    fun onUserActivity() {
        userActivity.update { it + 1 }
    }

    internal fun onPaymentActivityChanged(owner: PaymentOwner, activity: PaymentActivity) {
        val finishedRefund = if (activity == PaymentActivity.Idle) {
            activePayments.remove(owner) == PaymentActivity.Refund
        } else {
            activePayments[owner] = activity
            false
        }
        _blocksExit.value = activePayments.isNotEmpty()
        _isPaymentInProgress.value = activePayments.values.any { it != PaymentActivity.Unconfirmed }
        if (finishedRefund && activePayments.isEmpty()) {
            inactivityDeadline = null
            onUserActivity()
        }
    }

    internal fun onPaymentCapturingChanged(owner: PaymentOwner, isCapturing: Boolean) {
        if (isCapturing) capturingPayments.add(owner) else capturingPayments.remove(owner)
        _isCapturingPayment.value = capturingPayments.isNotEmpty()
    }

    internal suspend fun <T> duringPayment(submit: suspend () -> T): T {
        val owner = PaymentOwner()
        onPaymentActivityChanged(owner, PaymentActivity.Collecting)
        return try {
            submit()
        } finally {
            onPaymentActivityChanged(owner, PaymentActivity.Idle)
        }
    }

    suspend fun onAppBackgrounded() {
        // Stripe's Tap to Pay screen runs in another process, so showing it also stops this app's activities.
        if (PaymentActivity.TapToPay in activePayments.values) return
        if (isUnlocked && preferences().locksInBackground) lockUnlockedSession(LockReason.BACKGROUND)
    }

    suspend fun onNewOrderStarted() {
        if (isUnlocked && preferences().locksAfterSale) lockUnlockedSession(LockReason.AFTER_SALE)
    }

    suspend fun lockManually() {
        if (!isPaymentInProgress.value) accessSession.lock()
    }

    private suspend fun preferences(): WooPosLockPreferences =
        selectedSite.getOrNull()?.id?.let { lockSettings.preferences(it).first() } ?: WooPosLockPreferences()

    private suspend fun lockUnlockedSession(reason: LockReason) {
        if (isUnlocked) accessSession.lock(reason)
    }
}
