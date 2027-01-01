package com.woocommerce.android.ui.login.sessionreplace

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.qrlogin.QrLoginPayloadParser
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import java.net.URLEncoder

class SessionReplaceAccountDetailsTest {
    @Test
    fun `given incoming target with only bidi or control chars, when converting payload, then return null`() {
        val emailPayload = QrLoginPayload.AppLogin.WpComEmail(
            siteUrl = "https://store.example.com",
            wpComEmail = "\u202E\u2069\r\n ",
        )
        val credsPayload = QrLoginPayload.AppLogin.Credentials(
            siteUrl = "https://store.example.com",
            username = "\u2066\u202E\t",
        )

        assertThat(emailPayload.toIncomingTarget()).isNull()
        assertThat(credsPayload.toIncomingTarget()).isNull()
    }

    @Test
    fun `given incoming target with some bidi or control chars, when converting payload, then return cleaned target`() {
        val emailPayload = QrLoginPayload.AppLogin.WpComEmail(
            siteUrl = "https://store.example.com",
            wpComEmail = "me@example.com\u202E",
        )
        val credsPayload = QrLoginPayload.AppLogin.Credentials(
            siteUrl = "https://store.example.com",
            username = "admin\u202E\n",
        )

        assertThat(emailPayload.toIncomingTarget()).isEqualTo("me@example.com")
        assertThat(credsPayload.toIncomingTarget()).isEqualTo("admin (store.example.com)")
    }

    @Test
    fun `given QR link names a store, when converting payload, then return its unambiguous address`() {
        val expectedAddresses = mapOf(
            "https://store.example/" to "store.example",
            "https://store.example:443" to "store.example",
            "https://store.example:8443/shop/" to "store.example:8443/shop",
            "https://my-st\u014Dre.example" to "xn--my-stre-9lb.example",
            "https://store.example/\u202Eshop" to "store.example/%E2%80%AEshop",
        )

        expectedAddresses.forEach { (siteUrl, address) ->
            val link = "woocommerce://qr-login?siteUrl=${URLEncoder.encode(siteUrl, "UTF-8")}"
            val siteUrlPayload = QrLoginPayloadParser().parse(link)
            val ticketPayload = QrLoginPayloadParser().parse("$link&token=${"a".repeat(64)}")

            assertThat(siteUrlPayload).isInstanceOf(QrLoginPayload.SiteUrl::class.java)
            assertThat(siteUrlPayload.toIncomingTarget()).isEqualTo(address)
            assertThat(ticketPayload).isInstanceOf(QrLoginPayload.Ticket::class.java)
            assertThat(ticketPayload.toIncomingTarget()).isEqualTo(address)
        }
    }
}
