package com.woocommerce.android.ui.login.qrlogin

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The store address as every QR login screen shows it: host, non-default port and path.
 * The host is in punycode form, so internationalized names always read the same way.
 */
internal fun String.toDisplaySiteAddress(): String {
    val url = toHttpUrlOrNull() ?: return this
    val port = if (url.port == HttpUrl.defaultPort(url.scheme)) "" else ":${url.port}"
    return "${url.host}$port${url.encodedPath.trimEnd('/')}"
}
