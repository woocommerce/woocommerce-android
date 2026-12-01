package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stripe's Tap to Pay Activity runs in another process, outside the main ProcessLifecycleOwner. */
object WooPosPaymentActivityMonitor {
    private const val ACTION = "com.woocommerce.android.POS_PAYMENT_ACTIVITY_VISIBILITY"
    private const val VISIBLE = "visible"
    private const val PROCESS = "process"
    private val sdkVisible = MutableStateFlow(false)
    val isVisible = sdkVisible.asStateFlow()

    private var watchedProcess: Pair<IBinder, IBinder.DeathRecipient>? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    fun register(application: Application) = registerPaymentActivities(application)

    // A manifest receiver wakes the cached main process when the Tap to Pay screen stops.
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION) return
            watchedProcess?.let { (process, recipient) -> process.unlinkToDeath(recipient, 0) }
            watchedProcess = null
            sdkVisible.value = intent.getBooleanExtra(VISIBLE, false)
            if (!sdkVisible.value) return
            val process = intent.extras?.getBinder(PROCESS) ?: run {
                sdkVisible.value = false
                return
            }
            val recipient = IBinder.DeathRecipient {
                mainHandler.post {
                    if (watchedProcess?.first === process) {
                        watchedProcess = null
                        sdkVisible.value = false
                    }
                }
            }
            try {
                process.linkToDeath(recipient, 0)
                watchedProcess = process to recipient
            } catch (_: android.os.RemoteException) {
                sdkVisible.value = false
            }
        }
    }

    private fun registerPaymentActivities(application: Application) {
        val process = Binder()
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var started = 0

            private fun notifyVisibility() {
                application.sendBroadcast(
                    Intent(application, Receiver::class.java).setAction(ACTION).apply {
                        setPackage(application.packageName)
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtras(Bundle().apply { putBinder(PROCESS, process) })
                        putExtra(VISIBLE, started > 0)
                    }
                )
            }

            override fun onActivityStarted(activity: Activity) {
                started++
                notifyVisibility()
            }

            override fun onActivityStopped(activity: Activity) {
                started--
                if (!activity.isChangingConfigurations || started > 0) notifyVisibility()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
