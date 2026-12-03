package com.woocommerce.android.extensions

import org.assertj.core.api.Assertions.assertThat
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.model.WCSSRModel

@RunWith(RobolectricTestRunner::class)
class WCSSRModelExtTest {
    @Test
    fun `given an unknown latest theme version, when formatting the report, then no update is offered`() {
        listOf<Any?>("", 0, "0", null).forEach { latest ->
            val theme = JSONObject().put("name", "Storefront").put("version", "4.6.2").putOpt("version_latest", latest)

            assertThat(reportFor(theme.toString())).`as`("version_latest = %s", latest ?: "missing")
                .contains("Version: 4.6.2\n")
                .doesNotContain("update to version")
        }
    }

    @Test
    fun `given a newer latest theme version, when formatting the report, then the update is offered`() {
        val report = reportFor("""{"name":"Storefront","version":"4.6.2","version_latest":"4.7.0"}""")

        assertThat(report).contains("Version: 4.6.2 (update to version 4.7.0 available)\n")
    }

    @Test
    fun `given an unknown latest parent theme version, when formatting the report, then no update is offered`() {
        val report = reportFor(
            """{"name":"Child","version":"1.0.0","version_latest":"1.0.0","is_child_theme":true,""" +
                """"parent_name":"Storefront","parent_version":"4.6.2","parent_version_latest":""}"""
        )

        assertThat(report).contains("Parent Theme Name: Storefront\n")
        assertThat(report).doesNotContain("update to version")
    }

    private fun reportFor(theme: String) = WCSSRModel(remoteSiteId = 1L, theme = theme).formatResult()
}
