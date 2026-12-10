package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLocalRateLimiter
import com.woocommerce.android.ui.woopos.roles.pin.WooPosLocalPINStore
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningState
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.WooLog
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.delay
import javax.inject.Inject

@ActivityRetainedScoped
class WooPosRolesAnalyticsTracker @Inject constructor(
    private val tracker: WooPosAnalyticsTracker,
    private val flags: FeatureFlagRepository,
    private val store: WooPosLocalPINStore,
    private val selectedSite: SelectedSite,
    private val appPinning: WooPosAppPinningState,
    rateLimiter: WooPosLocalRateLimiter,
) {
    private val logoutVersion = rateLimiter.logoutVersion
    private val initialLogoutVersion = logoutVersion.value
    private val isCurrent: Boolean get() = initialLogoutVersion == logoutVersion.value
    private var deviceSecurity: DeviceSecurityReading? = null

    fun track(event: WooPosAnalyticsEvent.Event) {
        if (!flags.isEnabled(FeatureFlag.WOO_POS_ROLES) || !isCurrent) return
        runCatching { tracker.enqueue(event) }.onFailure {
            WooLog.e(WooLog.T.POS, "Unable to enqueue POS Roles analytics: ${it.javaClass.simpleName}")
        }
    }

    suspend fun loadedProperties(): Map<String, Any> {
        if (!flags.isEnabled(FeatureFlag.WOO_POS_ROLES) || !isCurrent) return emptyMap()
        if (deviceSecurity == null) refreshDeviceSecurityState()
        val id = selectedSite.getOrNull()?.id
        val pins = id?.let { store.getPINs(it).getOrNull() }
        if (!flags.isEnabled(FeatureFlag.WOO_POS_ROLES) || !isCurrent) return emptyMap()
        return buildMap {
            if (id != null && id == selectedSite.getOrNull()?.id && pins != null) {
                put("access_control_mode", if (pins.isEmpty()) "none" else "local")
                put("cashier_pin_configured", WooPosLocalRole.CASHIER in pins)
            }
            deviceSecurity?.initial?.let { put("device_security_active", it) }
        }
    }

    suspend fun observeDeviceSecurity() {
        if (!flags.isEnabled(FeatureFlag.WOO_POS_ROLES)) return
        while (isCurrent) {
            refreshDeviceSecurityState()
            delay(DEVICE_SECURITY_REFRESH_MILLIS)
        }
    }

    internal fun refreshDeviceSecurityState() {
        if (!flags.isEnabled(FeatureFlag.WOO_POS_ROLES) || !isCurrent) return
        val active = appPinning.isActive()
        val previous = deviceSecurity
        deviceSecurity = if (previous == null) {
            DeviceSecurityReading(initial = active, latestKnown = active)
        } else {
            previous.copy(latestKnown = active ?: previous.latestKnown)
        }
        if (active != null && previous?.latestKnown != null && previous.latestKnown != active) {
            track(WooPosAnalyticsEvent.Event.DeviceSecurityStateChanged(active))
        }
    }

    private data class DeviceSecurityReading(val initial: Boolean?, val latestKnown: Boolean?)

    private companion object {
        const val DEVICE_SECURITY_REFRESH_MILLIS = 1_000L
    }
}
