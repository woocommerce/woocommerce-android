package com.woocommerce.android.ui.orders.details

import com.woocommerce.android.model.OrderNote
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.DateFormatter
import com.woocommerce.android.viewmodel.ResourceProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class OrderDetailTimelineUiMapperTest {
    private val resourceProvider: ResourceProvider = mock {
        on { getString(any(), any()) } doAnswer { "${it.arguments[0]} ${it.arguments[1]}" }
    }
    private val dateFormatter: DateFormatter = mock {
        on { formatMediumDate(any(), any()) } doAnswer { format("yyyy-MM-dd", it.getArgument(0), it.getArgument(1)) }
        on { formatTime(any(), any()) } doAnswer { format("HH:mm", it.getArgument(0), it.getArgument(1)) }
    }
    private val selectedSite: SelectedSite = mock()
    private val phoneTimeZone = TimeZone.getDefault()

    private val mapper = OrderDetailTimelineUiMapper(resourceProvider, dateFormatter, selectedSite)

    @Before
    fun setup() {
        setTimeZones(phone = "UTC", storeOffset = "0")
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(phoneTimeZone)
    }

    @Test
    fun `given notes from different days, when mapped, then they are grouped by day`() {
        val groups = map(note("2026-07-02T10:00:00Z"), note("2026-07-02T09:00:00Z"), note("2026-07-01T10:00:00Z"))

        assertThat(groups.map { it.dateHeader }).containsExactly("2026-07-02", "2026-07-01")
        assertThat(groups.map { it.entries.size }).containsExactly(2, 1)
    }

    @Test
    fun `when notes are mapped, then only the ones written by a person show the author`() {
        val entries = map(
            note("2026-07-02T10:00:00Z", isCustomerNote = true),
            note("2026-07-02T09:00:00Z"),
            note("2026-07-02T08:00:00Z", isSystemNote = true),
        ).single().entries

        assertThat(entries.map { it.caption }).containsExactly("10:00 · Jane", "09:00 · Jane", "08:00")
        assertThat(entries.map { (it.content as OrderDetailTimelineContentUi.Note).type })
            .containsExactly(OrderDetailNoteType.Customer, OrderDetailNoteType.Private, OrderDetailNoteType.System)
    }

    @Test
    fun `given the phone is in another time zone, when mapped, then entries use the store time`() {
        setTimeZones(phone = "Asia/Tokyo", storeOffset = "5.5")

        val group = map(note("2026-07-01T20:00:00Z", isSystemNote = true)).single()

        assertThat(group.dateHeader).isEqualTo("2026-07-02")
        assertThat(group.entries.single().caption).isEqualTo("01:30")
    }

    @Test
    fun `given the phone is in the store time zone, when mapped, then entries follow daylight saving time`() {
        val newYork = TimeZone.getTimeZone("America/New_York")
        val currentOffsetInHours = newYork.getOffset(System.currentTimeMillis()) / MILLIS_IN_HOUR
        setTimeZones(phone = newYork.id, storeOffset = currentOffsetInHours.toString())

        val entries = map(
            note("2026-07-01T14:00:00Z", isSystemNote = true),
            note("2026-01-01T14:00:00Z", isSystemNote = true),
        ).flatMap { it.entries }

        assertThat(entries.map { it.caption }).containsExactly("10:00", "09:00")
    }

    private fun map(vararg notes: OrderNote) = mapper.map(
        notes = notes.toList(),
        refunds = emptyList(),
        shippingLabels = emptyList(),
        format = { it.toPlainString() },
    ).groups

    private fun note(time: String, isCustomerNote: Boolean = false, isSystemNote: Boolean = false) = OrderNote(
        author = "Jane",
        dateCreated = Date.from(Instant.parse(time)),
        isCustomerNote = isCustomerNote,
        isSystemNote = isSystemNote,
        note = "Note",
    )

    private fun setTimeZones(phone: String, storeOffset: String) {
        TimeZone.setDefault(TimeZone.getTimeZone(phone))
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel().apply { timezone = storeOffset })
    }

    private fun format(pattern: String, date: Date, timeZone: TimeZone): String =
        SimpleDateFormat(pattern, Locale.ROOT).apply { this.timeZone = timeZone }.format(date)

    private companion object {
        const val MILLIS_IN_HOUR = 3_600_000
    }
}
