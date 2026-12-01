package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.app.ActivityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * Whether Android keeps POS pinned to the screen right now. Pinning starts from Recents, which resumes POS, and
 * unpinning moves focus to the system, so both moments read the state again. Finishing the guide never sets it.
 */
@Composable
fun rememberIsAppPinned(): Boolean {
    val activityManager = LocalContext.current.getSystemService(ActivityManager::class.java)
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    return remember(activityManager, lifecycleState, isWindowFocused) {
        activityManager?.lockTaskModeState?.let { it != ActivityManager.LOCK_TASK_MODE_NONE } == true
    }
}
