package org.wordpress.android.fluxc.model.order

import com.google.gson.Gson
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class LineItemTest {
    @Test
    fun `given add-ons with their own price, when reading them, then price and type are returned`() {
        val sut = lineItemWith(
            """{"key": "Topping", "value": "Salami", "id": 5, "raw_price": 3.5, "price_type": "flat_fee"}"""
        )

        assertThat(sut.getAddOnList()).containsExactly(LineItem.AddOn("Topping", "Salami", "3.5", "flat_fee"))
    }

    @Test
    fun `given add-ons with the price in the name, when reading them, then the name is returned untouched`() {
        val sut = lineItemWith("""{"key": "Topping ($3.00)", "value": "Salami", "id": 5}""")

        assertThat(sut.getAddOnList()).containsExactly(LineItem.AddOn("Topping ($3.00)", "Salami"))
    }

    @Test
    fun `given malformed entries, when reading add-ons, then only the valid ones are returned`() {
        val sut = lineItemWith(
            """"incomplete row", null, [], {"key": "No value"}, {"value": "No name"},
                {"key": "Nested", "value": ["a"]}, {"key": "Count", "value": 2, "raw_price": null}"""
        )

        assertThat(sut.getAddOnList()).containsExactly(LineItem.AddOn("Count", "2"))
    }

    @Test
    fun `given add-ons data that is not a list, when reading add-ons, then none are returned`() {
        val sut = parse("""{"id": 1, "key": "_pao_ids", "value": "unexpected"}""")

        assertThat(sut.getAddOnList()).isEmpty()
    }

    @Test
    fun `given no recorded add-ons, when reading add-ons, then none are returned`() {
        assertThat(LineItem().getAddOnList()).isEmpty()
    }

    @Test
    fun `given a date add-on, when reading add-ons, then the date formatted by the store is returned`() {
        val sut = parse(
            """{"id": 1, "key": "Delivery", "value": "1798588800",
                "display_key": "Delivery", "display_value": "December 30, 2026"},
               {"id": 2, "key": "_pao_ids", "value": [
                {"key": "Delivery", "value": 1798588800, "timestamp": 1798588800, "offset": 0}
               ]}"""
        )

        assertThat(sut.getAddOnList()).containsExactly(LineItem.AddOn("Delivery", "December 30, 2026"))
    }

    private fun lineItemWith(entries: String) = parse("""{"id": 1, "key": "_pao_ids", "value": [$entries]}""")

    private fun parse(metaData: String) =
        Gson().fromJson("""{"id": 999, "meta_data": [$metaData]}""", LineItem::class.java)
}
