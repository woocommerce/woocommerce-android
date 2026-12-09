package com.woocommerce.android.network

import com.woocommerce.android.extensions.stripHtml
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.tools.connectionTypeOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.InvalidSignatureListener
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_STORE_MESSAGE_LENGTH = 240
private val WHITESPACE_REGEX = Regex("[\\s\\u00A0]+")

/**
 * App-wide holder that records when a store request fails with a server-side problem the app can't fix:
 * - the invalid signature error (Jetpack's `rest_invalid_signature`)
 * - a plugin rejecting the application password with an error that isn't a WordPress core one
 *
 * Instead of silently retrying we surface these to the merchant in a dialog shown across the app.
 *
 * The detected state is keyed by the local or remote site id so it only applies to the affected store, and it
 * clears automatically once a request to that store succeeds again (self-healing).
 */
@Singleton
class StoreConnectionErrorMonitor @Inject constructor(
    private val selectedSite: SelectedSite
) : InvalidSignatureListener {
    private val _invalidSignatureDetected = MutableStateFlow<Long?>(null)

    /**
     * Emits the remote site id of the store currently affected by the invalid signature error, or `null`
     * when no store is affected.
     */
    val invalidSignatureDetected: StateFlow<Long?> = _invalidSignatureDetected.asStateFlow()

    private val _applicationPasswordRejected = MutableStateFlow<ApplicationPasswordRejection?>(null)

    /**
     * Emits the rejection of the store currently affected by an application password error, or `null`
     * when no store is affected.
     */
    val applicationPasswordRejected: StateFlow<ApplicationPasswordRejection?> =
        _applicationPasswordRejected.asStateFlow()

    /**
     * Returns `true` when a store connection error is currently active for the selected store.
     */
    fun isDetectedForSelectedSite(): Boolean {
        val site = selectedSite.getOrNull() ?: return false
        val rejection = _applicationPasswordRejected.value
        val isApplicationPasswordRejected = rejection != null && rejection.localSiteId == site.id &&
            site.connectionTypeOrNull == SiteConnectionType.ApplicationPasswords
        return _invalidSignatureDetected.value == site.siteId || isApplicationPasswordRejected
    }

    override fun onInvalidSignatureDetected(siteModel: SiteModel) {
        _invalidSignatureDetected.value = siteModel.siteId
    }

    override fun onApplicationPasswordRejected(siteModel: SiteModel, error: WPAPINetworkError) {
        _applicationPasswordRejected.value = ApplicationPasswordRejection(
            localSiteId = siteModel.id,
            serverMessage = sanitizeStoreErrorMessage(error.message),
            apiErrorCode = error.errorCode?.takeIf { it.isNotBlank() }
        )
    }

    override fun onSuccessfulConnection(siteModel: SiteModel) {
        if (_invalidSignatureDetected.value == siteModel.siteId) {
            _invalidSignatureDetected.value = null
        }
        if (_applicationPasswordRejected.value?.localSiteId == siteModel.id) {
            _applicationPasswordRejected.value = null
        }
    }

    data class ApplicationPasswordRejection(
        val localSiteId: Int,
        val serverMessage: String?,
        val apiErrorCode: String?,
    )
}

/**
 * Turns a server error message into plain text that is safe to show: HTML is stripped, whitespace is collapsed,
 * and long messages are shortened. Returns `null` when nothing readable is left.
 */
fun sanitizeStoreErrorMessage(message: String?): String? {
    val text = message?.stripHtml()?.replace(WHITESPACE_REGEX, " ")?.trim()
    if (text.isNullOrEmpty()) return null
    return if (text.length > MAX_STORE_MESSAGE_LENGTH) {
        text.take(MAX_STORE_MESSAGE_LENGTH).trimEnd() + "…"
    } else {
        text
    }
}
