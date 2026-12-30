package com.woocommerce.android.ui.login.sessionreplace

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.qrlogin.toDisplaySiteAddress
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
    is QrLoginPayload.Ticket -> siteUrl.toDisplaySiteAddress()
    is QrLoginPayload.SiteUrl -> siteUrl.toDisplaySiteAddress()
    is QrLoginPayload.AppLogin.WpComEmail -> wpComEmail.sanitizeDisplayIdentifier().takeIf { it.isNotEmpty() }
    is QrLoginPayload.AppLogin.Credentials -> {
        val user = username.sanitizeDisplayIdentifier()
        val host = siteUrl.toHttpUrlOrNull()?.host
        when {
            user.isEmpty() -> null
            host == null -> user
            else -> "$user ($host)"
        }
    }
    else -> null
}
