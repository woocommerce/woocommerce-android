package com.woocommerce.android.ui.dashboard.stats

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.analytics.ranges.dayCount
import com.woocommerce.android.ui.analytics.ranges.revenueStatsGranularity
import com.woocommerce.android.ui.analytics.ranges.sumsVisitorsByInterval
import com.woocommerce.android.ui.analytics.ranges.visitorStatsGranularity
import com.woocommerce.android.ui.analytics.ranges.visitorSummaryStatsGranularity
import com.woocommerce.android.ui.dashboard.data.StatsRepository
import com.woocommerce.android.ui.dashboard.data.StatsRepository.StatsException
import com.woocommerce.android.ui.dashboard.data.totalVisitors
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.PluginNotActive
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.PreviousRevenueStats
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.RevenueStatsError
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.RevenueStatsSuccess
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.VisitorStatUnavailable
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.VisitorsStatsError
import com.woocommerce.android.ui.dashboard.stats.GetStats.LoadStatsResult.VisitorsStatsSuccess
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.ResultWithOutdatedFlag
import com.woocommerce.commons.stats.StatsUtils.asRevenueRangeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import org.wordpress.android.fluxc.model.WCRevenueStatsModel
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import org.wordpress.android.fluxc.store.WCStatsStore.OrderStatsErrorType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

class GetStats @Inject constructor(
    private val selectedSite: SelectedSite,
    private val statsRepository: StatsRepository,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val coroutineDispatchers: CoroutineDispatchers,
    private val analyticsUpdateDataStore: AnalyticsUpdateDataStore,
) {
    suspend operator fun invoke(
        refresh: Boolean,
        selectedRange: StatsTimeRangeSelection,
        orderDateType: WCAnalyticsOrderDateType? = null
    ): Flow<LoadStatsResult> = invoke(
        refresh = refresh,
        selectedRange = selectedRange,
        orderDateType = orderDateType,
        includePreviousPeriod = false
    )

    suspend operator fun invoke(
        refresh: Boolean,
        selectedRange: StatsTimeRangeSelection,
        orderDateType: WCAnalyticsOrderDateType?,
        includePreviousPeriod: Boolean
    ): Flow<LoadStatsResult> {
        val shouldRefreshRevenue =
            shouldUpdateStats(selectedRange, refresh, AnalyticsUpdateDataStore.AnalyticData.REVENUE)
        val shouldRefreshVisitors =
            shouldUpdateStats(selectedRange, refresh, AnalyticsUpdateDataStore.AnalyticData.VISITORS)
        val flows = listOfNotNull(
            revenueStats(selectedRange, shouldRefreshRevenue, orderDateType),
            visitorStats(selectedRange, shouldRefreshVisitors),
            if (includePreviousPeriod) {
                previousRevenueStats(selectedRange, shouldRefreshRevenue, orderDateType)
            } else {
                null
            }
        )
        return flows.merge().onEach { result ->
            if (result is RevenueStatsSuccess && shouldRefreshRevenue && result.isOutdated.not()) {
                analyticsUpdateDataStore.storeLastAnalyticsUpdate(
                    rangeSelection = selectedRange,
                    analyticData = AnalyticsUpdateDataStore.AnalyticData.REVENUE
                )
            }
            if (result is VisitorsStatsSuccess && shouldRefreshVisitors && result.isOutdated.not()) {
                analyticsUpdateDataStore.storeLastAnalyticsUpdate(
                    rangeSelection = selectedRange,
                    analyticData = AnalyticsUpdateDataStore.AnalyticData.VISITORS
                )
            }
        }.flowOn(coroutineDispatchers.computation)
    }

    private fun revenueStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean,
        orderDateType: WCAnalyticsOrderDateType?
    ): Flow<LoadStatsResult> = flow {
        val revenueRangeId = rangeSelection.selectionType.identifier.asRevenueRangeId(
            startDate = rangeSelection.currentRange.start,
            endDate = rangeSelection.currentRange.end
        ).withOrderDateType(orderDateType)

        statsRepository.getRevenueStatsById(revenueRangeId)
            .takeIf { it.isSuccess && it.getOrNull() != null }
            ?.let {
                if (forceRefresh.not()) {
                    emit(RevenueStatsSuccess(it.getOrNull()))
                    return@flow
                } else {
                    emit(
                        RevenueStatsSuccess(
                            stats = it.getOrNull(),
                            isOutdated = true
                        )
                    )
                }
            } ?: run { emit(LoadStatsResult.RevenueStatsLoading) }

        val revenueStatsResult = statsRepository.fetchRevenueStats(
            range = rangeSelection.currentRange,
            granularity = rangeSelection.revenueStatsGranularity,
            forced = forceRefresh,
            revenueRangeId = revenueRangeId,
            orderDateType = orderDateType
        ).let { result ->
            result.fold(
                onSuccess = { stats ->
                    appPrefsWrapper.setV4StatsSupported(true)
                    RevenueStatsSuccess(stats)
                },
                onFailure = {
                    if (isPluginNotActiveError(it)) {
                        appPrefsWrapper.setV4StatsSupported(false)
                        PluginNotActive
                    } else {
                        RevenueStatsError((it as StatsException).error?.message ?: "Unknown generic error")
                    }
                }
            )
        }
        emit(revenueStatsResult)
    }

    private fun previousRevenueStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean,
        orderDateType: WCAnalyticsOrderDateType?
    ): Flow<LoadStatsResult> = flow {
        val previousRange = rangeSelection.previousRange
        val revenueRangeId = rangeSelection.selectionType.identifier.asRevenueRangeId(
            startDate = previousRange.start,
            endDate = previousRange.end
        ).withOrderDateType(orderDateType)

        if (forceRefresh.not()) {
            val cachedStats = statsRepository.getRevenueStatsById(revenueRangeId).getOrNull()
            if (cachedStats != null && cachedStats.wasFetchedUntil(previousRange.end)) {
                emit(PreviousRevenueStats.Success(cachedStats))
                return@flow
            }
        }

        val result = statsRepository.fetchRevenueStats(
            range = previousRange,
            granularity = rangeSelection.revenueStatsGranularity,
            forced = forceRefresh,
            revenueRangeId = revenueRangeId,
            orderDateType = orderDateType
        )
        emit(
            result.fold(
                onSuccess = { PreviousRevenueStats.Success(it) },
                onFailure = { PreviousRevenueStats.Error }
            )
        )
    }

    private fun WCRevenueStatsModel.wasFetchedUntil(rangeEnd: Date): Boolean {
        val savedEnd = runCatching {
            SimpleDateFormat(REVENUE_STATS_DATE_FORMAT, Locale.ROOT).parse(endDate)
        }.getOrNull() ?: return false
        return abs(savedEnd.time - rangeEnd.time) <= AnalyticsUpdateDataStore.defaultMaxOutdatedTime
    }

    private fun visitorStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean
    ): Flow<LoadStatsResult> {
        // Visitor stats are only available for Jetpack connected sites
        return when (selectedSite.connectionType) {
            SiteConnectionType.Jetpack -> if (rangeSelection.sumsVisitorsByInterval) {
                summedVisitorStats(rangeSelection, forceRefresh)
            } else {
                combine(
                    totalVisitorStats(rangeSelection, forceRefresh),
                    individualVisitorStats(rangeSelection, forceRefresh)
                ) { total, individual ->
                    if (total.isFailure || individual.isFailure) {
                        VisitorsStatsError
                    } else {
                        val individualStats = individual.getOrThrow()
                        val totalStats = total.getOrThrow()
                        val noIndividualStatsdData = individualStats.isOutdated && individualStats.value.isEmpty()
                        val noTotalStatsData = totalStats.isOutdated && totalStats.value == null
                        if (noIndividualStatsdData && noTotalStatsData) {
                            LoadStatsResult.VisitorStatsLoading
                        } else {
                            VisitorsStatsSuccess(
                                stats = individualStats.value,
                                totalVisitorCount = totalStats.value,
                                isOutdated = individualStats.isOutdated || totalStats.isOutdated
                            )
                        }
                    }
                }
            }

            else -> selectedSite.connectionType?.let {
                flowOf(VisitorStatUnavailable)
            } ?: emptyFlow()
        }
    }

    private fun summedVisitorStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean
    ): Flow<LoadStatsResult> = flow {
        val savedStats = statsRepository.getNewVisitorStats(
            range = rangeSelection.currentRange,
            granularity = rangeSelection.visitorStatsGranularity,
            site = selectedSite.get()
        ).getOrNull()

        // Nothing saved means not loaded yet, so it must not show as 0 visitors
        if (savedStats.isNullOrEmpty()) {
            emit(LoadStatsResult.VisitorStatsLoading)
        } else {
            emit(VisitorsStatsSuccess(savedStats, savedStats.totalVisitors(), isOutdated = forceRefresh))
        }

        emit(
            statsRepository.fetchVisitorStats(
                range = rangeSelection.currentRange,
                granularity = rangeSelection.visitorStatsGranularity,
                forced = forceRefresh
            ).fold(
                onSuccess = { VisitorsStatsSuccess(it, it.totalVisitors()) },
                onFailure = { VisitorsStatsError }
            )
        )
    }

    private fun individualVisitorStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean
    ): Flow<Result<ResultWithOutdatedFlag<Map<String, Int>>>> = flow {
        statsRepository.getNewVisitorStats(
            range = rangeSelection.currentRange,
            granularity = rangeSelection.visitorStatsGranularity,
            site = selectedSite.get()
        ).map { result ->
            emit(Result.success(ResultWithOutdatedFlag(value = result, isOutdated = forceRefresh)))
        }

        emit(
            statsRepository.fetchVisitorStats(
                range = rangeSelection.currentRange,
                granularity = rangeSelection.visitorStatsGranularity,
                forced = forceRefresh
            ).map {
                ResultWithOutdatedFlag(value = it, isOutdated = false)
            }
        )
    }

    private fun totalVisitorStats(
        rangeSelection: StatsTimeRangeSelection,
        forceRefresh: Boolean
    ): Flow<Result<ResultWithOutdatedFlag<Int?>>> = flow {
        if (rangeSelection.selectionType == SelectionType.CUSTOM && rangeSelection.currentRange.dayCount > 1) {
            // Total visitor stats are not available for custom ranges
            emit(Result.success(ResultWithOutdatedFlag(value = null)))
            return@flow
        }

        statsRepository.getTotalVisitorStats(
            date = rangeSelection.currentRange.end,
            granularity = rangeSelection.visitorSummaryStatsGranularity
        ).let {
            emit(Result.success(ResultWithOutdatedFlag(value = it, isOutdated = forceRefresh)))
        }

        emit(
            statsRepository.fetchTotalVisitorStats(
                date = rangeSelection.currentRange.end,
                granularity = rangeSelection.visitorSummaryStatsGranularity,
                forced = forceRefresh
            ).map {
                ResultWithOutdatedFlag(value = it, isOutdated = false)
            }
        )
    }

    private fun isPluginNotActiveError(error: Throwable): Boolean =
        (error as? StatsException)?.error?.type == OrderStatsErrorType.PLUGIN_NOT_ACTIVE

    private fun String.withOrderDateType(orderDateType: WCAnalyticsOrderDateType?): String =
        orderDateType?.let { "$this-${it.value}" } ?: this

    private suspend fun shouldUpdateStats(
        selectionRange: StatsTimeRangeSelection,
        refresh: Boolean,
        analyticData: AnalyticsUpdateDataStore.AnalyticData
    ): Boolean {
        if (refresh) return true
        return analyticsUpdateDataStore
            .shouldUpdateAnalytics(
                rangeSelection = selectionRange,
                analyticData = analyticData
            )
            .firstOrNull() ?: true
    }

    sealed class LoadStatsResult {
        data class RevenueStatsSuccess(
            val stats: WCRevenueStatsModel?,
            val isOutdated: Boolean = false
        ) : LoadStatsResult()

        data class VisitorsStatsSuccess(
            val stats: Map<String, Int>,
            val totalVisitorCount: Int?,
            val isOutdated: Boolean = false
        ) : LoadStatsResult()

        data class RevenueStatsError(val message: String) : LoadStatsResult()
        data object VisitorsStatsError : LoadStatsResult()
        data object PluginNotActive : LoadStatsResult()
        data object VisitorStatUnavailable : LoadStatsResult()
        data object RevenueStatsLoading : LoadStatsResult()
        data object VisitorStatsLoading : LoadStatsResult()

        sealed class PreviousRevenueStats : LoadStatsResult() {
            data class Success(val stats: WCRevenueStatsModel?) : PreviousRevenueStats()
            data object Error : PreviousRevenueStats()
        }
    }

    private companion object {
        const val REVENUE_STATS_DATE_FORMAT = "yyyy-MM-dd'T'HH:mm:ss"
    }
}
