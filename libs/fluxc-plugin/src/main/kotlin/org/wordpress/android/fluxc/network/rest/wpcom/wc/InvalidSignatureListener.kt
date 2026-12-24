package org.wordpress.android.fluxc.network.rest.wpcom.wc

import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError

/**
 * Listener for detecting connection errors centrally at the network layer: the [WooError.REST_INVALID_SIGNATURE_CODE]
 * error and application password rejections.
 *
 * Jetpack returns the invalid signature error when signature verification fails on the merchant's site, which is a
 * server-side problem the app cannot fix. A store can also reject an application password with a plugin-specific
 * error. In both cases the implementation can surface this to the merchant and stop silent retries.
 */
interface InvalidSignatureListener {
    /**
     * Called when a request for the given [siteModel] fails with the invalid signature error.
     */
    fun onInvalidSignatureDetected(siteModel: SiteModel)

    /**
     * Called when a request for the given [siteModel] succeeds, allowing the implementation to clear any
     * previously recorded invalid signature or application password rejection state (self-healing once the
     * server-side issue is resolved).
     */
    fun onSuccessfulConnection(siteModel: SiteModel) {}

    /**
     * Called when a request for the given [siteModel] is rejected by the store with a plugin-specific error
     * while using application passwords. The error is not a WordPress core one, so the app can't fix it itself.
     */
    fun onApplicationPasswordRejected(siteModel: SiteModel, error: WPAPINetworkError) {}
}
