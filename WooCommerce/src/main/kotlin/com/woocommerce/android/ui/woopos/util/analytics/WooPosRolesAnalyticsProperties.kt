package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.lock.WooPosInactivityLockTimeout
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.PINFailureReason
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal fun wooPosOperatorAnalyticsProperties(
    accessControlMode: String?,
    capabilities: Set<WooPosCapability>?,
): Map<String, Any> = buildMap {
    accessControlMode?.let { put("access_control_mode", it) }
    capabilities?.let { put("operator_pos_capabilities", Json.encodeToString(it.map { it.identifier }.sorted())) }
}

internal fun wooPosPINFailureProperties(reason: PINFailureReason, waitSecondsRemaining: Long?): Map<String, Any> =
    buildMap {
        put("reason", reason.value)
        waitSecondsRemaining?.let { put("wait_seconds_remaining", it) }
    }

internal val WooPosInactivityLockTimeout.analyticsValue: String
    get() = if (this == WooPosInactivityLockTimeout.NEVER) "never" else minutes.toString()

internal val WooPosLockPreferences.analyticsProperties: Map<String, Any>
    get() = mapOf(
        "lock_on_background" to locksInBackground,
        "lock_after_sale" to locksAfterSale,
        "inactivity_timeout" to inactivityTimeout.analyticsValue,
    )
