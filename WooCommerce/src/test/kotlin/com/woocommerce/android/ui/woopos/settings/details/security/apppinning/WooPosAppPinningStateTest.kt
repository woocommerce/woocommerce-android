package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.app.ActivityManager
import android.content.Context
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class WooPosAppPinningStateTest {
    private val context: Context = mock()
    private val activityManager: ActivityManager = mock()
    private val state = WooPosAppPinningState(context)

    @Test
    fun `given a running pinned task, when reading device security, then it is active`() {
        // GIVEN
        whenever(context.getSystemService(ActivityManager::class.java)).thenReturn(activityManager)
        whenever(activityManager.lockTaskModeState).thenReturn(ActivityManager.LOCK_TASK_MODE_PINNED)

        // THEN
        assertThat(state.isActive()).isTrue()
    }

    @Test
    fun `given known non-pinning states, when reading device security, then App Pinning is inactive`() {
        // GIVEN
        whenever(context.getSystemService(ActivityManager::class.java)).thenReturn(activityManager)
        whenever(activityManager.lockTaskModeState).thenReturn(
            ActivityManager.LOCK_TASK_MODE_NONE,
            ActivityManager.LOCK_TASK_MODE_LOCKED
        )

        // THEN
        assertThat(state.isActive()).isFalse()
        assertThat(state.isActive()).isFalse()
    }

    @Test
    fun `given no OS service, when reading device security, then the state is unknown`() {
        assertThat(state.isActive()).isNull()
    }

    @Test
    fun `given an OS read failure, when reading device security, then the state is unknown`() {
        // GIVEN
        whenever(context.getSystemService(ActivityManager::class.java)).thenReturn(activityManager)
        whenever(activityManager.lockTaskModeState).thenThrow(SecurityException())

        // THEN
        assertThat(state.isActive()).isNull()
    }
}
