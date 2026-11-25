package com.woocommerce.android

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.android.volley.VolleyLog
import com.woocommerce.android.config.RemoteConfigRepository
import com.woocommerce.android.extensions.getCurrentProcessName
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import com.yarolegovich.wellsql.WellSql
import dagger.Lazy
import dagger.android.AndroidInjector
import dagger.android.DispatchingAndroidInjector
import dagger.android.HasAndroidInjector
import javax.inject.Inject

open class WooCommerce : Application(), HasAndroidInjector, Configuration.Provider {
    @Inject lateinit var androidInjector: DispatchingAndroidInjector<Any>

    // inject it lazily to avoid creating it before initializing WellSql
    @Inject lateinit var appInitializer: Lazy<AppInitializer>

    @Inject lateinit var remoteConfigRepository: Lazy<RemoteConfigRepository>

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        // Stripe Tap to Pay library starts it's own process. That causes the crash:
        //  > Caused by: java.lang.IllegalStateException: Default FirebaseApp is not initialized in this process
        //  > com.woocommerce.android:stripetaptopay Make sure to call FirebaseApp.initializeApp(Context) first.
        // In this case we don't want to initialize any Firebase (or any at all) features of the app in their process.
        if (getCurrentProcessName() == "${BuildConfig.APPLICATION_ID}:$TAP_TO_PAY_STRIPE_PROCESS_NAME_SUFFIX") {
            observePaymentActivityVisibility()
            return
        }

        // Disables Volley debug logging on release build and prevents the "Marker added to finished log" crash
        // https://github.com/woocommerce/woocommerce-android/issues/817
        if (!BuildConfig.DEBUG) {
            VolleyLog.DEBUG = false
        }

        val wellSqlConfig = WooWellSqlConfig(applicationContext)
        WellSql.init(wellSqlConfig)

        remoteConfigRepository.get().fetchRemoteConfig()

        appInitializer.get().init(this)
    }

    private fun observePaymentActivityVisibility() {
        val visible = mutableSetOf<Activity>()
        ContextCompat.registerReceiver(
            this,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.hasExtra(POS_RESTORE_PRESENTATION)) WooPosActivity.confirmPresentationReturn(intent)
                }
            },
            IntentFilter(POS_PAYMENT_VISIBILITY_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                val inPOS = activity.getSystemService(ActivityManager::class.java).appTasks.any {
                    it.taskInfo?.let { task ->
                        @Suppress("DEPRECATION")
                        val taskId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) task.taskId else task.id
                        taskId == activity.taskId &&
                            task.baseIntent.component?.className == WooPosActivity::class.java.name
                    } == true
                }
                if (inPOS) WooPosActivity.retainPresentation(activity)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activity.setRecentsScreenshotEnabled(!inPOS)
                } else if (inPOS) {
                    activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                visible.add(activity)
                reportVisibility(true)
            }
            override fun onActivityStopped(activity: Activity) {
                visible.remove(activity)
                if (visible.isEmpty() && !activity.isChangingConfigurations) reportVisibility(false)
            }
            private fun reportVisibility(isVisible: Boolean) {
                sendBroadcast(
                    Intent(POS_PAYMENT_VISIBILITY_ACTION).setPackage(packageName)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        .putExtra(POS_PAYMENT_VISIBLE, isVisible)
                )
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun androidInjector(): AndroidInjector<Any> = androidInjector

    companion object {
        internal const val POS_PAYMENT_VISIBILITY_ACTION = "com.woocommerce.android.POS_PAYMENT_VISIBILITY"
        internal const val POS_PAYMENT_VISIBLE = "visible"
        internal const val POS_RESTORE_PRESENTATION = "restore_presentation"
        internal const val POS_PRESENTATION_REPLY = "presentation_reply"
        internal const val POS_PRESENTATION_TASK = "presentation_task"
        internal const val TAP_TO_PAY_STRIPE_PROCESS_NAME_SUFFIX = "stripetaptopay"
    }
}
