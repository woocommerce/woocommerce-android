package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.app.ActivityManager
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosAppPinningStatusTest {
    @Test
    fun `given Android user pinning, when status is read, then App Pinning is active`() {
        assertThat(isWooPosAppPinned(ActivityManager.LOCK_TASK_MODE_PINNED)).isTrue()
    }

    @Test
    fun `given a managed kiosk, when status is read, then App Pinning is inactive`() {
        assertThat(isWooPosAppPinned(ActivityManager.LOCK_TASK_MODE_LOCKED)).isFalse()
    }

    @Test
    fun `given no lock task, when status is read, then App Pinning is inactive`() {
        assertThat(isWooPosAppPinned(ActivityManager.LOCK_TASK_MODE_NONE)).isFalse()
    }

    @Test
    fun `given unavailable Android status, when status is read, then App Pinning is inactive`() {
        assertThat(isWooPosAppPinned(null)).isFalse()
    }
}
