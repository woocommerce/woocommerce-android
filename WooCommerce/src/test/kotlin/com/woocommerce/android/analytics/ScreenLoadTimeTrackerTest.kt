package com.woocommerce.android.analytics

import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

class ScreenLoadTimeTrackerTest {
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private var currentTime = START_TIME

    private val sut = ScreenLoadTimeTracker(
        event = AnalyticsEvent.ORDER_LIST_WAITING_TIME_LOADED,
        conditions = setOf(Condition.FIRST, Condition.SECOND),
        analyticsTracker = analyticsTracker,
        currentTimeInMillis = { currentTime }
    )

    @Test
    fun `given started, when all conditions load, then event is tracked with waiting time in seconds`() {
        // GIVEN
        sut.start()
        currentTime = START_TIME + 1500

        // WHEN
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker).track(
            AnalyticsEvent.ORDER_LIST_WAITING_TIME_LOADED,
            mapOf(AnalyticsTracker.KEY_WAITING_TIME to 1.5)
        )
    }

    @Test
    fun `given started, when only some conditions load, then event is not tracked`() {
        // GIVEN
        sut.start()

        // WHEN
        sut.onLoaded(Condition.FIRST)

        // THEN
        verify(analyticsTracker, never()).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given aborted, when all conditions load, then event is not tracked`() {
        // GIVEN
        sut.start()
        sut.abort()

        // WHEN
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, never()).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given not started, when all conditions load, then event is not tracked`() {
        // WHEN
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, never()).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given event tracked, when a condition loads again, then event is not tracked again`() {
        // GIVEN
        sut.start()
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // WHEN
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, times(1)).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given aborted mid-load, when started again and all conditions load, then event is not tracked`() {
        // GIVEN
        sut.start()
        sut.onLoaded(Condition.FIRST)
        sut.abort()

        // WHEN
        sut.start()
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, never()).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given aborted before start, when started and all conditions load, then event is not tracked`() {
        // GIVEN
        sut.abort()

        // WHEN
        sut.start()
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, never()).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    @Test
    fun `given event tracked, when started again and conditions load again, then event is not tracked again`() {
        // GIVEN
        sut.start()
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // WHEN
        sut.start()
        sut.onLoaded(Condition.FIRST)
        sut.onLoaded(Condition.SECOND)

        // THEN
        verify(analyticsTracker, times(1)).track(any<AnalyticsEvent>(), any<Map<String, *>>())
    }

    private enum class Condition { FIRST, SECOND }

    private companion object {
        const val START_TIME = 10_000L
    }
}
