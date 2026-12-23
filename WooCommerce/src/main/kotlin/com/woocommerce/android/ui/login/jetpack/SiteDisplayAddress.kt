package com.woocommerce.android.ui.login.jetpack

import okhttp3.HttpUrl.Companion.defaultPort
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.wordpress.android.fluxc.utils.HttpsUrlNormalizer

private val httpsUrlNormalizer = HttpsUrlNormalizer()

/**
 * Returns the address without its scheme, starting with the host that requests to this site go to.
 */
fun String.toSiteDisplayAddress(): String {
    val normalizedUrl = runCatching {
        httpsUrlNormalizer.normalize(this, addHttpsSchemeIfMissing = true).normalizedUrl
    }.getOrNull() ?: return this
    val parsed = normalizedUrl.toHttpUrlOrNull() ?: return this
    val host = if (parsed.host.contains(':')) "[${parsed.host}]" else parsed.host
    val port = if (parsed.port == defaultPort(parsed.scheme)) "" else ":${parsed.port}"
    return "$host$port${parsed.encodedPath.trimEnd('/')}"
}
