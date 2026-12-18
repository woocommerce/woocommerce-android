package com.woocommerce.android.background

import com.woocommerce.android.model.AnalyticsCards
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.dashboard.analytics.GetSelectedRangeForDashboardAnalytics
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateDashboardAnalyticsOnBackgroundTest : BaseUnitTest() {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private val featureFlagRepository: FeatureFlagRepository = mock()
    private val updateAnalyticsDashboardRangeSelections: UpdateAnalyticsDashboardRangeSelections = mock()
    private val getSelectedRangeForDashboardAnalytics: GetSelectedRangeForDashboardAnalytics = mock()
    private val updateAnalyticsData: UpdateAnalyticsDataByRangeSelection = mock()

    private lateinit var lastQuarter: StatsTimeRangeSelection

    private val sut = UpdateDashboardAnalyticsOnBackground(
        featureFlagRepository = featureFlagRepository,
        updateAnalyticsDashboardRangeSelections = updateAnalyticsDashboardRangeSelections,
        getSelectedRangeForDashboardAnalytics = getSelectedRangeForDashboardAnalytics,
        updateAnalyticsData = updateAnalyticsData
    )

    @Before
    fun setUp() {
        lastQuarter = StatsTimeRangeSelection.SelectionType.LAST_QUARTER.generateSelectionData(
            calendar = Calendar.getInstance(),
            locale = Locale.getDefault(),
            referenceStartDate = Date(1719858929),
            referenceEndDate = Date(1719858929)
        )
    }

    @Test
    fun `given the redesign flag is off, when invoked, then it delegates to the current range sync`() = runTest {
        givenRedesignEnabled(false)
        val exception = Exception("Update failed")
        whenever(updateAnalyticsDashboardRangeSelections.invoke()).thenReturn(Result.failure(exception))

        val result = sut.invoke()

        verify(updateAnalyticsDashboardRangeSelections).invoke()
        verifyNoInteractions(getSelectedRangeForDashboardAnalytics, updateAnalyticsData)
        assertThat(result.exceptionOrNull()).isEqualTo(exception)
    }

    @Test
    fun `given the redesign flag is on, when invoked, then only the shared range is synced`() = runTest {
        givenRedesignEnabled(true)
        whenever(getSelectedRangeForDashboardAnalytics.invoke()).thenReturn(flowOf(lastQuarter))
        whenever(updateAnalyticsData.invoke(any(), any())).thenReturn(Result.success(Unit))

        val result = sut.invoke()

        verify(updateAnalyticsData).invoke(
            selectedRange = lastQuarter,
            forceCardUpdates = listOf(AnalyticsCards.Products, AnalyticsCards.Revenue, AnalyticsCards.Session)
        )
        verify(updateAnalyticsDashboardRangeSelections, never()).invoke()
        assertThat(result.isSuccess).isTrue()
    }

    @Test
    fun `given the redesign flag is on, when the shared range sync fails, then the failure is returned`() = runTest {
        givenRedesignEnabled(true)
        val exception = Exception("Update failed")
        whenever(getSelectedRangeForDashboardAnalytics.invoke()).thenReturn(flowOf(lastQuarter))
        whenever(updateAnalyticsData.invoke(any(), any())).thenReturn(Result.failure(exception))

        val result = sut.invoke()

        assertThat(result.exceptionOrNull()).isEqualTo(exception)
    }

    @Test
    fun `when invoked, then it waits for the cached feature flags before reading the redesign flag`() = runTest {
        givenRedesignEnabled(false)
        whenever(updateAnalyticsDashboardRangeSelections.invoke()).thenReturn(Result.success(Unit))

        sut.invoke()

        inOrder(featureFlagRepository) {
            verify(featureFlagRepository).awaitRemoteFlagsLoaded()
            verify(featureFlagRepository).isEnabled(FeatureFlag.ANALYTICS_CARDS_REDESIGN)
        }
    }

    private fun givenRedesignEnabled(enabled: Boolean) {
        whenever(featureFlagRepository.isEnabled(FeatureFlag.ANALYTICS_CARDS_REDESIGN)).thenReturn(enabled)
    }
}
