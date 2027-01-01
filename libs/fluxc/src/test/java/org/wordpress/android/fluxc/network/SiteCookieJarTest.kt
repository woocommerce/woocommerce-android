package org.wordpress.android.fluxc.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class SiteCookieJarTest {
    private val siteUrl = "https://store.example/wp-login.php".toHttpUrl()
    private val cookieJar = SiteCookieJar()

    @Test
    fun `given a cookie without a domain, when loading cookies, then return it for the site and its subdomains only`() {
        // GIVEN
        save("logged_in=1; path=/")

        // THEN
        assertThat(cookiesFor("https://store.example/")).containsExactly("logged_in=1")
        assertThat(cookiesFor("https://www.store.example/")).containsExactly("logged_in=1")
        assertThat(cookiesFor("https://mystore.example/")).isEmpty()
        assertThat(cookiesFor("https://other.example/")).isEmpty()
    }

    @Test
    fun `given a saved cookie, when the site sends it again, then keep only the new value`() {
        // GIVEN
        save("logged_in=1; path=/")

        // WHEN
        save("logged_in=2; path=/", "logged_in=3; path=/")

        // THEN
        assertThat(cookiesFor("https://store.example/")).containsExactly("logged_in=3")
    }

    @Test
    fun `given a saved cookie, when the site expires it, then remove it`() {
        // GIVEN
        save("logged_in=1; path=/")

        // WHEN
        save("logged_in=1; path=/; max-age=0")

        // THEN
        assertThat(cookiesFor("https://store.example/")).isEmpty()
    }

    @Test
    fun `when the jar is cleared, then return no cookies`() {
        // GIVEN
        save("logged_in=1; path=/")

        // WHEN
        cookieJar.clear()

        // THEN
        assertThat(cookiesFor("https://store.example/")).isEmpty()
    }

    private fun save(vararg setCookies: String) =
        cookieJar.saveFromResponse(siteUrl, setCookies.map { requireNotNull(Cookie.parse(siteUrl, it)) })

    private fun cookiesFor(url: String) = cookieJar.loadForRequest(url.toHttpUrl()).map { "${it.name}=${it.value}" }
}
