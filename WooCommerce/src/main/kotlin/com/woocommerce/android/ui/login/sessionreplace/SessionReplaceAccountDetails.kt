package com.woocommerce.android.ui.login.sessionreplace

data class SessionReplaceAccountDetails(
    val currentSession: String? = null,
    val incomingTarget: String? = null,
) {
    val hasAnyDetails: Boolean
        get() = !currentSession.isNullOrBlank() || !incomingTarget.isNullOrBlank()
}
