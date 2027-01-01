package org.wordpress.android.fluxc.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SiteCookieJar @Inject constructor() : CookieJar {
    private val siteCookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cookie ->
            siteCookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            // Setting the domain explicitly makes the cookie available to the subdomains of the host that sent it
            siteCookies += cookie.newBuilder().domain(cookie.domain).build()
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        siteCookies.removeAll { it.expiresAt <= now }
        return siteCookies.filter { it.matches(url) }.sortedByDescending { it.path.length }
    }

    @Synchronized
    fun clear() {
        siteCookies.clear()
    }
}
