package com.woocommerce.android.ui.login.sessionreplace

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.sanitizeDisplayIdentifier
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class SessionReplaceAccountDetails(
    val currentSession: String? = null,
    val incomingTarget: String? = null,
) {
    val hasAnyDetails: Boolean
        get() = !currentSession.isNullOrBlank() || !incomingTarget.isNullOrBlank()
}

internal fun QrLoginPayload.toIncomingTarget(): String? = when (this) {
    is QrLoginPayload.AppLogin.WpComEmail -> wpComEmail.sanitizeDisplayIdentifier().takeIf { it.isNotEmpty() }
    is QrLoginPayload.AppLogin.Credentials -> credentialsIncomingTarget(siteUrl = siteUrl, username = username)
    else -> null
}

internal fun credentialsIncomingTarget(siteUrl: String, username: String): String? {
    val trimmedUser = username.sanitizeDisplayIdentifier().takeIf { it.isNotEmpty() } ?: return null
    return siteUrl.toHttpUrlOrNull()?.host?.let { host -> "$trimmedUser ($host)" } ?: trimmedUser
}
