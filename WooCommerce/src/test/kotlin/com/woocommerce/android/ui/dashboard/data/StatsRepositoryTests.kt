package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.extensions.formatToYYYYmmDD
import com.woocommerce.android.extensions.formatToYYYYmmDDhhmmss
import com.woocommerce.android.network.giftcard.GiftCardRestClient
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.ranges.NotSupportedGranularity
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import com.woocommerce.android.util.LocalizedDatePatternsTestRule
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.commons.stats.StatsTimeRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.action.WCStatsAction
import org.wordpress.android.fluxc.model.LocalOrRemoteId.LocalId
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.WCBundleStats
import org.wordpress.android.fluxc.model.WCGiftCardStats
import org.wordpress.android.fluxc.model.WCProductBundleItemReport
import org.wordpress.android.fluxc.model.WCRevenueStatsModel
import org.wordpress.android.fluxc.model.WCVisitorStatsSummary
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import org.wordpress.android.fluxc.network.BaseRequest
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooPayload
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.WCLeaderboardsStore
import org.wordpress.android.fluxc.store.WCStatsStore
import org.wordpress.android.fluxc.store.WCStatsStore.FetchNewVisitorStatsPayload
import org.wordpress.android.fluxc.store.WCStatsStore.StatsGranularity
import org.wordpress.android.fluxc.store.WooCommerceStore
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class StatsRepositoryTests : BaseUnitTest() {
    @get:Rule
    val localizedDatePatterns = LocalizedDatePatternsTestRule()

    private val selectedSite: SelectedSite = mock()
    private val wcStatsStore: WCStatsStore = mock()
    private val wcLeaderboardsStore: WCLeaderboardsStore = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val getWooVersion: GetWooCorePluginCachedVersion = mock()
    private val giftCardRestClient: GiftCardRestClient = mock()

    private lateinit var sut: StatsRepository

    private val defaultSiteModel = SiteModel()
    private val defaultRange by lazy {
        SelectionType.TODAY.generateSelectionData(
            referenceStartDate = Date(),
            referenceEndDate = Date(),
            calendar = Calendar.getInstance(),
            locale = Locale.ROOT
        ).currentRange
    }

    @Before
    fun setup() {
        sut = StatsRepository(
            selectedSite = selectedSite,
            wcStatsStore = wcStatsStore,
            wcLeaderboardsStore = wcLeaderboardsStore,
            wooCommerceStore = wooCommerceStore,
            giftCardRestClient = giftCardRestClient,
            getWooVersion = getWooVersion,
            dispatchers = coroutinesTestRule.testDispatchers
        )
    }

    @Test
    fun `when fetching analytics order date type succeeds, then a success response is returned`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wooCommerceStore.fetchAnalyticsOrderDateType(defaultSiteModel))
            .thenReturn(WooResult(WCAnalyticsOrderDateType.CREATED))

        val result = sut.fetchAnalyticsOrderDateType()

        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.CREATED)
    }

    @Test
    fun `when fetching analytics order date type fails, then a failure response is returned`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wooCommerceStore.fetchAnalyticsOrderDateType(defaultSiteModel))
            .thenReturn(WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)))

        val result = sut.fetchAnalyticsOrderDateType()

        assertThat(result.isFailure).isTrue
    }

    @Test
    fun `when updating analytics order date type succeeds, then a success response is returned`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(
            wooCommerceStore.updateAnalyticsOrderDateType(defaultSiteModel, WCAnalyticsOrderDateType.COMPLETED)
        ).thenReturn(WooResult(WCAnalyticsOrderDateType.COMPLETED))

        val result = sut.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.COMPLETED)

        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `when updating analytics order date type fails, then a failure response is returned`() = testBlocking {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(
            wooCommerceStore.updateAnalyticsOrderDateType(defaultSiteModel, WCAnalyticsOrderDateType.COMPLETED)
        ).thenReturn(WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN)))

        val result = sut.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.COMPLETED)

        assertThat(result.isFailure).isTrue
    }

    @Test
    fun `when visitors and revenue requests succeed then a success response is returned containing both value`() =
        testBlocking {
            val granularity = WCStatsStore.StatsGranularity.DAYS
            val quantity = "5"
            val startDate = "2024-01-25 00:00:00"
            val endDate = "2024-01-25 23:59:59"
            val visitorStatsResponse = WCStatsStore.OnWCStatsChanged(
                granularity = granularity,
                quantity = quantity,
                date = startDate
            )

            val revenueStatsResponse = WCStatsStore.OnWCRevenueStatsChanged(
                granularity = granularity,
                startDate = startDate,
                endDate = endDate
            )

            whenever(selectedSite.get()).thenReturn(defaultSiteModel)
            whenever(wooCommerceStore.getSiteSettings(any())).thenReturn(null)
            whenever(wcStatsStore.fetchNewVisitorStats(any())).thenReturn(visitorStatsResponse)
            whenever(wcStatsStore.getNewVisitorStats(defaultSiteModel, granularity, quantity, startDate))
                .thenReturn(emptyMap())
            whenever(wcStatsStore.fetchRevenueStats(any())).thenReturn(revenueStatsResponse)
            whenever(wcStatsStore.getRawRevenueStatsFromRangeId(eq(defaultSiteModel), any()))
                .thenReturn(WCRevenueStatsModel(LocalId(1), "", "", "", "", "", ""))

            val result = sut.fetchStats(
                range = defaultRange,
                revenueStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
                visitorStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
                forced = true,
                includeVisitorStats = true,
                medium = "Widget",
            )

            val model = result.getOrNull()
            assertThat(result.isFailure).isEqualTo(false)
            assertThat(model).isNotNull
            assertThat(model!!.revenue).isNotNull
            assertThat(model.visitors).isNotNull
        }

    @Test
    fun `when visitors requests fails then a success response is returned with visitors null`() = testBlocking {
        val granularity = WCStatsStore.StatsGranularity.DAYS
        val startDate = "2024-01-25 00:00:00"
        val endDate = "2024-01-25 23:59:59"
        val visitorStatsResponse = WCStatsStore.OnWCStatsChanged(granularity).also {
            it.error = WCStatsStore.OrderStatsError()
            it.causeOfChange = WCStatsAction.FETCH_NEW_VISITOR_STATS
        }

        val revenueStatsResponse = WCStatsStore.OnWCRevenueStatsChanged(
            granularity = granularity,
            startDate = startDate,
            endDate = endDate
        )

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wooCommerceStore.getSiteSettings(any())).thenReturn(null)
        whenever(wcStatsStore.fetchNewVisitorStats(any())).thenReturn(visitorStatsResponse)
        whenever(wcStatsStore.fetchRevenueStats(any())).thenReturn(revenueStatsResponse)
        whenever(wcStatsStore.getRawRevenueStatsFromRangeId(eq(defaultSiteModel), any()))
            .thenReturn(WCRevenueStatsModel(LocalId(1), "", "", "", "", "", ""))

        val result = sut.fetchStats(
            range = defaultRange,
            revenueStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
            visitorStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
            forced = true,
            includeVisitorStats = true,
            medium = "Widget",
        )

        val model = result.getOrNull()
        assertThat(result.isFailure).isEqualTo(false)
        assertThat(model).isNotNull
        assertThat(model!!.revenue).isNotNull
        assertThat(model.visitors).isNull()
    }

    @Test
    fun `when fetching revenue stats succeeds, then stats are read by revenue range id`() = testBlocking {
        val granularity = WCStatsStore.StatsGranularity.DAYS
        val startDate = "2024-01-25 00:00:00"
        val endDate = "2024-01-25 23:59:59"
        val revenueRangeId = "today-date_created"
        val wrongStats = WCRevenueStatsModel(LocalId(1), "", "", "", "", "", "today-date_paid")
        val expectedStats = WCRevenueStatsModel(LocalId(1), "", "", "", "", "", revenueRangeId)
        val revenueStatsResponse = WCStatsStore.OnWCRevenueStatsChanged(
            granularity = granularity,
            startDate = startDate,
            endDate = endDate
        )

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchRevenueStats(any())).thenReturn(revenueStatsResponse)
        lenient().doReturn(wrongStats).whenever(wcStatsStore)
            .getRawRevenueStats(eq(defaultSiteModel), eq(granularity), eq(startDate), eq(endDate))
        whenever(wcStatsStore.getRawRevenueStatsFromRangeId(defaultSiteModel, revenueRangeId))
            .thenReturn(expectedStats)

        val result = sut.fetchRevenueStats(
            range = defaultRange,
            granularity = granularity,
            forced = true,
            revenueRangeId = revenueRangeId,
            orderDateType = WCAnalyticsOrderDateType.CREATED
        )

        assertThat(result.getOrNull()).isEqualTo(expectedStats)
    }

    @Test
    fun `when revenue requests fails then an error is returned`() = testBlocking {
        val granularity = WCStatsStore.StatsGranularity.DAYS
        val startDate = "2024-01-25 00:00:00"
        val visitorStatsResponse = WCStatsStore.OnWCStatsChanged(
            granularity = granularity,
            quantity = "5",
            date = startDate
        )

        val revenueStatsResponse = WCStatsStore.OnWCRevenueStatsChanged(granularity)
            .also { it.error = WCStatsStore.OrderStatsError() }

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wooCommerceStore.getSiteSettings(any())).thenReturn(null)
        whenever(wcStatsStore.fetchNewVisitorStats(any())).thenReturn(visitorStatsResponse)
        whenever(wcStatsStore.fetchRevenueStats(any())).thenReturn(revenueStatsResponse)

        val result = sut.fetchStats(
            range = defaultRange,
            revenueStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
            visitorStatsGranularity = WCStatsStore.StatsGranularity.DAYS,
            forced = true,
            includeVisitorStats = true,
            medium = "Widget",
        )

        assertThat(result.isFailure).isEqualTo(true)
    }

    @Test
    fun `when bundle requests fails then an error is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val error = WooError(
            type = WooErrorType.INVALID_RESPONSE,
            original = BaseRequest.GenericErrorType.INVALID_RESPONSE,
            message = "something fails"
        )

        val bundleStatsResponse = WooResult<WCBundleStats>(error)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchProductBundlesStats(any(), any(), any(), any())).thenReturn(bundleStatsResponse)

        val result = sut.fetchProductBundlesStats(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(true)
        assertThat(result.model).isNull()
        assertThat(result.error).isEqualTo(error)
    }

    @Test
    fun `when bundle requests succeed then a valid response is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val stats = WCBundleStats(
            itemsSold = 50,
            netRevenue = 1300.00
        )

        val bundleStatsResponse = WooResult(stats)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchProductBundlesStats(any(), any(), any(), any())).thenReturn(bundleStatsResponse)

        val result = sut.fetchProductBundlesStats(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(false)
        assertThat(result.model).isNotNull
        assertThat(result.error).isNull()
        assertThat(result.model).isEqualTo(stats)
    }

    @Test
    fun `when bundle report requests fails then an error is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val error = WooError(
            type = WooErrorType.INVALID_RESPONSE,
            original = BaseRequest.GenericErrorType.INVALID_RESPONSE,
            message = "something fails"
        )

        val bundleReportResponse = WooResult<List<WCProductBundleItemReport>>(error)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchProductBundlesReport(any(), any(), any(), any())).thenReturn(bundleReportResponse)

        val result = sut.fetchBundleReport(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(true)
        assertThat(result.model).isNull()
        assertThat(result.error).isEqualTo(error)
    }

    @Test
    fun `when bundle report requests succeed then a valid response is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val report = listOf(
            WCProductBundleItemReport(
                name = "item 1",
                image = null,
                itemsSold = 35,
                netRevenue = 1000.00
            ),
            WCProductBundleItemReport(
                name = "item 2",
                image = null,
                itemsSold = 15,
                netRevenue = 300.00
            )
        )

        val bundleReportResponse = WooResult(report)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchProductBundlesReport(any(), any(), any(), any())).thenReturn(bundleReportResponse)

        val result = sut.fetchBundleReport(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(false)
        assertThat(result.model).isNotNull
        assertThat(result.error).isNull()
        assertThat(result.model).isEqualTo(report)
    }

    @Test
    fun `when gift cards requests fails then an error is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val error = WooError(
            type = WooErrorType.INVALID_RESPONSE,
            original = BaseRequest.GenericErrorType.INVALID_RESPONSE,
            message = "something fails"
        )

        val giftCardStatsResponse = WooPayload<GiftCardRestClient.GiftCardsStatsApiResponse>(error)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(giftCardRestClient.fetchGiftCardStats(any(), any(), any(), any())).thenReturn(giftCardStatsResponse)

        val result = sut.fetchGiftCardStats(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(true)
        assertThat(result.model).isNull()
        assertThat(result.error).isEqualTo(error)
    }

    @Test
    fun `when gift cards requests succeed then a valid response is returned`() = testBlocking {
        val startDate = "2024-03-25 00:00:00"
        val endDate = "2024-04-1 00:00:00"
        val giftCardsUsed = 26L
        val giftCardsNetAmount = 345.87
        val stats = GiftCardRestClient.GiftCardsStatsApiResponse(
            totals = GiftCardRestClient.GiftCardsStatsTotals(
                count = giftCardsUsed,
                netAmount = giftCardsNetAmount
            ),
            intervals = emptyList()
        )
        val expectedResult = WCGiftCardStats(
            usedValue = giftCardsUsed,
            netValue = giftCardsNetAmount,
            intervals = emptyList()
        )

        val giftCardsStatsResponse = WooPayload(stats)

        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(giftCardRestClient.fetchGiftCardStats(any(), any(), any(), any())).thenReturn(giftCardsStatsResponse)

        val result = sut.fetchGiftCardStats(
            startDate = startDate,
            endDate = endDate
        )

        assertThat(result.isError).isEqualTo(false)
        assertThat(result.model).isNotNull
        assertThat(result.error).isNull()
        assertThat(result.model).isEqualTo(expectedResult)
    }

    @Test
    fun `given a quarter range, when fetching the visitors count, then the months are added up`() = testBlocking {
        QUARTER_TYPES.forEach { type ->
            // GIVEN
            clearInvocations(wcStatsStore)
            val selection = type.toSelection()
            givenMonthlyVisitors(MONTHLY_VISITORS)

            // WHEN
            val result = sut.fetchVisitorsCount(selection, forced = true)

            // THEN
            assertThat(result).describedAs(type.name).isEqualTo(Result.success(60))
            verify(wcStatsStore).fetchNewVisitorStats(
                argThat { isFor(selection.currentRange, StatsGranularity.MONTHS, forced = true) }
            )
            verify(wcStatsStore, never()).fetchVisitorStatsSummary(any(), any(), any(), any())
        }
    }

    @Test
    fun `given a range with a summary period, when fetching the visitors count, then only the summary is used`() =
        testBlocking {
            SUMMARY_GRANULARITIES.forEach { (type, granularity) ->
                // GIVEN
                clearInvocations(wcStatsStore)
                val selection = type.toSelection()
                givenVisitorSummary(SUMMARY_VISITORS)

                // WHEN
                val result = sut.fetchVisitorsCount(selection, forced = true)

                // THEN
                assertThat(result).describedAs(type.name).isEqualTo(Result.success(SUMMARY_VISITORS))
                verify(wcStatsStore).fetchVisitorStatsSummary(
                    site = defaultSiteModel,
                    granularity = granularity,
                    date = selection.currentRange.end.formatToYYYYmmDD(),
                    forced = true
                )
                verify(wcStatsStore, never()).fetchNewVisitorStats(any())
            }
        }

    @Test
    fun `given a custom range of two days, when fetching the visitors count, then it fails as not supported`() =
        testBlocking {
            // GIVEN
            val selection = SelectionType.CUSTOM.toSelection(
                start = GregorianCalendar(2026, Calendar.DECEMBER, 18).time,
                end = GregorianCalendar(2026, Calendar.DECEMBER, 19, 23, 59, 59).time
            )

            // WHEN
            val result = sut.fetchVisitorsCount(selection, forced = true)

            // THEN
            assertThat(result.exceptionOrNull()).isInstanceOf(NotSupportedGranularity::class.java)
            verifyNoInteractions(wcStatsStore)
        }

    @Test
    fun `given forced is false, when fetching the visitors count, then the requests are not forced`() = testBlocking {
        // GIVEN
        val today = SelectionType.TODAY.toSelection()
        val lastQuarter = SelectionType.LAST_QUARTER.toSelection()
        givenVisitorSummary(SUMMARY_VISITORS)
        givenMonthlyVisitors(MONTHLY_VISITORS)

        // WHEN
        sut.fetchVisitorsCount(today, forced = false)
        sut.fetchVisitorsCount(lastQuarter, forced = false)

        // THEN
        verify(wcStatsStore).fetchVisitorStatsSummary(
            site = defaultSiteModel,
            granularity = StatsGranularity.DAYS,
            date = today.currentRange.end.formatToYYYYmmDD(),
            forced = false
        )
        verify(wcStatsStore).fetchNewVisitorStats(
            argThat { isFor(lastQuarter.currentRange, StatsGranularity.MONTHS, forced = false) }
        )
    }

    @Test
    fun `given the request fails, when fetching the visitors count, then a failure with its message is returned`() =
        testBlocking {
            // GIVEN
            whenever(selectedSite.get()).thenReturn(defaultSiteModel)
            whenever(wcStatsStore.fetchVisitorStatsSummary(any(), any(), any(), any())).thenReturn(
                WooResult(WooError(WooErrorType.GENERIC_ERROR, BaseRequest.GenericErrorType.UNKNOWN, "summary"))
            )
            whenever(wcStatsStore.fetchNewVisitorStats(any())).thenReturn(
                WCStatsStore.OnWCStatsChanged(StatsGranularity.MONTHS).also {
                    it.error = WCStatsStore.OrderStatsError(message = "months")
                }
            )

            // WHEN
            val summaryResult = sut.fetchVisitorsCount(SelectionType.TODAY.toSelection(), forced = true)
            val monthsResult = sut.fetchVisitorsCount(SelectionType.LAST_QUARTER.toSelection(), forced = true)

            // THEN
            assertThat(summaryResult.exceptionOrNull()).hasMessage("summary")
            assertThat(monthsResult.exceptionOrNull()).hasMessage("months")
        }

    private suspend fun givenMonthlyVisitors(visitors: Map<String, Int>) {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchNewVisitorStats(any())).thenReturn(
            WCStatsStore.OnWCStatsChanged(StatsGranularity.MONTHS, VISITORS_QUANTITY, VISITORS_DATE)
        )
        whenever(
            wcStatsStore.getNewVisitorStats(defaultSiteModel, StatsGranularity.MONTHS, VISITORS_QUANTITY, VISITORS_DATE)
        ).thenReturn(visitors)
    }

    private suspend fun givenVisitorSummary(visitors: Int) {
        whenever(selectedSite.get()).thenReturn(defaultSiteModel)
        whenever(wcStatsStore.fetchVisitorStatsSummary(any(), any(), any(), any())).thenReturn(
            WooResult(WCVisitorStatsSummary(StatsGranularity.DAYS, VISITORS_DATE, views = 0, visitors = visitors))
        )
    }

    private fun FetchNewVisitorStatsPayload.isFor(
        range: StatsTimeRange,
        granularity: StatsGranularity,
        forced: Boolean
    ): Boolean = this.granularity == granularity &&
        this.forced == forced &&
        startDate == range.start.formatToYYYYmmDDhhmmss() &&
        endDate == range.end.formatToYYYYmmDDhhmmss()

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
        const val VISITORS_QUANTITY = "3"
        const val VISITORS_DATE = "2026-12-20"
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
