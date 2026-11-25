package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import org.wordpress.android.fluxc.network.UserAgent
import java.util.UUID

private const val PROFILE_PREFIX = "woopos-"
private val processProfilePrefix = "$PROFILE_PREFIX${UUID.randomUUID()}-"

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WooPosIsolatedWebView(
    url: String,
    userAgent: UserAgent,
    modifier: Modifier = Modifier,
    onUrlLoaded: (String) -> Unit = {},
) {
    val currentOnUrlLoaded by rememberUpdatedState(onUrlLoaded)
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        WooPosErrorScreen(
            modifier = modifier,
            message = stringResource(R.string.error_cant_open_url),
            reason = stringResource(R.string.woopos_webview_update_required),
        )
        return
    }
    val profile = remember {
        val profiles = ProfileStore.getInstance()
        profiles.allProfileNames.filter {
            it.startsWith(PROFILE_PREFIX) && !it.startsWith(processProfilePrefix)
        }.forEach(profiles::deleteProfile)
        "$processProfilePrefix${UUID.randomUUID()}"
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                WebViewCompat.setProfile(this, profile)
                settings.userAgentString = userAgent.webViewUserAgent
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) = currentOnUrlLoaded(url)

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        request.url.scheme !in setOf("https", "http")
                }
                loadUrl(url)
            }
        },
        onRelease = { view ->
            view.stopLoading()
            view.destroy()
            try {
                ProfileStore.getInstance().deleteProfile(profile)
            } catch (_: IllegalStateException) {
                // WebView can retain a loaded profile until process exit; the next process removes it.
            }
        },
    )
}
