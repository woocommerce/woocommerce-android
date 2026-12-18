package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.ui.woopos.roles.WooPosCapability
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosInactivityLockTimeout
import com.woocommerce.android.ui.woopos.roles.lock.WooPosLockPreferences
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.DeviceSecurityGuideSource
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEventConstant.PINFailureReason
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosRolesAnalyticsPropertiesTest {
    @Test
    fun `given capabilities in any order, when encoded, then one sorted JSON String is emitted`() {
        // GIVEN
        val capabilities = linkedSetOf(WooPosCapability.VIEW_ORDERS, WooPosCapability.PROCESS_SALES)

        // WHEN
        val properties = wooPosOperatorAnalyticsProperties("local", capabilities)

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(
            mapOf(
                "access_control_mode" to "local",
                "operator_pos_capabilities" to "[\"woocommerce_pos_process_sales\",\"woocommerce_pos_view_orders\"]",
            )
        )
    }

    @Test
    fun `given unknown access mode and no active operator, when encoded, then both properties are omitted`() {
        // WHEN
        val properties = wooPosOperatorAnalyticsProperties(null, null)

        // THEN
        assertThat(properties).isEmpty()
    }

    @Test
    fun `given a known empty capability set, when encoded, then it differs from unknown capabilities`() {
        // WHEN
        val properties = wooPosOperatorAnalyticsProperties(null, emptySet())

        // THEN
        assertThat(properties).containsExactlyInAnyOrderEntriesOf(mapOf("operator_pos_capabilities" to "[]"))
    }

    @Test
    fun `given any inactivity option, when changed, then the new value is a String with minutes or never`() {
        // GIVEN
        val expected = listOf("never", "1", "2", "5", "10", "15")

        // WHEN
        val events = WooPosInactivityLockTimeout.entries.map {
            Event.LockSettingChanged("inactivity_timeout", it.analyticsValue)
        }

        // THEN
        assertThat(events.map { it.properties["new_value"] }).containsExactlyElementsOf(expected)
        events.forEach { assertThat(it.properties["new_value"]).isInstanceOf(String::class.java) }
    }

    @Test
    fun `given Boolean switch changes, when encoded, then every new value is a lowercase String`() {
        // GIVEN
        val switches = listOf("lock_on_background", "lock_after_sale")

        // WHEN
        val events = switches.flatMap { setting ->
            listOf(false, true).map { Event.LockSettingChanged(setting, it.toString()) }
        }

        // THEN
        assertThat(events.map { it.properties["new_value"] }).containsExactly("false", "true", "false", "true")
        events.forEach { assertThat(it.properties["new_value"]).isInstanceOf(String::class.java) }
    }

    @Test
    fun `given applied lock settings, when unlock succeeds, then snapshots retain native Boolean types`() {
        // GIVEN
        val preferences = WooPosLockPreferences(
            locksInBackground = false,
            locksAfterSale = true,
            inactivityTimeout = WooPosInactivityLockTimeout.NEVER,
        )

        // WHEN
        val properties = Event.UnlockSuccess(WooPosLocalRole.CASHIER, preferences).properties

        // THEN
        assertThat(properties).containsEntry("access_control_mode", "local")
        assertThat(properties).containsEntry("lock_on_background", false)
        assertThat(properties).containsEntry("lock_after_sale", true)
        assertThat(properties).containsEntry("inactivity_timeout", "never")
        assertThat(properties["operator_pos_capabilities"]).isEqualTo(
            "[\"woocommerce_pos_apply_coupons\",\"woocommerce_pos_process_sales\",\"woocommerce_pos_view_orders\"]"
        )
    }

    @Test
    fun `given a verification error without wait, when encoding PIN failures, then reason is shared and wait is absent`() {
        // WHEN
        val unlock = Event.UnlockFailed(PINFailureReason.VERIFICATION_ERROR)
        val approval = Event.ApprovalFailed(WooPosCapability.ISSUE_REFUNDS, PINFailureReason.VERIFICATION_ERROR)

        // THEN
        assertThat(unlock.properties).containsExactlyInAnyOrderEntriesOf(mapOf("reason" to "verification_error"))
        assertThat(approval.properties).containsExactlyInAnyOrderEntriesOf(
            mapOf("required_capability" to "woocommerce_pos_issue_refunds", "reason" to "verification_error")
        )
    }

    @Test
    fun `given an enforced wait, when encoding PIN failures, then remaining seconds are native integers`() {
        // WHEN
        val unlock = Event.UnlockFailed(PINFailureReason.RATE_LIMITED, 30L)
        val approval = Event.ApprovalFailed(WooPosCapability.EXIT_POS, PINFailureReason.RATE_LIMITED, 30L)

        // THEN
        assertThat(unlock.properties).containsEntry("reason", "rate_limited")
        assertThat(unlock.properties).containsEntry("wait_seconds_remaining", 30L)
        assertThat(approval.properties).containsEntry("reason", "rate_limited")
        assertThat(approval.properties).containsEntry("wait_seconds_remaining", 30L)
    }

    @Test
    fun `given either guide source, when opening the Android guide, then method is App Pinning`() {
        // WHEN
        val setup = Event.DeviceSecurityGuideOpened(DeviceSecurityGuideSource.PIN_SETUP)
        val security = Event.DeviceSecurityGuideOpened(DeviceSecurityGuideSource.SECURITY)

        // THEN
        assertThat(setup.properties).containsExactlyInAnyOrderEntriesOf(
            mapOf("method" to "app_pinning", "source" to "pin_setup")
        )
        assertThat(security.properties).containsExactlyInAnyOrderEntriesOf(
            mapOf("method" to "app_pinning", "source" to "security")
        )
    }

    @Test
    fun `given an approval requester snapshot, when requesting and granting, then both retain the same properties`() {
        // GIVEN
        val requester = wooPosOperatorAnalyticsProperties("local", WooPosLocalRole.CASHIER.capabilities)

        // WHEN
        val requested = Event.ApprovalRequested(WooPosCapability.ISSUE_REFUNDS, requester)
        val granted = Event.ApprovalGranted(WooPosCapability.ISSUE_REFUNDS, requester)

        // THEN
        assertThat(requested.properties).isEqualTo(granted.properties)
        assertThat(granted.properties).containsEntry("required_capability", "woocommerce_pos_issue_refunds")
        assertThat(granted.properties["operator_pos_capabilities"]).isEqualTo(
            "[\"woocommerce_pos_apply_coupons\",\"woocommerce_pos_process_sales\",\"woocommerce_pos_view_orders\"]"
        )
    }
}
