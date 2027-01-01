package com.woocommerce.android.ui.analytics.ranges

import com.woocommerce.android.extensions.endOfCurrentDay
import com.woocommerce.android.extensions.endOfCurrentMonth
import com.woocommerce.android.extensions.endOfCurrentQuarter
import com.woocommerce.android.extensions.endOfCurrentWeek
import com.woocommerce.android.extensions.endOfCurrentYear
import com.woocommerce.android.extensions.startOfCurrentDay
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.CUSTOM
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.LAST_MONTH
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.LAST_QUARTER
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.LAST_WEEK
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.LAST_YEAR
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.MONTH_TO_DATE
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.QUARTER_TO_DATE
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.TODAY
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.WEEK_TO_DATE
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.YEAR_TO_DATE
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType.YESTERDAY
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.commons.stats.StatsTimeRange
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal class StatsTimeRangeSelectionTest {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private val defaultTimeZone: TimeZone = TimeZone.getDefault()
    private lateinit var testTimeZone: TimeZone
    private lateinit var testLocale: Locale
    private lateinit var testCalendar: Calendar

    @Before
    fun setUp() {
        testLocale = Locale.getDefault()
        testTimeZone = TimeZone.getDefault()
        testCalendar = Calendar.getInstance(testLocale)
        testCalendar.timeZone = testTimeZone
        testCalendar.firstDayOfWeek = Calendar.MONDAY
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultTimeZone)
    }

    @Test
    fun `when selection type is year to date, then generate expected date information`() {
        // Given
        val today = midDayFrom("2020-02-29")
        val expectedCurrentEndDate = (testCalendar.clone() as Calendar)
            .apply { time = today }
            .endOfCurrentYear()
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2020-01-01"),
            end = expectedCurrentEndDate
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2019-01-01"),
            end = midDayFrom("2019-02-28")
        )

        // When
        val sut = YEAR_TO_DATE.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is last year, then generate expected date information`() {
        // Given
        val today = midDayFrom("2020-02-29")
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2019-01-01"),
            end = dayEndFrom("2019-12-31")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2018-01-01"),
            end = dayEndFrom("2018-12-31")
        )

        // When
        val sut = LAST_YEAR.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is quarter to date, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-02-15")
        val expectedCurrentEndDate = (testCalendar.clone() as Calendar)
            .apply { time = today }
            .endOfCurrentQuarter()
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-01-01"),
            end = expectedCurrentEndDate
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2021-10-01"),
            end = midDayFrom("2021-11-15")
        )

        // When
        val sut = QUARTER_TO_DATE.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is last quarter, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-05-15")
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-01-01"),
            end = dayEndFrom("2022-03-31")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2021-10-01"),
            end = dayEndFrom("2021-12-31")
        )

        // When
        val sut = LAST_QUARTER.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is month to date, then generate expected date information`() {
        // Given
        val today = midDayFrom("2010-07-31")
        val expectedCurrentEndDate = (testCalendar.clone() as Calendar)
            .apply { time = today }
            .endOfCurrentMonth()
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2010-07-01"),
            end = expectedCurrentEndDate
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2010-06-01"),
            end = midDayFrom("2010-06-30")
        )

        // When
        val sut = MONTH_TO_DATE.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is last month, then generate expected date information`() {
        // Given
        val today = midDayFrom("2010-07-15")
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2010-06-01"),
            end = dayEndFrom("2010-06-30")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2010-05-01"),
            end = dayEndFrom("2010-05-31")
        )

        // When
        val sut = LAST_MONTH.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is week to date, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-07-01")
        val expectedCurrentEndDate = (testCalendar.clone() as Calendar)
            .apply { time = today }
            .endOfCurrentWeek()
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-06-27"),
            end = expectedCurrentEndDate
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2022-06-20"),
            end = midDayFrom("2022-06-24")
        )

        // When
        val sut = WEEK_TO_DATE.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is last week, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-07-01")
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-06-20"),
            end = dayEndFrom("2022-06-26")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2022-06-13"),
            end = dayEndFrom("2022-06-19")
        )

        // When
        val sut = LAST_WEEK.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is today, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-07-01")
        val expectedCurrentEndDate = (testCalendar.clone() as Calendar)
            .apply { time = today }
            .endOfCurrentDay()
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-07-01"),
            end = expectedCurrentEndDate
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2022-06-30"),
            end = midDayFrom("2022-06-30")
        )

        // When
        val sut = TODAY.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is yesterday, then generate expected date information`() {
        // Given
        val today = midDayFrom("2022-07-01")
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-06-30"),
            end = dayEndFrom("2022-06-30")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2022-06-29"),
            end = dayEndFrom("2022-06-29")
        )

        // When
        val sut = YESTERDAY.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `when selection type is custom, then generate expected date information`() {
        // Given
        val expectedCurrentRange = StatsTimeRange(
            start = dayStartFrom("2022-12-05"),
            end = dayEndFrom("2022-12-07")
        )
        val expectedPreviousRange = StatsTimeRange(
            start = dayStartFrom("2022-12-02"),
            end = dayEndFrom("2022-12-04")
        )

        // When
        val sut = CUSTOM.generateSelectionData(
            referenceStartDate = midDayFrom("2022-12-05"),
            referenceEndDate = midDayFrom("2022-12-07"),
            calendar = testCalendar,
            locale = testLocale
        )

        // Then
        assertThat(sut.currentRange).isEqualTo(expectedCurrentRange)
        assertThat(sut.previousRange).isEqualTo(expectedPreviousRange)
    }

    @Test
    fun `given a custom range crossing the DST spring-forward day, when generating selection data, then the previous range has the same number of days`() {
        // GIVEN
        givenDeviceTimeZone("America/New_York")
        val rangeStart = dayStartFrom("2026-03-01")
        val rangeEnd = dayStartFrom("2026-03-10")

        // WHEN
        val sut = CUSTOM.generateSelectionData(
            referenceStartDate = rangeStart,
            referenceEndDate = rangeEnd,
            calendar = testCalendar,
            locale = testLocale
        )

        // THEN
        assertThat(sut.previousRange).isEqualTo(
            StatsTimeRange(
                start = dayStartFrom("2026-02-19"),
                end = dayEndFrom("2026-02-28")
            )
        )
    }

    @Test
    fun `given a previous range crossing the DST fall-back day, when generating selection data, then the previous range has the same number of days`() {
        // GIVEN
        givenDeviceTimeZone("America/New_York")
        val rangeStart = dayStartFrom("2026-11-02")
        val rangeEnd = dayStartFrom("2026-11-08")

        // WHEN
        val sut = CUSTOM.generateSelectionData(
            referenceStartDate = rangeStart,
            referenceEndDate = rangeEnd,
            calendar = testCalendar,
            locale = testLocale
        )

        // THEN
        assertThat(sut.previousRange).isEqualTo(
            StatsTimeRange(
                start = dayStartFrom("2026-10-26"),
                end = dayEndFrom("2026-11-01")
            )
        )
    }

    @Test
    fun `when selection type is today, then generate expected descriptions`() {
        // Given
        val today = midDayFrom("2022-07-01")
        val sut = TODAY.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // When
        val currentRangeDescription = sut.currentRangeDescription
        val previousRangeDescription = sut.previousRangeDescription

        // Then
        assertThat(currentRangeDescription).isEqualTo("Jul 1, 2022")
        assertThat(previousRangeDescription).isEqualTo("Jun 30, 2022")
    }

    @Test
    fun `when selection type is yesterday, then generate expected descriptions`() {
        // Given
        val today = midDayFrom("2022-07-02")
        val sut = YESTERDAY.generateSelectionData(
            referenceStartDate = today,
            calendar = testCalendar,
            locale = testLocale,
            referenceEndDate = Date()
        )

        // When
        val currentRangeDescription = sut.currentRangeDescription
        val previousRangeDescription = sut.previousRangeDescription

        // Then
        assertThat(currentRangeDescription).isEqualTo("Jul 1, 2022")
        assertThat(previousRangeDescription).isEqualTo("Jun 30, 2022")
    }

    @Test
    fun `when getting the My Store tracking value, then every selection type has the expected one`() {
        // When
        val trackingValues = StatsTimeRangeSelection.SelectionType.entries
            .associateWith { it.toDashBoardTrackingGranularityString() }

        // Then
        assertThat(trackingValues).isEqualTo(
            mapOf(
                TODAY to "days",
                YESTERDAY to "yesterday",
                LAST_WEEK to "last_week",
                LAST_MONTH to "last_month",
                LAST_QUARTER to "last_quarter",
                LAST_YEAR to "last_year",
                WEEK_TO_DATE to "weeks",
                MONTH_TO_DATE to "months",
                QUARTER_TO_DATE to "quarters",
                YEAR_TO_DATE to "years",
                CUSTOM to "custom"
            )
        )
    }

    private fun givenDeviceTimeZone(id: String) {
        testTimeZone = TimeZone.getTimeZone(id)
        TimeZone.setDefault(testTimeZone)
        testCalendar.timeZone = testTimeZone
    }

    private fun midDayFrom(date: String): Date {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ")
        formatter.timeZone = testTimeZone
        formatter.calendar = testCalendar
        return formatter.parse(date + "T12:00:00+0000")!!
    }

    private fun dayEndFrom(date: String): Date {
        val formatter = SimpleDateFormat("yyyy-MM-dd")
        formatter.timeZone = testTimeZone
        val referenceDate = formatter.parse(date)!!
        testCalendar.time = referenceDate
        return testCalendar.endOfCurrentDay()
    }

    private fun dayStartFrom(date: String): Date {
        val formatter = SimpleDateFormat("yyyy-MM-dd")
        formatter.timeZone = testTimeZone
        val referenceDate = formatter.parse(date)!!
        testCalendar.time = referenceDate
        return testCalendar.startOfCurrentDay()
    }
}
