package com.woocommerce.android.extensions

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URL

fun String.toWebUrlOrNull(): URL? = toHttpUrlOrNull()?.toUrl()
