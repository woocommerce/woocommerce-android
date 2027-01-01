package com.woocommerce.android.ui.dashboard.stats

import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.woocommerce.android.R
import com.woocommerce.android.extensions.convertedFrom
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection
import com.woocommerce.android.ui.analytics.ranges.StatsTimeRangeSelection.SelectionType
import com.woocommerce.android.ui.dashboard.DashboardStatsUsageTracksEventEmitter
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsViewModel.RevenueStatsUiModel
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsViewModel.StatsIntervalUiModel
import com.woocommerce.android.ui.dashboard.stats.DashboardStatsViewModel.VisitorStatsViewState
import com.woocommerce.android.util.CurrencyFormatter
import com.woocommerce.android.util.DateUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DashboardStatsViewTest {
    private lateinit var view: DashboardStatsView
    private lateinit var emDash: String
    private val selection = StatsTimeRangeSelection.build(
        SelectionType.TODAY,
        Date(),
        Calendar.getInstance(),
        Locale.US
    )
    private val visitorsContent = VisitorStatsViewState.Content(
        stats = mapOf("2026-12-17" to 5),
        totalVisitorCount = 5,
        statsRangeSelection = selection,
    )

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val context = ContextThemeWrapper(activity, R.style.Theme_Woo)
        emDash = context.getString(R.string.emdash)
        val currencyFormatter: CurrencyFormatter = mock {
            on { getFormattedAmountZeroRounded(any(), any()) } doReturn "\$0"
            on { formatCurrencyRounded(any(), any()) } doReturn "\$0"
        }
        view = DashboardStatsView(context).apply {
            initView(
                dateUtils = DateUtils(locale = Locale.US, crashLogger = mock(), selectedSite = mock()),
                currencyFormatter = currencyFormatter,
                usageTracksEventEmitter = mock<DashboardStatsUsageTracksEventEmitter>(),
                lifecycleScope = activity.lifecycleScope,
                onViewAnalyticsClick = {},
                onDateSelected = {},
            )
            loadDashboardStats(selection)
        }
        activity.setContentView(view)
        updateOrdersCount(ORDERS_COUNT)
    }

    @Test
    fun `given visitor count was hidden by not loaded state, when same count is shown, then value and conversion show`() {
        view.showVisitorStats(visitorsContent)
        view.showVisitorStats(VisitorStatsViewState.NotLoaded)

        view.showVisitorStats(visitorsContent)
        advanceAnimations()

        assertThat(visitorsValue.isVisible).isTrue()
        assertThat(visitorsValue.text.toString()).isEqualTo("5")
        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIndicator).isVisible).isFalse()
        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIcon).isVisible).isFalse()
        assertThat(conversionValue.isVisible).isTrue()
        assertThat(conversionValue.text.toString()).isEqualTo(ORDERS_COUNT convertedFrom 5)
    }

    @Test
    fun `given visitor stats shown, when not loaded state follows, then visitors and conversion stay hidden`() {
        view.showVisitorStats(visitorsContent)
        view.showVisitorStats(VisitorStatsViewState.NotLoaded)

        advanceAnimations()

        assertThat(visitorsValue.isVisible).isFalse()
        assertThat(conversionValue.isVisible).isFalse()
    }

    @Test
    fun `given visitor stats shown, when header values are cleared, then values stay on em dash`() {
        view.showVisitorStats(visitorsContent)
        updateOrdersCount(ORDERS_COUNT + 1)

        view.clearStatsHeaderValues()
        advanceAnimations()

        assertThat(visitorsValue.text.toString()).isEqualTo(emDash)
        assertThat(view.findViewById<TextView>(R.id.ordersValueTextView).text.toString()).isEqualTo(emDash)
        assertThat(conversionValue.text.toString()).isEqualTo(emDash)
    }

    @Test
    fun `given visitor stats error, when stats are shown, then visitor indicators are shown and values hidden`() {
        view.showVisitorStats(visitorsContent)
        view.showVisitorStats(VisitorStatsViewState.Error)

        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIndicator).isVisible).isTrue()
        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIcon).isVisible).isFalse()
        assertThat(visitorsValue.isVisible).isFalse()
        assertThat(conversionValue.isVisible).isFalse()
        assertThat(view.findViewById<View>(R.id.emptyConversionRateIndicator).isVisible).isTrue()
    }

    @Test
    fun `given visitor stats unavailable, when stats are shown, then visitors and conversion are hidden`() {
        view.showVisitorStats(visitorsContent)
        view.showVisitorStats(VisitorStatsViewState.Unavailable(showJetpackIcon = false))

        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIndicator).isVisible).isTrue()
        assertThat(view.findViewById<View>(R.id.emptyVisitorStatsIcon).isVisible).isFalse()
        assertThat(visitorsValue.isVisible).isFalse()
        assertThat(conversionValue.isVisible).isFalse()
        assertThat(view.findViewById<View>(R.id.emptyConversionRateIndicator).isVisible).isTrue()
    }

    @Test
    fun `given any range, when the chart is shown, then the x axis labels match the range`() {
        val hours = listOf("2026-10-31 13", "2026-10-31 14")
        val days = listOf("2026-10-31", "2026-11-01")
        val months = listOf("2026-10", "2026-11")

        SelectionType.entries.forEach { type ->
            val (intervals, expectedLabels) = when (type) {
                SelectionType.TODAY, SelectionType.YESTERDAY -> hours to listOf("1pm", "2pm")
                SelectionType.LAST_WEEK, SelectionType.WEEK_TO_DATE -> days to listOf("Oct 31", "Nov 1")
                SelectionType.LAST_MONTH, SelectionType.MONTH_TO_DATE -> days to listOf("Oct 31", "1")
                SelectionType.LAST_QUARTER, SelectionType.QUARTER_TO_DATE,
                SelectionType.LAST_YEAR, SelectionType.YEAR_TO_DATE -> months to listOf("Oct", "Nov")

                SelectionType.CUSTOM -> days to listOf("31", "1")
            }

            showChart(type, intervals)

            assertThat(xAxisLabels()).describedAs(type.name).isEqualTo(expectedLabels)
        }
    }

    @Test
    fun `given a range shown by month, when a chart point is selected, then visitors of that month are shown`() {
        listOf(
            SelectionType.LAST_QUARTER,
            SelectionType.QUARTER_TO_DATE,
            SelectionType.LAST_YEAR,
            SelectionType.YEAR_TO_DATE
        ).forEach { type ->
            showChart(type, listOf("2026-10", "2026-11"))
            view.showVisitorStats(
                VisitorStatsViewState.Content(
                    stats = mapOf("2026-10-01" to 7, "2026-11-01" to 9),
                    totalVisitorCount = 16,
                    statsRangeSelection = buildSelection(type),
                )
            )

            view.onValueSelected(Entry(1f, 10f), null)

            assertThat(visitorsValue.text.toString()).describedAs(type.name).isEqualTo("7")
        }
    }

    private val visitorsValue
        get() = view.findViewById<TextView>(R.id.visitorsValueTextview)

    private val conversionValue
        get() = view.findViewById<TextView>(R.id.conversionValueTextView)

    private fun buildSelection(type: SelectionType) = type.generateSelectionData(
        referenceStartDate = GregorianCalendar(2026, Calendar.OCTOBER, 31).time,
        referenceEndDate = GregorianCalendar(2026, Calendar.NOVEMBER, 2).time,
        calendar = Calendar.getInstance(),
        locale = Locale.US
    )

    private fun showChart(type: SelectionType, intervals: List<String>) {
        view.loadDashboardStats(buildSelection(type))
        view.updateView(
            RevenueStatsUiModel(
                intervalList = intervals.map { StatsIntervalUiModel(interval = it, ordersCount = 1, sales = 10.0) },
                totalOrdersCount = intervals.size,
                totalSales = 10.0 * intervals.size,
                currencyCode = "USD",
                rangeId = "r"
            )
        )
    }

    private fun xAxisLabels(): List<String> {
        val xAxis = view.findViewById<LineChart>(R.id.chart).xAxis
        xAxis.mEntries = floatArrayOf(1f, 2f)
        return xAxis.mEntries.map { xAxis.valueFormatter.getAxisLabel(it, xAxis) }
    }

    private fun updateOrdersCount(count: Int) {
        view.updateView(RevenueStatsUiModel(totalOrdersCount = count, currencyCode = "USD", rangeId = "r"))
    }

    private fun advanceAnimations() {
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
    }

    private companion object {
        const val ORDERS_COUNT = 2
    }
}
