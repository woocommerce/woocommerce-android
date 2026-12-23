package com.woocommerce.android.ui.login.jetpack

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class SiteDisplayAddressTest {
    @Test
    fun `given an address without a scheme, when toSiteDisplayAddress, then the host is returned`() {
        assertThat("store.example".toSiteDisplayAddress()).isEqualTo("store.example")
    }

    @Test
    fun `given an https address with a trailing slash, when toSiteDisplayAddress, then the host is returned`() {
        assertThat("https://Store.Example/".toSiteDisplayAddress()).isEqualTo("store.example")
    }

    @Test
    fun `given a subdirectory store, when toSiteDisplayAddress, then the host and path are returned`() {
        assertThat("https://store.example/shop/".toSiteDisplayAddress()).isEqualTo("store.example/shop")
    }

    @Test
    fun `given a non-default port, when toSiteDisplayAddress, then the port is kept`() {
        assertThat("http://store.example:8080/shop".toSiteDisplayAddress()).isEqualTo("store.example:8080/shop")
    }

    @Test
    fun `given an http address on the default port, when toSiteDisplayAddress, then no port is shown`() {
        assertThat("http://store.example".toSiteDisplayAddress()).isEqualTo("store.example")
    }

    @Test
    fun `given an IPv6 host with a custom port and a subdirectory, when toSiteDisplayAddress, then brackets are kept`() {
        assertThat("https://[::1]:8080/shop".toSiteDisplayAddress()).isEqualTo("[::1]:8080/shop")
    }

    @Test
    fun `given an IPv6 host on the default port, when toSiteDisplayAddress, then brackets are kept`() {
        assertThat("https://[::1]".toSiteDisplayAddress()).isEqualTo("[::1]")
    }

    @Test
    fun `given a double slash after the host, when toSiteDisplayAddress, then the real host comes first`() {
        assertThat("attacker.example//realstore.com/shop".toSiteDisplayAddress())
            .isEqualTo("attacker.example//realstore.com/shop")
    }

    @Test
    fun `given an address that cannot be parsed, when toSiteDisplayAddress, then it is returned unchanged`() {
        assertThat("ftp://store.example".toSiteDisplayAddress()).isEqualTo("ftp://store.example")
    }
}
