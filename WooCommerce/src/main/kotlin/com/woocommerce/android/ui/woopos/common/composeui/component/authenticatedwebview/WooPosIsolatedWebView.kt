package com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.annotation.RequiresFeature
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.web.WCWebChromeClient
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.compose.component.web.WCWebViewClient
import com.woocommerce.android.ui.compose.component.web.WebViewProgressIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosErrorScreen
import org.wordpress.android.fluxc.network.UserAgent
import java.util.UUID

private const val PROFILE_PREFIX = "woopos-"
private val processProfilePrefix = "$PROFILE_PREFIX${UUID.randomUUID()}-"

@Composable
internal fun WooPosIsolatedWebView(
    url: String,
    userAgent: UserAgent,
    modifier: Modifier = Modifier,
    captureBackPresses: Boolean = true,
    onUrlLoaded: (String) -> Unit = {},
) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        WooPosMultiProfileWebView(url, userAgent, modifier, captureBackPresses, onUrlLoaded)
    } else {
        WooPosErrorScreen(
            modifier = modifier,
            message = stringResource(R.string.error_cant_open_url),
            reason = stringResource(R.string.something_went_wrong_try_again),
        )
    }
}

@RequiresFeature(
    name = WebViewFeature.MULTI_PROFILE,
    enforcement = "androidx.webkit.WebViewFeature#isFeatureSupported",
)
// Lint cannot track the caller's MULTI_PROFILE check into the AndroidView callbacks.
@SuppressLint("RequiresFeature", "SetJavaScriptEnabled")
@Composable
private fun WooPosMultiProfileWebView(
    url: String,
    userAgent: UserAgent,
    modifier: Modifier,
    captureBackPresses: Boolean,
    onUrlLoaded: (String) -> Unit,
) {
    var rendererGone by remember { mutableStateOf(false) }
    if (rendererGone) {
        WooPosErrorScreen(
            modifier = modifier,
            message = stringResource(R.string.error_cant_open_url),
            reason = stringResource(R.string.something_went_wrong_try_again),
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
    val client = remember {
        object : WCWebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val skipUrl = super.shouldOverrideUrlLoading(view, request)
                return skipUrl || request?.url?.scheme !in setOf("https", "http")
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                rendererGone = true
                return true
            }
        }
    }
    val chromeClient = remember {
        object : WCWebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams,
            ) = false
        }
    }
    WCWebView(
        url = url,
        userAgent = userAgent,
        modifier = modifier,
        onPageFinished = { if (!rendererGone) onUrlLoaded(it) },
        captureBackPresses = captureBackPresses,
        disablePopups = true,
        webViewClient = client,
        webChromeClient = chromeClient,
        progressIndicator = WebViewProgressIndicator.None,
        webViewFactory = { context ->
            WebView(context).apply {
                WebViewCompat.setProfile(this, profile)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
            }
        },
        onRelease = { view ->
            if (!rendererGone) view.stopLoading()
            view.destroy()
            try {
                ProfileStore.getInstance().deleteProfile(profile)
            } catch (_: IllegalStateException) {
                // WebView can retain a loaded profile until process exit; the next process removes it.
            }
        },
    )
}
