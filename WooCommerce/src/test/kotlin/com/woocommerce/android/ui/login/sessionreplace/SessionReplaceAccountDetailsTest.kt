package com.woocommerce.android.ui.login.sessionreplace

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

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
}
