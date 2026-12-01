package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.app.ActivityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay

/** Android can finish pinning after POS resumes, without another lifecycle or focus callback. */
@Composable
fun rememberIsAppPinned(): Boolean {
    val activityManager = LocalContext.current.getSystemService(ActivityManager::class.java)
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val isPinned by produceState(false, activityManager, lifecycleState, isWindowFocused) {
        value = isWooPosAppPinned(activityManager?.lockTaskModeState)
        if (lifecycleState != Lifecycle.State.RESUMED || !isWindowFocused) return@produceState
        while (true) {
            delay(STATUS_REFRESH_MILLIS)
            value = isWooPosAppPinned(activityManager?.lockTaskModeState)
        }
    }
    return isPinned
}

internal fun isWooPosAppPinned(lockTaskMode: Int?): Boolean = lockTaskMode == ActivityManager.LOCK_TASK_MODE_PINNED

private const val STATUS_REFRESH_MILLIS = 1_000L
