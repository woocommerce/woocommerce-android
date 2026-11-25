package com.woocommerce.android.util

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Bundle

class ApplicationLifecycleMonitor(
    private val lifecycleListener: ApplicationLifecycleListener
) : Application.ActivityLifecycleCallbacks, ComponentCallbacks2 {
    interface ApplicationLifecycleListener {
        fun onAppComesFromBackground()
        fun onFirstActivityResumed(activity: Activity)
        fun onActivityResumed(activity: Activity)
        fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?)
        fun onActivityStarted(activity: Activity)
        fun onAppGoesToBackground()
    }

    private enum class LastApplicationState {
        BACKGROUND, FOREGROUND
    }

    private var lastState = LastApplicationState.BACKGROUND
    private var firstActivityResumed = true

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityResumed(activity: Activity) {
        if (lastState == LastApplicationState.BACKGROUND) {
            lastState = LastApplicationState.FOREGROUND
            lifecycleListener.onAppComesFromBackground()
        }

        if (firstActivityResumed) {
            firstActivityResumed = false
            lifecycleListener.onFirstActivityResumed(activity)
        }

        lifecycleListener.onActivityResumed(activity)
    }

    override fun onActivityStarted(activity: Activity) = lifecycleListener.onActivityStarted(activity)

    override fun onActivityDestroyed(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, bundle: Bundle) {}

    override fun onActivityStopped(activity: Activity) {}

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) =
        lifecycleListener.onActivityCreated(activity, savedInstanceState)

    override fun onConfigurationChanged(configuration: Configuration) {}

    @Deprecated("Parent method is deprecated, so this method has to be also deprecated")
    override fun onLowMemory() {}

    override fun onTrimMemory(level: Int) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            lastState = LastApplicationState.BACKGROUND
            lifecycleListener.onAppGoesToBackground()
        }
    }
}
