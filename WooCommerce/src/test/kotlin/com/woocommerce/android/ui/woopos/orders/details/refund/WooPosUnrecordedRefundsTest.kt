package com.woocommerce.android.ui.woopos.orders.details.refund

import com.google.gson.Gson
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.orders.OrderTestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.refunds.ComputedRefundLineItem
import org.wordpress.android.fluxc.model.refunds.RefundRequestItem
import org.wordpress.android.fluxc.model.refunds.RefundRequestTax
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WooPosUnrecordedRefundsTest {
    private val selectedSite: SelectedSite = mock {
        on { get() }.thenReturn(site(url = "https://store.example"))
    }
    private val order = OrderTestUtils.generateTestOrder(orderId = 123L).copy(refundTotal = BigDecimal("5.00"))
    private val request = WooPosRefundSubmissionRequest(
        order = order,
        refundAmount = BigDecimal("22.60"),
        refundReason = "Damaged box",
        refundItems = listOf(
            RefundRequestItem(
                itemId = 1L,
                quantity = 1,
                refundTotal = BigDecimal("20.00"),
                refundTax = listOf(RefundRequestTax(taxRateId = 7L, refundTotal = BigDecimal("2.60"))),
            )
        ),
    )

    private val unrecordedRefunds = createUnrecordedRefunds()

    @Test
    fun `given a saved refund, when it is read by a new instance, then the same store update can be sent`() {
        // GIVEN
        unrecordedRefunds.save(request)

        // WHEN
        val refund = createUnrecordedRefunds().get(order.id)

        // THEN
        assertThat(refund?.toStoreUpdateRequest(order)).isEqualTo(request.copy(cardRefundAlreadySucceeded = true))
    }

    @Test
    fun `given a saved server computed refund, when it is read, then its line items are kept`() {
        // GIVEN
        val lineItems = listOf(
            ComputedRefundLineItem.quantityBased(lineItemId = 1L, quantity = 2),
            ComputedRefundLineItem.amountBased(lineItemId = 2L, refundTotal = BigDecimal("3.50")),
        )
        unrecordedRefunds.save(request.copy(refundItems = emptyList(), serverLineItems = lineItems))

        // WHEN
        val refund = unrecordedRefunds.get(order.id)

        // THEN
        assertThat(refund?.serverLineItems).isEqualTo(lineItems)
    }

    @Test
    fun `given a saved refund, when another order or store is read, then nothing is found`() {
        // GIVEN
        unrecordedRefunds.save(request)

        // THEN
        assertThat(unrecordedRefunds.get(order.id + 1)).isNull()
        whenever(selectedSite.get()).thenReturn(site(url = "https://other.example"))
        assertThat(unrecordedRefunds.get(order.id)).isNull()
    }

    @Test
    fun `given a saved refund, when it is removed, then nothing is found`() {
        // GIVEN
        unrecordedRefunds.save(request)

        // WHEN
        unrecordedRefunds.remove(order.id)

        // THEN
        assertThat(unrecordedRefunds.get(order.id)).isNull()
    }

    @Test
    fun `when the refund total of the order grows by the refunded amount, then the refund is recorded`() {
        // GIVEN
        unrecordedRefunds.save(request)
        val refund = checkNotNull(unrecordedRefunds.get(order.id))

        // THEN
        assertThat(refund.isRecordedOn(order)).isFalse()
        assertThat(refund.isRecordedOn(order.copy(refundTotal = BigDecimal("27.59")))).isFalse()
        assertThat(refund.isRecordedOn(order.copy(refundTotal = BigDecimal("27.6")))).isTrue()
    }

    private fun createUnrecordedRefunds() =
        WooPosUnrecordedRefunds(RuntimeEnvironment.getApplication(), selectedSite, Gson())

    private fun site(url: String) = SiteModel().apply { this.url = url }
}
