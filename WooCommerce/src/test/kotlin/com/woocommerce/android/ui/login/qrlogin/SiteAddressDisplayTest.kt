package com.woocommerce.android.ui.login.qrlogin

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class SiteAddressDisplayTest {
    @Test
    fun `given default port and no path, when displayed, then only the host is shown`() {
        assertThat("https://store.example:443/".toDisplaySiteAddress()).isEqualTo("store.example")
    }

    @Test
    fun `given custom port and path, when displayed, then both are shown`() {
        assertThat("https://store.example:8443/shop/".toDisplaySiteAddress()).isEqualTo("store.example:8443/shop")
    }

    @Test
    fun `given internationalized host, when displayed, then punycode is shown`() {
        assertThat("https://my-st\u014Dre.example".toDisplaySiteAddress()).isEqualTo("xn--my-stre-9lb.example")
    }

    @Test
    fun `given non-ASCII path, when displayed, then the path stays encoded`() {
        assertThat("https://store.example/\u202Eshop".toDisplaySiteAddress()).isEqualTo("store.example/%E2%80%AEshop")
    }
}
