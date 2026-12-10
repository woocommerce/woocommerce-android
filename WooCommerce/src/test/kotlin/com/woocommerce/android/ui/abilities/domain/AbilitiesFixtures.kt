package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.woocommerce.android.util.UnitTestUtils.jsonFileAs
import java.time.LocalDate

/**
 * Responses from a store with WordPress 7.1.5, WooCommerce 11.4.0-beta.1 and the Shipment Tracking prototype.
 */
object AbilitiesFixtures {
    val ISSUE_INVOICE = OrderCard.Action("mobile-poc/issue-invoice", "Issue invoice")
    val CANCEL_INVOICE = OrderCard.Action("mobile-poc/cancel-invoice", "Cancel invoice")
    val ADD_TRACKING = OrderCard.Action("mobile-poc/add-tracking", "Add tracking")
    val DELETE_FIRST_TRACKING = deleteTracking("31e9f3bd613f1e94564c298dd4ca6d6e", "1Z999AA10123456784")

    val INVOICE_CARD = OrderCard(
        name = "mobile-poc-invoice",
        title = "Invoice",
        rows = listOf(
            OrderCard.Row.Badge("Status", "Accepted"),
            OrderCard.Row.Text("Invoice number", "INV/2026/0001"),
            OrderCard.Row.Date("Issued", LocalDate.of(2026, 12, 7)),
            OrderCard.Row.Text("Tax authority reference", "REF-903235A617"),
        ),
        items = emptyList(),
        actions = listOf(CANCEL_INVOICE),
    )

    val TRACKING_CARD = OrderCard(
        name = "mobile-poc-tracking",
        title = "Shipment tracking",
        rows = emptyList(),
        items = listOf(
            OrderCard.Item(
                title = "1Z999AA10123456784",
                subtitle = "UPS",
                date = LocalDate.of(2026, 12, 3),
                link = "https://www.ups.com/track?loc=en_US&tracknum=1Z999AA10123456784",
                actions = listOf(DELETE_FIRST_TRACKING),
            ),
            OrderCard.Item(
                title = "LC-2026-00042",
                subtitle = "Local Courier",
                date = LocalDate.of(2026, 12, 5),
                link = "https://example.com/track/LC-2026-00042",
                actions = listOf(deleteTracking("1ee019bb4305b8c9b34fd64824665ad6", "LC-2026-00042")),
            ),
        ),
        actions = listOf(ADD_TRACKING),
    )

    fun categories(): JsonArray = load("categories", JsonArray::class.java)

    fun orderWithInvoiceAndTracking(): JsonObject =
        load("orders-query-run-invoice-and-tracking", JsonObject::class.java)

    fun orderWithoutInvoiceOrTracking(): JsonObject =
        load("orders-query-run-no-invoice-or-tracking", JsonObject::class.java)

    fun orderWithFeatureOff(): JsonObject = load("orders-query-run-feature-off", JsonObject::class.java)

    fun ability(name: String): Ability = requireNotNull(Ability.parse(load(name, JsonObject::class.java)))

    fun issueInvoiceOutput(): JsonObject = load("issue-invoice-run", JsonObject::class.java)

    private fun deleteTracking(id: String, number: String) = OrderCard.Action(
        ability = "mobile-poc/delete-tracking",
        label = "Delete tracking",
        input = mapOf("tracking_id" to id),
        itemTitle = number,
    )

    fun json(raw: String): JsonObject = JsonParser.parseString(raw).asJsonObject

    private fun <T> load(name: String, clazz: Class<T>): T = requireNotNull("abilities/$name.json".jsonFileAs(clazz))
}
