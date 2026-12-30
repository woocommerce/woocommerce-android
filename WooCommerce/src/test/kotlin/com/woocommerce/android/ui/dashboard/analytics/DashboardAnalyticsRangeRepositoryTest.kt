package com.woocommerce.android.ui.dashboard.analytics

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.data.DashboardAnalyticsCustomDateRangeDataStore
import com.woocommerce.android.ui.dashboard.data.StatsCustomDateRangeDataStore
import com.woocommerce.commons.stats.StatsTimeRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.util.Date

class DashboardAnalyticsRangeRepositoryTest {
    private var sharedRange = ""
    private var performanceRange = SelectionType.TODAY.name
    private val appPrefs: AppPrefsWrapper = mock {
        on { getActiveDashboardAnalyticsRange() } doAnswer { sharedRange }
        on { setActiveDashboardAnalyticsRange(any()) } doAnswer { sharedRange = it.getArgument(0) }
        on { getActiveStoreStatsTab() } doAnswer { performanceRange }
    }
    private val performanceDates = MutableStateFlow<StatsTimeRange?>(null)
    private val performanceDataStore: StatsCustomDateRangeDataStore = mock {
        on { dateRange } doAnswer { performanceDates }
    }
    private val sharedDataStore: DashboardAnalyticsCustomDateRangeDataStore = mock()
    private val customRange = StatsTimeRange(start = Date(1_000L), end = Date(2_000L))

    private lateinit var repository: DashboardAnalyticsRangeRepository

    @Before
    fun setUp() {
        repository = DashboardAnalyticsRangeRepository(appPrefs, sharedDataStore, performanceDataStore)
    }

    @Test
    fun `given performance on last month, when seedIfNeeded, then shared range is last month`() = runTest {
        // GIVEN
        performanceRange = SelectionType.LAST_MONTH.name

        // WHEN
        repository.seedIfNeeded()

        // THEN
        assertThat(sharedRange).isEqualTo(SelectionType.LAST_MONTH.name)
        assertThat(repository.getSelectionType()).isEqualTo(SelectionType.LAST_MONTH)
    }

    @Test
    fun `given performance on custom with dates, when seedIfNeeded, then copies dates and selects custom`() =
        runTest {
            // GIVEN
            performanceRange = SelectionType.CUSTOM.name
            performanceDates.value = customRange

            // WHEN
            repository.seedIfNeeded()

            // THEN
            inOrder(sharedDataStore, appPrefs) {
                verify(sharedDataStore).updateDateRange(customRange)
                verify(appPrefs).setActiveDashboardAnalyticsRange(SelectionType.CUSTOM.name)
            }
        }

    @Test
    fun `given performance on custom without dates, when seedIfNeeded, then shared range is today`() = runTest {
        // GIVEN
        performanceRange = SelectionType.CUSTOM.name

        // WHEN
        repository.seedIfNeeded()

        // THEN
        assertThat(sharedRange).isEqualTo(SelectionType.TODAY.name)
        verify(sharedDataStore, never()).updateDateRange(any())
    }

    @Test
    fun `given performance on another type with dates saved, when seedIfNeeded, then copies no dates`() = runTest {
        // GIVEN
        performanceRange = SelectionType.WEEK_TO_DATE.name
        performanceDates.value = customRange

        // WHEN
        repository.seedIfNeeded()

        // THEN
        assertThat(sharedRange).isEqualTo(SelectionType.WEEK_TO_DATE.name)
        verify(sharedDataStore, never()).updateDateRange(any())
    }

    @Test
    fun `given performance type unreadable, when seedIfNeeded, then shared range is today`() = runTest {
        // GIVEN
        performanceRange = ""

        // WHEN
        repository.seedIfNeeded()

        // THEN
        assertThat(sharedRange).isEqualTo(SelectionType.TODAY.name)
    }

    @Test
    fun `given shared range saved, when seedIfNeeded, then performance range is not read`() = runTest {
        // GIVEN
        sharedRange = SelectionType.LAST_YEAR.name

        // WHEN
        repository.seedIfNeeded()

        // THEN
        verify(appPrefs, never()).getActiveStoreStatsTab()
        verify(appPrefs, never()).setActiveDashboardAnalyticsRange(any())
    }

    @Test
    fun `when setSelectionType with last quarter, then saves it and leaves current card ranges untouched`() =
        runTest {
            // WHEN
            repository.setSelectionType(SelectionType.LAST_QUARTER)

            // THEN
            assertThat(repository.getSelectionType()).isEqualTo(SelectionType.LAST_QUARTER)
            verify(appPrefs, never()).setActiveStatsTab(any())
            verify(appPrefs, never()).setActiveTopPerformersTab(any())
            verify(performanceDataStore, never()).updateDateRange(any())
        }

    @Test
    fun `when setSelectionType with each option, then getSelectionType returns it`() = runTest {
        SelectionType.entries.forEach { selectionType ->
            // WHEN
            repository.setSelectionType(selectionType)

            // THEN
            assertThat(repository.getSelectionType()).isEqualTo(selectionType)
        }
    }

    @Test
    fun `when setCustomRange, then saves dates and selects custom without touching current card ranges`() =
        runTest {
            // WHEN
            repository.setCustomRange(customRange)

            // THEN
            inOrder(sharedDataStore, appPrefs) {
                verify(sharedDataStore).updateDateRange(customRange)
                verify(appPrefs).setActiveDashboardAnalyticsRange(SelectionType.CUSTOM.name)
            }
            verify(appPrefs, never()).setActiveStatsTab(any())
            verify(appPrefs, never()).setActiveTopPerformersTab(any())
            verify(performanceDataStore, never()).updateDateRange(any())
        }

    @Test
    fun `given unreadable shared range, when getSelectionType, then returns today`() {
        // GIVEN
        sharedRange = "UNKNOWN"

        // WHEN
        val result = repository.getSelectionType()

        // THEN
        assertThat(result).isEqualTo(SelectionType.TODAY)
    }
}
