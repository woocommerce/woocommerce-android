package com.woocommerce.android.analytics

class ScreenLoadTimeTracker<T>(
    private val event: AnalyticsEvent,
    conditions: Set<T>,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    private val currentTimeInMillis: () -> Long = System::currentTimeMillis
) {
    private val pendingConditions = conditions.toMutableSet()
    private var startedTimestamp: Long? = null
    private var isFinished = false

    fun start() {
        if (isFinished) return
        startedTimestamp = currentTimeInMillis()
    }

    fun onLoaded(condition: T) {
        pendingConditions.remove(condition)
        val started = startedTimestamp ?: return
        if (pendingConditions.isEmpty()) {
            val waitingTime = (currentTimeInMillis() - started).toDouble() / IN_SECONDS
            analyticsTracker.track(event, mapOf(AnalyticsTracker.KEY_WAITING_TIME to waitingTime))
            abort()
        }
    }

    fun abort() {
        isFinished = true
        startedTimestamp = null
    }

    private companion object {
        const val IN_SECONDS = 1000
    }
}
