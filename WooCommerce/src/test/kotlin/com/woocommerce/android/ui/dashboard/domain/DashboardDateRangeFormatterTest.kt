package com.woocommerce.android.ui.dashboard.domain

import android.icu.text.DateFormat
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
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
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.MockedStatic
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DashboardDateRangeFormatterTest {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private val defaultLocale = Locale.getDefault()
    private lateinit var icuDateFormat: MockedStatic<DateFormat>

    private val formatter = DashboardDateRangeFormatter(
        DateUtils(locale = Locale.US, crashLogger = mock(), selectedSite = mock())
    )

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        val mediumDateFormat = mock<DateFormat> {
            on { format(any<Date>()) } doAnswer {
                SimpleDateFormat("MMM d, yyyy", Locale.US).format(it.getArgument<Date>(0))
            }
        }
        icuDateFormat = Mockito.mockStatic(DateFormat::class.java)
        whenever(DateFormat.getDateInstance()).thenReturn(mediumDateFormat)
    }

    @After
    fun tearDown() {
        icuDateFormat.close()
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `when formatting the range date, then every selection type has the expected text`() {
        // WHEN
        val rangeDates = SelectionType.entries.associateWith { formatter.formatRangeDate(it.toSelection()) }

        // THEN
        assertThat(rangeDates).isEqualTo(
            mapOf(
                TODAY to "Dec 21, 2026",
                YESTERDAY to "Dec 20, 2026",
                LAST_WEEK to "Dec 14, 2026 – Dec 20, 2026",
                LAST_MONTH to "November 2026",
                LAST_QUARTER to "Jul 1, 2026 – Sep 30, 2026",
                LAST_YEAR to "2025",
                WEEK_TO_DATE to "Dec 21, 2026 – Dec 27, 2026",
                MONTH_TO_DATE to "December 2026",
                QUARTER_TO_DATE to "Oct 1, 2026 – Dec 31, 2026",
                YEAR_TO_DATE to "2026",
                CUSTOM to "Dec 5, 2026 – Dec 21, 2026"
            )
        )
    }

    @Test
    fun `given an hour, when formatting the selected date of a one day range, then the day and hour are shown`() {
        listOf(TODAY, YESTERDAY).forEach { type ->
            assertThat(formatter.formatSelectedDate("2026-12-20 13", type.toSelection()))
                .describedAs(type.name)
                .isEqualTo("Sunday, Dec 20 › 1pm")
        }
    }

    @Test
    fun `given a day, when formatting the selected date of a week range, then the short month and day are shown`() {
        listOf(WEEK_TO_DATE, LAST_WEEK).forEach { type ->
            assertThat(formatter.formatSelectedDate("2026-12-20", type.toSelection()))
                .describedAs(type.name)
                .isEqualTo("Dec 20")
        }
    }

    @Test
    fun `given a day, when formatting the selected date of a month range, then the full month and day are shown`() {
        listOf(MONTH_TO_DATE, LAST_MONTH).forEach { type ->
            assertThat(formatter.formatSelectedDate("2026-12-20", type.toSelection()))
                .describedAs(type.name)
                .isEqualTo("December 20")
        }
    }

    @Test
    fun `given a month, when formatting the selected date of a quarter or year range, then year and month are shown`() {
        listOf(QUARTER_TO_DATE, LAST_QUARTER, YEAR_TO_DATE, LAST_YEAR).forEach { type ->
            assertThat(formatter.formatSelectedDate("2026-10", type.toSelection()))
                .describedAs(type.name)
                .isEqualTo("2026 › October")
        }
    }

    @Test
    fun `given a custom range, when formatting the selected date, then no text is returned`() {
        // WHEN
        val selectedDate = formatter.formatSelectedDate("2026-12-20", CUSTOM.toSelection())

        // THEN
        assertThat(selectedDate).isNull()
    }

    private fun SelectionType.toSelection(): StatsTimeRangeSelection = generateSelectionData(
        referenceStartDate = if (this == CUSTOM) date("2026-12-05") else date("2026-12-21"),
        referenceEndDate = date("2026-12-21"),
        calendar = Calendar.getInstance(Locale.US).apply { firstDayOfWeek = Calendar.MONDAY },
        locale = Locale.US
    )

    private fun date(value: String): Date =
        requireNotNull(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value))
}
