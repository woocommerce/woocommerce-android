package com.woocommerce.android.ui.dashboard.stats

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.extensions.formatToYYYYmmDDhhmmss
import com.woocommerce.android.extensions.toDateAtStartOfDay
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.data.StatsRepository
import com.woocommerce.android.ui.dashboard.data.StatsRepository.StatsException
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.commons.stats.StatsUtils.asRevenueRangeId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argThat
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCRevenueStatsModel
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import org.wordpress.android.fluxc.store.WCStatsStore.OrderStatsError
import org.wordpress.android.fluxc.store.WCStatsStore.OrderStatsErrorType.GENERIC_ERROR
import org.wordpress.android.fluxc.store.WCStatsStore.OrderStatsErrorType.PLUGIN_NOT_ACTIVE
import org.wordpress.android.fluxc.store.WCStatsStore.StatsGranularity
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@ExperimentalCoroutinesApi
class GetStatsTest : BaseUnitTest() {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private val siteModel: SiteModel = mock()
    private val selectedSite: SelectedSite = mock {
        on { get() }.thenReturn(siteModel)
    }
    private val statsRepository: StatsRepository = mock()
    private val appPrefsWrapper: AppPrefsWrapper = mock()
    private val analyticsUpdateDataStore: AnalyticsUpdateDataStore = mock()
    private val defaultTimeZone: TimeZone = TimeZone.getDefault()

    private val getStats = GetStats(
        selectedSite = selectedSite,
        statsRepository = statsRepository,
        appPrefsWrapper = appPrefsWrapper,
        coroutineDispatchers = coroutinesTestRule.testDispatchers,
        analyticsUpdateDataStore = analyticsUpdateDataStore,
    )

    @Before
    fun setup() = testBlocking {
        givenIsJetpackConnected(false)
        givenShouldUpdateAnalyticsReturns(true)
        givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))
        givenFetchVisitorStats(Result.success(ANY_VISITOR_STATS))
        givenFetchTotalVisitorStats(Result.success(ANY_TOTAL_VISITOR_COUNT))
        givenGetRevenueStats(Result.success(ANY_REVENUE_STATS))
        givenGetTotalVisitorStats(ANY_TOTAL_VISITOR_COUNT)
        givenGetNewVisitorStats(Result.success(ANY_VISITOR_STATS))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultTimeZone)
    }

    @Test
    fun `Given revenue stats success, when get stats, then emits revenue stats`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.RevenueStatsSuccess }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.RevenueStatsSuccess(ANY_REVENUE_STATS))
        }

    @Test
    fun `Given revenue stats error is not plugin not active error, when get stats, then emits revenue stats`() =
        testBlocking {
            givenFetchRevenueStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.RevenueStatsError }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.RevenueStatsError(GENERIC_ORDER_STATS_ERROR.message))
        }

    @Test
    fun `Given revenue stats error is plugin not active error, when get stats, then emits revenue stats`() =
        testBlocking {
            givenFetchRevenueStats(Result.failure(StatsException(PLUGIN_NOT_ACTIVE_ORDER_STATS_ERROR)))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.PluginNotActive }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.PluginNotActive)
        }

    @Test
    fun `Given revenue stats success, when get stats, save stats supported in prefs`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(appPrefsWrapper).setV4StatsSupported(true)
        }

    @Test
    fun `Given revenue stats error is plugin not active error, when get stats, save stats not supported in prefs`() =
        testBlocking {
            givenFetchRevenueStats(Result.failure(StatsException(PLUGIN_NOT_ACTIVE_ORDER_STATS_ERROR)))

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(appPrefsWrapper).setV4StatsSupported(false)
        }

    @Test
    fun `Given visitor stats success, when get stats, then emits visitor stats`() =
        testBlocking {
            givenFetchVisitorStats(Result.success(ANY_VISITOR_STATS))
            givenFetchTotalVisitorStats(Result.success(ANY_TOTAL_VISITOR_COUNT))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsSuccess }
                .last()

            assertThat(result).isEqualTo(
                GetStats.LoadStatsResult.VisitorsStatsSuccess(
                    ANY_VISITOR_STATS,
                    ANY_TOTAL_VISITOR_COUNT
                )
            )
        }

    @Test
    fun `Given visitor stats error, when get stats, then emits visitor stats`() =
        testBlocking {
            givenFetchVisitorStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsError }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.VisitorsStatsError)
        }

    @Test
    fun `Given total visitor count error, when get stats, then emits visitor stats error`() =
        testBlocking {
            givenFetchTotalVisitorStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsError }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.VisitorsStatsError)
        }

    @Test
    fun `given a custom range of the 25-hour DST fall-back day, when get stats, then emits the total visitor count`() =
        testBlocking {
            // GIVEN
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val fallBackDay = LocalDate.of(2026, 11, 1)
            val selectedRange = givenCustomRange(fallBackDay, fallBackDay)

            // WHEN
            val result = getStats(refresh = false, selectedRange = selectedRange)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsSuccess }
                .last()

            // THEN
            assertThat(result).isEqualTo(
                GetStats.LoadStatsResult.VisitorsStatsSuccess(
                    ANY_VISITOR_STATS,
                    ANY_TOTAL_VISITOR_COUNT
                )
            )
        }

    @Test
    fun `given a custom range of two days, when get stats, then emits no total visitor count`() =
        testBlocking {
            // GIVEN
            val selectedRange = givenCustomRange(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3))

            // WHEN
            val result = getStats(refresh = false, selectedRange = selectedRange)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsSuccess }
                .last()

            // THEN
            assertThat(result).isEqualTo(
                GetStats.LoadStatsResult.VisitorsStatsSuccess(
                    ANY_VISITOR_STATS,
                    totalVisitorCount = null
                )
            )
        }

    @Test
    fun `Given jetpack CP is connected, when get stats, then emits is jetpack connected`() =
        testBlocking {
            givenIsJetpackConnected(true)

            val result = getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorStatUnavailable }
                .last()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.VisitorStatUnavailable)
        }

    @Test
    fun `Given refresh is false, then check if analytic should update`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore).shouldUpdateAnalytics(
                rangeSelection = any(),
                analyticData = eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE),
                maxOutdatedTime = any()
            )
            verify(analyticsUpdateDataStore).shouldUpdateAnalytics(
                rangeSelection = any(),
                analyticData = eq(AnalyticsUpdateDataStore.AnalyticData.VISITORS),
                maxOutdatedTime = any()
            )
        }

    @Test
    fun `Given refresh is true, then don't check if analytic should update`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))

            getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore, never())
                .shouldUpdateAnalytics(rangeSelection = any(), analyticData = any(), maxOutdatedTime = any())
        }

    @Test
    fun `Given refresh is forced, then update last analytic update`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))

            getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore)
                .storeLastAnalyticsUpdate(
                    any(),
                    eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE)
                )
        }

    @Test
    fun `Given should update is true, then update last analytic update`() =
        testBlocking {
            givenFetchRevenueStats(Result.success(ANY_REVENUE_STATS))
            givenShouldUpdateAnalyticsReturns(true)

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore).storeLastAnalyticsUpdate(
                any(),
                eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE)
            )
        }

    @Test
    fun `Given should update is false, then don't update last analytic update`() =
        testBlocking {
            getRevenueStatsById(Result.success(ANY_REVENUE_STATS))
            givenShouldUpdateAnalyticsReturns(false)

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore, never())
                .storeLastAnalyticsUpdate(
                    any(),
                    eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE)
                )
        }

    @Test
    fun `Given should update is false and the revenue is on local cache then don't call fetch`() =
        testBlocking {
            getRevenueStatsById(Result.success(ANY_REVENUE_STATS))
            givenShouldUpdateAnalyticsReturns(false)

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(statsRepository, never()).fetchRevenueStats(any(), any(), any(), any(), anyOrNull())
        }

    @Test
    fun `Given should update is false and the revenue is NOT on local cache then call fetch with refresh false`() =
        testBlocking {
            getRevenueStatsById(Result.success(null))
            givenShouldUpdateAnalyticsReturns(false)

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(statsRepository).fetchRevenueStats(any(), any(), eq(false), any(), anyOrNull())
        }

    @Test
    fun `Given should update is true and result fail, then don't update last analytic update`() =
        testBlocking {
            givenFetchRevenueStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))
            givenShouldUpdateAnalyticsReturns(true)

            getStats(refresh = false, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            verify(analyticsUpdateDataStore, never())
                .storeLastAnalyticsUpdate(
                    any(),
                    eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE)
                )
        }

    @Test
    fun `Given there are cached revenue stats, when get stats with refresh, then emits outdated stats first`() =
        testBlocking {
            givenGetRevenueStats(Result.success(ANY_REVENUE_STATS))

            val result = getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.RevenueStatsSuccess }
                .first()

            assertThat(result).isEqualTo(GetStats.LoadStatsResult.RevenueStatsSuccess(ANY_REVENUE_STATS, true))
        }

    @Test
    fun `Given there are cached visitor stats, when get stats with refresh, then emits outdated stats first`() =
        testBlocking {
            givenGetTotalVisitorStats(ANY_TOTAL_VISITOR_COUNT)
            givenGetNewVisitorStats(Result.success(ANY_VISITOR_STATS))

            val result = getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorsStatsSuccess }
                .first()

            assertThat(result).isEqualTo(
                GetStats.LoadStatsResult.VisitorsStatsSuccess(
                    ANY_VISITOR_STATS,
                    ANY_TOTAL_VISITOR_COUNT,
                    true
                )
            )
        }

    @Test
    fun `Given there are NO cached revenue stats, when get stats with refresh, then emits Loading`() =
        testBlocking {
            givenGetRevenueStats(Result.success(null))

            val result = getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.RevenueStatsLoading }
                .firstOrNull()

            assertThat(result).isNotNull
        }

    @Test
    fun `Given there are NO cached visitor stats, when get stats with refresh, then emits outdated stats first`() =
        testBlocking {
            givenGetTotalVisitorStats(null)
            givenGetNewVisitorStats(Result.success(emptyMap()))

            val result = getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION)
                .filter { it is GetStats.LoadStatsResult.VisitorStatsLoading }
                .firstOrNull()

            assertThat(result).isNotNull
        }

    @Test
    fun `given order date type, when get stats, then fetches revenue stats with date type cache key`() =
        testBlocking {
            givenGetRevenueStats(Result.success(null))

            getStats(
                refresh = false,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = WCAnalyticsOrderDateType.COMPLETED
            ).collect()

            verify(statsRepository).getRevenueStatsById(argThat { endsWith("-date_completed") })
            verify(statsRepository).fetchRevenueStats(
                range = any(),
                granularity = any(),
                forced = eq(true),
                revenueRangeId = argThat { endsWith("-date_completed") },
                orderDateType = eq(WCAnalyticsOrderDateType.COMPLETED)
            )
        }

    @Test
    fun `given happy path, when get stats without previous period, then fetches revenue stats once`() =
        testBlocking {
            // WHEN
            getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION).collect()

            // THEN
            verify(statsRepository, times(1)).fetchRevenueStats(any(), any(), any(), any(), anyOrNull())
        }

    @Test
    fun `given happy path, when get stats without previous period, then emits no previous revenue stats`() =
        testBlocking {
            // WHEN
            val results = getStats(refresh = true, selectedRange = ANY_STATS_RANGE_SELECTION).toList()

            // THEN
            assertThat(results).noneMatch { it is GetStats.LoadStatsResult.PreviousRevenueStats }
        }

    @Test
    fun `given order date type, when get stats with previous period, then fetches previous range with same date type`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange

            // WHEN
            getStats(
                refresh = true,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = WCAnalyticsOrderDateType.COMPLETED,
                includePreviousPeriod = true
            ).collect()

            // THEN
            verify(statsRepository, times(2)).fetchRevenueStats(any(), any(), any(), any(), anyOrNull())
            verify(statsRepository).fetchRevenueStats(
                range = eq(previousRange),
                granularity = any(),
                forced = eq(true),
                revenueRangeId = eq(
                    ANY_SELECTION_TYPE.identifier.asRevenueRangeId(previousRange.start, previousRange.end) +
                        "-date_completed"
                ),
                orderDateType = eq(WCAnalyticsOrderDateType.COMPLETED)
            )
        }

    @Test
    fun `given previous revenue stats success, when get stats with previous period, then emits previous stats`() =
        testBlocking {
            // GIVEN
            givenFetchPreviousRevenueStats(Result.success(PREVIOUS_REVENUE_STATS))

            // WHEN
            val result = getStats(
                refresh = true,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = null,
                includePreviousPeriod = true
            ).filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }.last()

            // THEN
            assertThat(result).isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(PREVIOUS_REVENUE_STATS))
        }

    @Test
    fun `given previous revenue stats error, when get stats with previous period, then still emits current stats`() =
        testBlocking {
            // GIVEN
            givenFetchPreviousRevenueStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            // WHEN
            val results = getStats(
                refresh = true,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = null,
                includePreviousPeriod = true
            ).toList()

            // THEN
            assertThat(results).contains(
                GetStats.LoadStatsResult.RevenueStatsSuccess(ANY_REVENUE_STATS),
                GetStats.LoadStatsResult.PreviousRevenueStats.Error
            )
        }

    @Test
    fun `given previous revenue stats plugin error, when get stats with previous period, then keeps stats supported`() =
        testBlocking {
            // GIVEN
            givenFetchPreviousRevenueStats(Result.failure(StatsException(PLUGIN_NOT_ACTIVE_ORDER_STATS_ERROR)))

            // WHEN
            getStats(
                refresh = true,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = null,
                includePreviousPeriod = true
            ).collect()

            // THEN
            verify(appPrefsWrapper, never()).setV4StatsSupported(false)
        }

    @Test
    fun `given current revenue stats error, when get stats with previous period, then does not store last update`() =
        testBlocking {
            // GIVEN
            whenever(
                statsRepository.fetchRevenueStats(
                    eq(ANY_STATS_RANGE_SELECTION.currentRange),
                    any(),
                    any(),
                    any(),
                    anyOrNull()
                )
            ).thenReturn(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            // WHEN
            getStats(
                refresh = true,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = null,
                includePreviousPeriod = true
            ).collect()

            // THEN
            verify(analyticsUpdateDataStore, never()).storeLastAnalyticsUpdate(
                any(),
                eq(AnalyticsUpdateDataStore.AnalyticData.REVENUE)
            )
        }

    @Test
    fun `given cached previous revenue stats and no refresh, when get stats with previous period, then emits cached stats`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
            val previousRangeId =
                ANY_SELECTION_TYPE.identifier.asRevenueRangeId(previousRange.start, previousRange.end) +
                    "-date_completed"
            val cachedPreviousStats = PREVIOUS_REVENUE_STATS.copy(
                rangeId = previousRangeId,
                endDate = previousRange.end.formatToYYYYmmDDhhmmss()
            )
            givenShouldUpdateAnalyticsReturns(false)
            whenever(statsRepository.getRevenueStatsById(eq(previousRangeId)))
                .thenReturn(Result.success(cachedPreviousStats))

            // WHEN
            val result = getStats(
                refresh = false,
                selectedRange = ANY_STATS_RANGE_SELECTION,
                orderDateType = WCAnalyticsOrderDateType.COMPLETED,
                includePreviousPeriod = true
            ).filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }.last()

            // THEN
            assertThat(result).isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(cachedPreviousStats))
            verify(statsRepository, never()).fetchRevenueStats(eq(previousRange), any(), any(), any(), anyOrNull())
        }

    @Test
    fun `given saved previous revenue stats fetched just within the outdated limit before the previous range end, when get stats, then reuses them`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
            val savedEnd = Date(previousRange.end.time - WITHIN_OUTDATED_LIMIT_MILLIS)
            val savedPreviousStats = PREVIOUS_REVENUE_STATS.copy(endDate = savedEnd.formatToYYYYmmDDhhmmss())
            givenShouldUpdateAnalyticsReturns(false)
            givenSavedPreviousRevenueStats(savedPreviousStats)

            // WHEN
            val result = getStatsWithPreviousPeriod()
                .filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }
                .last()

            // THEN
            assertThat(result).isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(savedPreviousStats))
            verify(statsRepository, never()).fetchRevenueStats(eq(previousRange), any(), any(), any(), anyOrNull())
        }

    @Test
    fun `given saved previous revenue stats fetched just past the outdated limit before the previous range end, when get stats, then fetches previous period`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
            val savedEnd = Date(previousRange.end.time - BEYOND_OUTDATED_LIMIT_MILLIS)
            givenShouldUpdateAnalyticsReturns(false)
            givenSavedPreviousRevenueStats(PREVIOUS_REVENUE_STATS.copy(endDate = savedEnd.formatToYYYYmmDDhhmmss()))
            givenFetchPreviousRevenueStats(Result.success(FETCHED_PREVIOUS_REVENUE_STATS))

            // WHEN
            val result = getStatsWithPreviousPeriod()
                .filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }
                .last()

            // THEN
            assertThat(result)
                .isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(FETCHED_PREVIOUS_REVENUE_STATS))
            verify(statsRepository).fetchRevenueStats(eq(previousRange), any(), eq(false), any(), anyOrNull())
        }

    @Test
    fun `given saved previous revenue stats ending past the outdated limit after the previous range end, when get stats, then fetches previous period`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
            val savedEnd = Date(previousRange.end.time + BEYOND_OUTDATED_LIMIT_MILLIS)
            givenShouldUpdateAnalyticsReturns(false)
            givenSavedPreviousRevenueStats(PREVIOUS_REVENUE_STATS.copy(endDate = savedEnd.formatToYYYYmmDDhhmmss()))
            givenFetchPreviousRevenueStats(Result.success(FETCHED_PREVIOUS_REVENUE_STATS))

            // WHEN
            val result = getStatsWithPreviousPeriod()
                .filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }
                .last()

            // THEN
            assertThat(result)
                .isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(FETCHED_PREVIOUS_REVENUE_STATS))
            verify(statsRepository).fetchRevenueStats(eq(previousRange), any(), eq(false), any(), anyOrNull())
        }

    @Test
    fun `given saved previous revenue stats with unparseable end date, when get stats, then fetches previous period`() =
        testBlocking {
            // GIVEN
            val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
            givenShouldUpdateAnalyticsReturns(false)
            givenSavedPreviousRevenueStats(PREVIOUS_REVENUE_STATS.copy(endDate = "not a date"))
            givenFetchPreviousRevenueStats(Result.success(FETCHED_PREVIOUS_REVENUE_STATS))

            // WHEN
            val result = getStatsWithPreviousPeriod()
                .filter { it is GetStats.LoadStatsResult.PreviousRevenueStats }
                .last()

            // THEN
            assertThat(result)
                .isEqualTo(GetStats.LoadStatsResult.PreviousRevenueStats.Success(FETCHED_PREVIOUS_REVENUE_STATS))
            verify(statsRepository).fetchRevenueStats(eq(previousRange), any(), eq(false), any(), anyOrNull())
        }

    @Test
    fun `given a quarter range, when get stats, then emits the sum of the saved and the fetched months`() =
        testBlocking {
            // GIVEN
            givenGetNewVisitorStats(Result.success(SAVED_VISITOR_STATS))

            QUARTER_TYPES.forEach { type ->
                // WHEN
                val results = getStats(refresh = true, selectedRange = givenFixedRange(type)).toList()

                // THEN
                assertThat(results.filterVisitorResults()).describedAs(type.name).containsExactly(
                    GetStats.LoadStatsResult.VisitorsStatsSuccess(
                        SAVED_VISITOR_STATS,
                        SAVED_VISITOR_STATS_SUM,
                        isOutdated = true
                    ),
                    GetStats.LoadStatsResult.VisitorsStatsSuccess(ANY_VISITOR_STATS, ANY_VISITOR_STATS_SUM)
                )
            }
        }

    @Test
    fun `given a quarter range, when get stats, then fetches the months once and never the summary`() =
        testBlocking {
            QUARTER_TYPES.forEach { type ->
                // GIVEN
                val selectedRange = givenFixedRange(type)

                // WHEN
                getStats(refresh = true, selectedRange = selectedRange).collect()

                // THEN
                verify(statsRepository, times(1))
                    .fetchVisitorStats(selectedRange.currentRange, StatsGranularity.MONTHS, true)
            }
            verify(statsRepository, times(QUARTER_TYPES.size)).fetchVisitorStats(any(), any(), any())
            verify(statsRepository, never()).getTotalVisitorStats(any(), any())
            verify(statsRepository, never()).fetchTotalVisitorStats(any(), any(), any())
        }

    @Test
    fun `given a quarter range with no saved months, when get stats, then emits loading before the fetched sum`() =
        testBlocking {
            // GIVEN
            givenGetNewVisitorStats(Result.success(emptyMap()))

            QUARTER_TYPES.forEach { type ->
                // WHEN
                val results = getStats(refresh = false, selectedRange = givenFixedRange(type)).toList()

                // THEN
                assertThat(results.filterVisitorResults()).describedAs(type.name).containsExactly(
                    GetStats.LoadStatsResult.VisitorStatsLoading,
                    GetStats.LoadStatsResult.VisitorsStatsSuccess(ANY_VISITOR_STATS, ANY_VISITOR_STATS_SUM)
                )
            }
        }

    @Test
    fun `given a quarter range and a visitor stats error, when get stats, then emits visitor stats error last`() =
        testBlocking {
            // GIVEN
            givenFetchVisitorStats(Result.failure(StatsException(GENERIC_ORDER_STATS_ERROR)))

            QUARTER_TYPES.forEach { type ->
                // WHEN
                val results = getStats(refresh = true, selectedRange = givenFixedRange(type)).toList()

                // THEN
                assertThat(results.filterVisitorResults().last()).describedAs(type.name)
                    .isEqualTo(GetStats.LoadStatsResult.VisitorsStatsError)
            }
        }

    @Test
    fun `given a quarter range, when get stats with refresh, then updates the last visitors update once`() =
        testBlocking {
            QUARTER_TYPES.forEach { type ->
                // GIVEN
                val selectedRange = givenFixedRange(type)

                // WHEN
                getStats(refresh = true, selectedRange = selectedRange).collect()

                // THEN
                verify(analyticsUpdateDataStore, times(1))
                    .storeLastAnalyticsUpdate(selectedRange, AnalyticsUpdateDataStore.AnalyticData.VISITORS)
            }
        }

    @Test
    fun `given any range, when get stats, then ends with revenue and visitor stats success`() =
        testBlocking {
            SelectionType.entries.forEach { type ->
                // GIVEN
                val selectedRange = when (type) {
                    SelectionType.CUSTOM -> givenCustomRange(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3))
                    else -> givenFixedRange(type)
                }
                val expectedTotal = when (type) {
                    SelectionType.CUSTOM -> null
                    in QUARTER_TYPES -> ANY_VISITOR_STATS_SUM
                    else -> ANY_TOTAL_VISITOR_COUNT
                }

                // WHEN
                val results = getStats(refresh = true, selectedRange = selectedRange).toList()

                // THEN
                val visitorResults = results.filterVisitorResults()
                assertThat((results - visitorResults.toSet()).last()).describedAs(type.name)
                    .isEqualTo(GetStats.LoadStatsResult.RevenueStatsSuccess(ANY_REVENUE_STATS))
                assertThat(visitorResults.last()).describedAs(type.name)
                    .isEqualTo(GetStats.LoadStatsResult.VisitorsStatsSuccess(ANY_VISITOR_STATS, expectedTotal))
            }
        }

    private fun List<GetStats.LoadStatsResult>.filterVisitorResults() = filter {
        it is GetStats.LoadStatsResult.VisitorsStatsSuccess ||
            it is GetStats.LoadStatsResult.VisitorsStatsError ||
            it is GetStats.LoadStatsResult.VisitorStatsLoading
    }

    private suspend fun getStatsWithPreviousPeriod() = getStats(
        refresh = false,
        selectedRange = ANY_STATS_RANGE_SELECTION,
        orderDateType = null,
        includePreviousPeriod = true
    )

    private suspend fun givenSavedPreviousRevenueStats(stats: WCRevenueStatsModel) {
        val previousRange = ANY_STATS_RANGE_SELECTION.previousRange
        val previousRangeId = ANY_SELECTION_TYPE.identifier.asRevenueRangeId(previousRange.start, previousRange.end)
        whenever(statsRepository.getRevenueStatsById(eq(previousRangeId))).thenReturn(Result.success(stats))
    }

    private suspend fun givenFetchPreviousRevenueStats(result: Result<WCRevenueStatsModel?>) {
        whenever(
            statsRepository.fetchRevenueStats(
                eq(ANY_STATS_RANGE_SELECTION.previousRange),
                any(),
                any(),
                any(),
                anyOrNull()
            )
        ).thenReturn(result)
    }

    private suspend fun givenFetchRevenueStats(result: Result<WCRevenueStatsModel?>) {
        whenever(statsRepository.fetchRevenueStats(any(), any(), any(), any(), anyOrNull()))
            .thenReturn(result)
    }

    private suspend fun getRevenueStatsById(result: Result<WCRevenueStatsModel?>) {
        whenever(statsRepository.getRevenueStatsById(any())).thenReturn(result)
    }

    private fun givenIsJetpackConnected(isJetPackConnected: Boolean) {
        whenever(selectedSite.connectionType).thenReturn(
            if (isJetPackConnected) {
                SiteConnectionType.JetpackConnectionPackage
            } else {
                SiteConnectionType.Jetpack
            }
        )
    }

    private suspend fun givenFetchVisitorStats(result: Result<Map<String, Int>>) {
        whenever(statsRepository.fetchVisitorStats(any(), any(), any()))
            .thenReturn(result)
    }

    private suspend fun givenFetchTotalVisitorStats(result: Result<Int>) {
        whenever(statsRepository.fetchTotalVisitorStats(any(), any(), any()))
            .thenReturn(result)
    }

    private fun givenShouldUpdateAnalyticsReturns(shouldUpdateAnalytics: Boolean) {
        whenever(
            analyticsUpdateDataStore.shouldUpdateAnalytics(
                rangeSelection = any(),
                analyticData = any(),
                maxOutdatedTime = any()
            )
        )
            .thenReturn(flowOf(shouldUpdateAnalytics))
    }

    private suspend fun givenGetRevenueStats(result: Result<WCRevenueStatsModel?>) {
        whenever(statsRepository.getRevenueStatsById(any())).thenReturn(result)
    }

    private suspend fun givenGetTotalVisitorStats(result: Int?) {
        whenever(statsRepository.getTotalVisitorStats(any(), any())).thenReturn(result)
    }

    private suspend fun givenGetNewVisitorStats(result: Result<Map<String, Int>>) {
        whenever(statsRepository.getNewVisitorStats(any(), any(), any())).thenReturn(result)
    }

    private fun givenCustomRange(start: LocalDate, end: LocalDate) = StatsTimeRangeSelection.build(
        rangeStart = start.toEpochDay().toDateAtStartOfDay(),
        rangeEnd = end.toEpochDay().toDateAtStartOfDay(),
        calendar = Calendar.getInstance(),
        locale = Locale.US
    )

    private fun givenFixedRange(selectionType: SelectionType) = StatsTimeRangeSelection.build(
        selectionType = selectionType,
        referenceDate = LocalDate.of(2026, 12, 20).toEpochDay().toDateAtStartOfDay(),
        calendar = Calendar.getInstance(),
        locale = Locale.US
    )

    private companion object {
        const val ANY_ERROR_MESSAGE = "Error message"
        val GENERIC_ORDER_STATS_ERROR = OrderStatsError(GENERIC_ERROR, ANY_ERROR_MESSAGE)
        val PLUGIN_NOT_ACTIVE_ORDER_STATS_ERROR = OrderStatsError(PLUGIN_NOT_ACTIVE, ANY_ERROR_MESSAGE)
        val ANY_SELECTION_TYPE = StatsTimeRangeSelection.SelectionType.WEEK_TO_DATE
        val ANY_STATS_RANGE_SELECTION by lazy {
            StatsTimeRangeSelection.build(
                selectionType = ANY_SELECTION_TYPE,
                referenceDate = Date(),
                calendar = Calendar.getInstance(),
                locale = Locale.getDefault()
            )
        }
        val ANY_REVENUE_STATS = WCRevenueStatsModel(LocalId(1), "", "", "", "", "", "")
        val PREVIOUS_REVENUE_STATS = WCRevenueStatsModel(LocalId(2), "", "", "", "", "", "")
        val FETCHED_PREVIOUS_REVENUE_STATS = WCRevenueStatsModel(LocalId(3), "", "", "", "", "", "")
        const val OUTDATED_LIMIT_MARGIN_MILLIS = 60 * 1000L
        const val WITHIN_OUTDATED_LIMIT_MILLIS =
            AnalyticsUpdateDataStore.defaultMaxOutdatedTime - OUTDATED_LIMIT_MARGIN_MILLIS
        const val BEYOND_OUTDATED_LIMIT_MILLIS =
            AnalyticsUpdateDataStore.defaultMaxOutdatedTime + OUTDATED_LIMIT_MARGIN_MILLIS
        val ANY_VISITOR_STATS = mapOf(
            "2020-10-01" to 1,
            "2020-11-01" to 3,
            "2020-12-01" to 4
        )
        const val ANY_VISITOR_STATS_SUM = 8
        const val ANY_TOTAL_VISITOR_COUNT = 4
        val SAVED_VISITOR_STATS = mapOf("2020-10-01" to 10, "2020-11-01" to 20)
        const val SAVED_VISITOR_STATS_SUM = 30
        val QUARTER_TYPES = listOf(SelectionType.LAST_QUARTER, SelectionType.QUARTER_TO_DATE)
    }
}
