package com.woocommerce.android.model

import com.google.gson.Gson
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.wordpress.android.fluxc.model.metadata.WCMetaData
import org.wordpress.android.fluxc.model.metadata.WCMetaDataValue
import org.wordpress.android.fluxc.model.order.WCLineTaxEntry
import org.wordpress.android.fluxc.model.refunds.RefundMapper
import org.wordpress.android.fluxc.model.refunds.WCRefundModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.refunds.RefundRestClient.RefundResponse
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar

class RefundMapperTest {
    private val refundMapper = RefundMapper(Gson())

    @Test
    fun `when mapping refund response with datetime, then dateCreated preserves the time`() {
        val response = RefundResponse(
            refundId = 1L,
            dateCreated = "2024-01-15T14:30:00",
            amount = "10.00",
            reason = "test",
            refundedPayment = false,
            items = null,
            shippingLineItems = null,
            feeLineItems = null
        )

        val model = refundMapper.toModel(response)

        val calendar = Calendar.getInstance().apply {
            time = model.dateCreated
        }
        assertEquals(14, calendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, calendar.get(Calendar.MINUTE))
    }

    @Test
    fun `when mapping refund response with date only, then dateCreated is parsed correctly`() {
        val response = RefundResponse(
            refundId = 1L,
            dateCreated = "2024-01-15",
            amount = "10.00",
            reason = "test",
            refundedPayment = false,
            items = null,
            shippingLineItems = null,
            feeLineItems = null
        )

        val model = refundMapper.toModel(response)

        val calendar = Calendar.getInstance().apply {
            time = model.dateCreated
        }
        assertEquals(2024, calendar.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, calendar.get(Calendar.MONTH))
        assertEquals(15, calendar.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `when mapping refund item from domain model, then extract its properties correctly`() {
        val domainModel = WCRefundModel.WCRefundItem(
            productId = 1,
            quantity = -1,
            itemId = 2,
            name = "name",
            variationId = null,
            subtotal = BigDecimal.TEN,
            total = BigDecimal.TEN,
            totalTax = BigDecimal.TEN,
            sku = "sku",
            price = BigDecimal.TEN,
            metaData = listOf(WCMetaData(id = 0, key = "_refunded_item_id", value = WCMetaDataValue(10)))
        )

        val appModel = domainModel.toAppModel()

        assertEquals(1, appModel.productId)
        assertEquals(1, appModel.quantity)
        assertEquals(2, appModel.id)
        assertEquals("name", appModel.name)
        assertEquals(-1, appModel.variationId)
        assertEquals(BigDecimal.TEN.negate(), appModel.subtotal)
        assertEquals(BigDecimal.TEN.negate(), appModel.total)
        assertEquals(BigDecimal.TEN.negate(), appModel.totalTax)
        assertEquals("sku", appModel.sku)
        assertEquals(BigDecimal.TEN, appModel.price)
        assertEquals(10, appModel.orderItemId)
    }

    @Test
    fun `given item ID is wrapped as String, when mapping refund item from domain model, then extract it correctly`() {
        val domainModel = WCRefundModel.WCRefundItem(
            productId = 1,
            quantity = -1,
            itemId = 2,
            name = "name",
            variationId = null,
            subtotal = BigDecimal.TEN,
            total = BigDecimal.TEN,
            totalTax = BigDecimal.TEN,
            sku = "sku",
            price = BigDecimal.TEN,
            metaData = listOf(WCMetaData(id = 0, key = "_refunded_item_id", value = WCMetaDataValue("10")))
        )

        val appModel = domainModel.toAppModel()

        assertEquals(10, appModel.orderItemId)
    }

    @Test
    fun `given refunded item id is not the first meta entry, when mapping refund item, then it is found by key`() {
        // GIVEN
        val domainModel = givenRefundItem(
            metaData = listOf(
                WCMetaData(id = 0, key = "_reduced_stock", value = WCMetaDataValue("1")),
                WCMetaData(id = 1, key = "_refunded_item_id", value = WCMetaDataValue("10"))
            )
        )

        // WHEN
        val appModel = domainModel.toAppModel()

        // THEN
        assertThat(appModel.orderItemId).isEqualTo(10)
    }

    @Test
    fun `when mapping refund item with taxes, then per-rate taxes are mapped as positive amounts`() {
        // GIVEN
        val domainModel = givenRefundItem(
            taxes = listOf(
                WCLineTaxEntry(rateId = 1, totalString = "-0.17"),
                WCLineTaxEntry(rateId = null, totalString = "-0.05")
            )
        )

        // WHEN
        val appModel = domainModel.toAppModel()

        // THEN
        assertThat(appModel.taxes).containsExactly(Order.LineTaxEntry(rateId = 1, taxAmount = BigDecimal("0.17")))
    }

    private fun givenRefundItem(
        metaData: List<WCMetaData>? = null,
        taxes: List<WCLineTaxEntry>? = null
    ) = WCRefundModel.WCRefundItem(
        productId = 1,
        quantity = -1,
        itemId = 2,
        subtotal = BigDecimal("-3.33"),
        total = BigDecimal("-3.33"),
        totalTax = BigDecimal("-0.17"),
        metaData = metaData,
        taxes = taxes
    )

    @Test
    fun `when mapping shipping lines from domain model, then extract its properties correctly`() {
        val domainModel = WCRefundModel.WCRefundShippingLine(
            id = 1,
            methodId = "methodId",
            methodTitle = "methodTitle",
            totalTax = BigDecimal.TEN,
            total = BigDecimal.TEN,
            metaData = listOf(WCMetaData(id = 0, key = "_refunded_item_id", value = WCMetaDataValue(10)))
        )

        val appModel = domainModel.toAppModel()

        // Intentionally not checking all properties, we have an inconsistency in the function where
        // we negate the totalTax but not the total, and there is no explanation for this.
        // See https://github.com/woocommerce/woocommerce-android/pull/5517#discussion_r774573314
        // We should update the test when we have a clear understanding of the expected behavior.
        // Note: these properties are not used in the app currently.
        assertEquals(10, appModel.itemId)
    }

    @Test
    fun `when mapping fee lines from domain model, then extract its properties correctly`() {
        val domainModel = WCRefundModel.WCRefundFeeLine(
            id = 1,
            name = "name",
            totalTax = BigDecimal.TEN,
            total = BigDecimal.TEN,
            metaData = listOf(WCMetaData(id = 0, key = "_refunded_item_id", value = WCMetaDataValue(10)))
        )

        val appModel = domainModel.toAppModel()

        // See comment in the previous test.
        assertEquals(10, appModel.id)
    }

    @Test
    fun `given a response with a GMT date, when mapping, then it is kept next to the store's local date`() {
        val response = RefundResponse(
            refundId = 1L,
            dateCreated = "2024-01-15T14:30:00",
            amount = "10.00",
            reason = "test",
            refundedPayment = false,
            items = null,
            shippingLineItems = null,
            feeLineItems = null,
            dateCreatedGmt = "2024-01-15T09:30:00"
        )

        val model = refundMapper.toModel(response)

        assertEquals(Instant.parse("2024-01-15T09:30:00Z"), model.dateCreatedGmt?.toInstant())
        val localDate = LocalDateTime.of(2024, 1, 15, 14, 30).atZone(ZoneId.systemDefault())
        assertEquals(localDate.toInstant(), model.dateCreated.toInstant())
    }
}
