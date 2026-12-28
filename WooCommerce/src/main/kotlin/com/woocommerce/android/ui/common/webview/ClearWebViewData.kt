package com.woocommerce.android.ui.common.webview

import android.webkit.CookieManager
import android.webkit.WebStorage
import com.woocommerce.android.util.CoroutineDispatchers
import com.woocommerce.android.util.WooLog
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.coroutines.resume

class ClearWebViewData @Inject constructor(
    private val cookieManager: Lazy<CookieManager>,
    private val webStorage: Lazy<WebStorage>,
    private val dispatchers: CoroutineDispatchers,
) {
    /**
     * Returns once the data is removed. It never throws, as loading the WebView provider fails on devices where the
     * WebView is missing or being updated.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend operator fun invoke() {
        try {
            withContext(dispatchers.main) {
                webStorage.get().deleteAllData()
                withTimeoutOrNull(COOKIES_REMOVAL_TIMEOUT_MS) { removeAllCookies() }
                    ?: WooLog.w(WooLog.T.UTILS, "Removing the WebView cookies is taking too long")
            }
            withContext(dispatchers.io) { cookieManager.get().flush() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WooLog.e(WooLog.T.UTILS, "Unable to clear the WebView data", e)
        }
    }

    private suspend fun removeAllCookies() = suspendCancellableCoroutine { continuation ->
        cookieManager.get().removeAllCookies { continuation.resume(Unit) }
    }

    companion object {
        private const val COOKIES_REMOVAL_TIMEOUT_MS = 5_000L
    }
}
