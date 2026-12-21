package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.ui.analytics.ranges.NotSupportedGranularity
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.store.WCStatsStore.StatsGranularity
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class VisitorsCountTest : BaseUnitTest() {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    @Test
    fun `given a quarter range, when fetching the visitors count, then the months are added up`() = testBlocking {
        QUARTER_TYPES.forEach { type ->
            // GIVEN
            val statsRepository: StatsRepository = mock()
            val selection = type.toSelection()
            whenever(statsRepository.fetchVisitorStats(selection.currentRange, StatsGranularity.MONTHS, true))
                .thenReturn(Result.success(MONTHLY_VISITORS))

            // WHEN
            val result = statsRepository.fetchVisitorsCount(selection, forced = true)

            // THEN
            assertThat(result).describedAs(type.name).isEqualTo(Result.success(60))
            verify(statsRepository, never()).fetchTotalVisitorStats(any(), any(), any())
        }
    }

    @Test
    fun `given a range with a summary period, when fetching the visitors count, then only the summary is used`() =
        testBlocking {
            SUMMARY_GRANULARITIES.forEach { (type, granularity) ->
                // GIVEN
                val statsRepository: StatsRepository = mock()
                val selection = type.toSelection()
                whenever(statsRepository.fetchTotalVisitorStats(selection.currentRange.end, granularity, true))
                    .thenReturn(Result.success(SUMMARY_VISITORS))

                // WHEN
                val result = statsRepository.fetchVisitorsCount(selection, forced = true)

                // THEN
                assertThat(result).describedAs(type.name).isEqualTo(Result.success(SUMMARY_VISITORS))
                verify(statsRepository, never()).fetchVisitorStats(any(), any(), any())
            }
        }

    @Test
    fun `given a custom range of two days, when fetching the visitors count, then it fails as not supported`() =
        testBlocking {
            // GIVEN
            val statsRepository: StatsRepository = mock()
            val selection = SelectionType.CUSTOM.toSelection(
                start = GregorianCalendar(2026, Calendar.DECEMBER, 18).time,
                end = GregorianCalendar(2026, Calendar.DECEMBER, 19, 23, 59, 59).time
            )

            // WHEN
            val result = statsRepository.fetchVisitorsCount(selection, forced = true)

            // THEN
            assertThat(result.exceptionOrNull()).isInstanceOf(NotSupportedGranularity::class.java)
            verifyNoInteractions(statsRepository)
        }

    @Test
    fun `given forced is false, when fetching the visitors count, then the requests are not forced`() = testBlocking {
        // GIVEN
        val statsRepository: StatsRepository = mock()
        val today = SelectionType.TODAY.toSelection()
        val lastQuarter = SelectionType.LAST_QUARTER.toSelection()
        whenever(statsRepository.fetchTotalVisitorStats(any(), any(), any()))
            .thenReturn(Result.success(SUMMARY_VISITORS))
        whenever(statsRepository.fetchVisitorStats(any(), any(), any()))
            .thenReturn(Result.success(MONTHLY_VISITORS))

        // WHEN
        statsRepository.fetchVisitorsCount(today, forced = false)
        statsRepository.fetchVisitorsCount(lastQuarter, forced = false)

        // THEN
        verify(statsRepository).fetchTotalVisitorStats(today.currentRange.end, StatsGranularity.DAYS, false)
        verify(statsRepository).fetchVisitorStats(lastQuarter.currentRange, StatsGranularity.MONTHS, false)
    }

    @Test
    fun `given the request fails, when fetching the visitors count, then the same failure is returned`() =
        testBlocking {
            // GIVEN
            val statsRepository: StatsRepository = mock()
            val summaryError = Exception("summary")
            val monthsError = Exception("months")
            whenever(statsRepository.fetchTotalVisitorStats(any(), any(), any()))
                .thenReturn(Result.failure(summaryError))
            whenever(statsRepository.fetchVisitorStats(any(), any(), any()))
                .thenReturn(Result.failure(monthsError))

            // WHEN
            val summaryResult = statsRepository.fetchVisitorsCount(SelectionType.TODAY.toSelection(), forced = true)
            val monthsResult =
                statsRepository.fetchVisitorsCount(SelectionType.LAST_QUARTER.toSelection(), forced = true)

            // THEN
            assertThat(summaryResult.exceptionOrNull()).isSameAs(summaryError)
            assertThat(monthsResult.exceptionOrNull()).isSameAs(monthsError)
        }

    private fun SelectionType.toSelection(
        start: Date = REFERENCE_DATE,
        end: Date = REFERENCE_DATE
    ): StatsTimeRangeSelection = generateSelectionData(
        referenceStartDate = start,
        referenceEndDate = end,
        calendar = Calendar.getInstance(Locale.US),
        locale = Locale.US
    )

    private companion object {
        const val SUMMARY_VISITORS = 7
        val REFERENCE_DATE: Date = GregorianCalendar(2026, Calendar.DECEMBER, 20, 13, 0).time
        val MONTHLY_VISITORS = mapOf("2026-10-01" to 10, "2026-11-01" to 20, "2026-12-01" to 30)
        val QUARTER_TYPES = listOf(SelectionType.LAST_QUARTER, SelectionType.QUARTER_TO_DATE)
        val SUMMARY_GRANULARITIES = mapOf(
            SelectionType.TODAY to StatsGranularity.DAYS,
            SelectionType.YESTERDAY to StatsGranularity.DAYS,
            SelectionType.LAST_WEEK to StatsGranularity.WEEKS,
            SelectionType.WEEK_TO_DATE to StatsGranularity.WEEKS,
            SelectionType.LAST_MONTH to StatsGranularity.MONTHS,
            SelectionType.MONTH_TO_DATE to StatsGranularity.MONTHS,
            SelectionType.LAST_YEAR to StatsGranularity.YEARS,
            SelectionType.YEAR_TO_DATE to StatsGranularity.YEARS
        )
    }
}
