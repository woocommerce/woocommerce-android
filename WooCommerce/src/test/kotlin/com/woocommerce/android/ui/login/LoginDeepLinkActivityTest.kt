package com.woocommerce.android.ui.login

import android.content.Intent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class LoginDeepLinkActivityTest {
    @Test
    fun `given allowed woocommerce deep link, when checking deep link, then allowed`() {
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, APP_LOGIN_AUTHORITY)).isTrue()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, QR_LOGIN_AUTHORITY)).isTrue()
    }

    @Test
    fun `given unsupported action, scheme, or authority, when checking deep link, then rejected`() {
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, "jetpack-connected")).isFalse()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_MAIN, SCHEME, APP_LOGIN_AUTHORITY)).isFalse()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, "https", APP_LOGIN_AUTHORITY)).isFalse()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, "user@app-login")).isFalse()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, "APP-LOGIN")).isFalse()
        assertThat(isAllowedLoginDeepLink(Intent.ACTION_VIEW, SCHEME, "app-login:443")).isFalse()
    }

    private companion object {
        const val SCHEME = "woocommerce"
        const val APP_LOGIN_AUTHORITY = "app-login"
        const val QR_LOGIN_AUTHORITY = "qr-login"
    }
}
