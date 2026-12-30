package com.woocommerce.android.ui.woopos.util.analytics

import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.analytics.IAnalyticsEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class WooPosAnalyticsTracker @Inject constructor(
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val commonPropertiesProvider: WooPosAnalyticsCommonPropertiesProvider
) {
    suspend fun track(analytics: IAnalyticsEvent) {
        withContext(Dispatchers.IO) {
            when (analytics) {
                is WooPosAnalyticsEvent.Event -> enqueue(analytics)

                is WooPosAnalyticsEvent.Error -> {
                    analytics.addProperties(commonPropertiesProvider.commonProperties)
                    analyticsTrackerWrapper.track(
                        analytics,
                        analytics.properties,
                        analytics.errorContext.simpleName,
                        analytics.errorType,
                        analytics.errorDescription
                    )
                }

                else -> error("Unknown analytics event type: $analytics")
            }
        }
    }

    fun enqueue(event: WooPosAnalyticsEvent.Event) {
        event.addProperties(commonPropertiesProvider.commonProperties)
        analyticsTrackerWrapper.track(event, event.properties)
    }
}
