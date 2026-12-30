package com.woocommerce.android.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.wordpress.android.fluxc.model.WCShippingZone
import org.wordpress.android.fluxc.model.WCShippingZoneMethod

class ShippingZoneTest {
    private val zoneMethod =
        WCShippingZoneMethod(3L, zoneId = 1L, methodId = "flat_rate", title = "2-Day", order = 1, cost = "35")
    private val zone = WCShippingZone(id = 1L, name = "US", order = 0, methods = listOf(zoneMethod))

    @Test
    fun `given a method title with html entities, when mapped, then the title is decoded`() {
        val method = zoneMethod.copy(title = "Fast &amp; Free &#8211; Express").toAppModel()

        assertThat(method.title).isEqualTo("Fast & Free – Express")
    }

    @Test
    fun `given a zone name with html entities, when mapped, then the name and its method titles are decoded`() {
        val result = zone.copy(
            name = "US &amp; Canada &#8211; West",
            methods = listOf(zoneMethod.copy(title = "Fast &amp; Free"))
        ).toAppModel()

        assertThat(result.name).isEqualTo("US & Canada – West")
        assertThat(result.methods.single().title).isEqualTo("Fast & Free")
    }

    @Test
    fun `given a plain zone name and method title, when mapped, then both are unchanged`() {
        val result = zone.toAppModel()

        assertThat(result.name).isEqualTo("US")
        assertThat(result.methods.single().title).isEqualTo("2-Day")
    }
}
