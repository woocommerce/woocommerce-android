package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.app.ActivityManager
import android.content.Context
import javax.inject.Inject

class WooPosAppPinningState @Inject constructor(private val context: Context) {
    fun isActive(): Boolean? = runCatching {
        when (context.getSystemService(ActivityManager::class.java)?.lockTaskModeState) {
            ActivityManager.LOCK_TASK_MODE_PINNED -> true
            ActivityManager.LOCK_TASK_MODE_NONE, ActivityManager.LOCK_TASK_MODE_LOCKED -> false
            else -> null
        }
    }.getOrNull()
}
