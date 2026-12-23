package com.woocommerce.android.extensions

import java.net.MalformedURLException
import java.net.URL

private val WEB_PROTOCOLS = setOf("http", "https")

fun String.toWebUrlOrNull(): URL? =
    try {
        URL(this).takeIf { it.protocol in WEB_PROTOCOLS }
    } catch (_: MalformedURLException) {
        null
    }
