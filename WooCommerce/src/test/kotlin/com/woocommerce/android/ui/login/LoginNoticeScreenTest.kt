package com.woocommerce.android.ui.login

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.sessionreplace.toIncomingTarget
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class LoginNoticeScreenTest {
    @Test
    fun `given bidi controls and line breaks, when isolating ltr, then strip unsafe characters before wrapping`() {
        val input = "user\u202E\u2069@example.com\r\nfake\u2028line"

        assertThat(input.isolateLtr()).isEqualTo("\u2066user@example.comfakeline\u2069")
    }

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
    fun `given credentials payload with bidi controls in username, when converting payload, then sanitize username`() {
        val credsPayload = QrLoginPayload.AppLogin.Credentials(
            siteUrl = "https://store.example.com",
            username = "admin\u202E\n",
        )

        assertThat(credsPayload.toIncomingTarget()).isEqualTo("admin (store.example.com)")
    }
}
