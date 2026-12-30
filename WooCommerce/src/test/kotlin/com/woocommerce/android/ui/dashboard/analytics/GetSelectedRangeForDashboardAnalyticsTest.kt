package com.woocommerce.android.ui.dashboard.analytics

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.data.DashboardAnalyticsCustomDateRangeDataStore
import com.woocommerce.android.ui.dashboard.data.StatsCustomDateRangeDataStore
import com.woocommerce.android.util.CalendarHelper
import com.woocommerce.android.util.DateUtils
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.commons.stats.StatsTimeRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@ExperimentalCoroutinesApi
class GetSelectedRangeForDashboardAnalyticsTest : BaseUnitTest() {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private var sharedRange = ""
    private var performanceRange = SelectionType.TODAY.name
    private val appPrefs: AppPrefsWrapper = mock {
        on { observePrefs() } doReturn flowOf(Unit)
        on { getActiveDashboardAnalyticsRange() } doAnswer { sharedRange }
        on { setActiveDashboardAnalyticsRange(any()) } doAnswer { sharedRange = it.getArgument(0) }
        on { getActiveStoreStatsTab() } doAnswer { performanceRange }
    }
    private val sharedDates = MutableStateFlow<StatsTimeRange?>(null)
    private val sharedDataStore: DashboardAnalyticsCustomDateRangeDataStore = mock {
        on { dateRange } doAnswer { sharedDates }
    }
    private val performanceDataStore: StatsCustomDateRangeDataStore = mock()
    private val dateUtils: DateUtils = mock {
        on { getCurrentDateInSiteTimeZone() } doReturn date("2026-06-15")
    }
    private val calendarHelper: CalendarHelper = mock {
        on { getCalendarForSelectedSite() } doAnswer { Calendar.getInstance(Locale.US) }
    }

    private lateinit var getSelectedRange: GetSelectedRangeForDashboardAnalytics

    @Before
    fun setUp() {
        val repository = DashboardAnalyticsRangeRepository(appPrefs, sharedDataStore, performanceDataStore)
        getSelectedRange = GetSelectedRangeForDashboardAnalytics(
            rangeRepository = repository,
            appPrefs = appPrefs,
            customDateRangeDataStore = sharedDataStore,
            dateUtils = dateUtils,
            calendarHelper = calendarHelper
        )
    }

    @Test
    fun `given nothing saved and performance on last month, when invoke, then emits last month`() = testBlocking {
        // GIVEN
        performanceRange = SelectionType.LAST_MONTH.name

        // WHEN
        val selection = getSelectedRange().first()

        // THEN
        assertThat(selection.selectionType).isEqualTo(SelectionType.LAST_MONTH)
        assertThat(sharedRange).isEqualTo(SelectionType.LAST_MONTH.name)
    }

    @Test
    fun `given shared range on last quarter, when invoke, then emits last quarter without reading performance`() =
        testBlocking {
            // GIVEN
            sharedRange = SelectionType.LAST_QUARTER.name

            // WHEN
            val selection = getSelectedRange().first()

            // THEN
            assertThat(selection.selectionType).isEqualTo(SelectionType.LAST_QUARTER)
            verify(appPrefs, never()).getActiveStoreStatsTab()
        }

    @Test
    fun `given shared custom dates, when invoke, then emits shared dates`() =
        testBlocking {
            // GIVEN
            sharedRange = SelectionType.CUSTOM.name
            sharedDates.value = StatsTimeRange(start = date("2026-05-10"), end = date("2026-05-12"))

            // WHEN
            val selection = getSelectedRange().first()

            // THEN
            assertThat(selection.currentRange.start).isEqualTo(date("2026-05-10"))
            assertThat(selection.currentRange.end).isEqualTo(endOfDay("2026-05-12"))
        }

    private fun date(value: String): Date = checkNotNull(DATE_FORMAT.parse(value))

    private fun endOfDay(value: String): Date {
        return Calendar.getInstance().apply {
            time = date(value)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 0)
        }.time
    }

    private companion object {
        val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
}
