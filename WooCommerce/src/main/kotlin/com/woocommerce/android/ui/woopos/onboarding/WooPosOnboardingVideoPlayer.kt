package com.woocommerce.android.ui.woopos.onboarding

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCloseButton
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_ONBOARDING_VIDEO_URL

/**
 * Keeps YouTube's privacy-enhanced embed of the POS sale video loaded while the onboarding guide is open,
 * so the video is ready when the merchant taps Learn more.
 * Opening youtube.com shows a cookie consent page over the video in some regions; the embed doesn't.
 */
internal class WooPosOnboardingVideoPlayer(private val context: Context) {
    private var loadedWebView: WebView? = null

    val webView: WebView
        get() = loadedWebView ?: createWebView().also { loadedWebView = it }

    fun preload() {
        webView
    }

    /** Stops the video by loading the player again, which also retries a load that failed, e.g. while offline. */
    fun stop() {
        loadedWebView?.let(::loadPlayer)
    }

    fun destroy() {
        loadedWebView?.destroy()
        loadedWebView = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView() = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(Color.Black.toArgb())
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            // Keeps the merchant in the player: its links (the YouTube logo, the title) would open youtube.com,
            // which brings back the cookie consent page the embed avoids.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.isForMainFrame
        }
        loadPlayer(this)
    }

    private fun loadPlayer(webView: WebView) {
        // YouTube refuses to play embeds without a referrer (player error 153), so the page needs an https origin.
        webView.loadDataWithBaseURL("https://${context.packageName}", PLAYER_HTML, "text/html", "UTF-8", null)
    }

    private companion object {
        val PLAYER_HTML = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
            <meta name="referrer" content="strict-origin-when-cross-origin">
            <style>
            html, body { margin: 0; height: 100%; background: #000; }
            iframe { border: 0; width: 100%; height: 100%; }
            </style>
            </head>
            <body>
            <iframe src="$WOO_POS_ONBOARDING_VIDEO_URL"
                    allow="encrypted-media; picture-in-picture; fullscreen"
                    referrerpolicy="strict-origin-when-cross-origin"
                    allowfullscreen></iframe>
            </body>
            </html>
        """.trimIndent()
    }
}

/** Creates the player once per guide and releases its web view when the guide goes away. */
@Composable
internal fun rememberWooPosOnboardingVideoPlayer(): WooPosOnboardingVideoPlayer {
    val context = LocalContext.current
    val player = remember(context) { WooPosOnboardingVideoPlayer(context) }
    DisposableEffect(player) {
        onDispose { player.destroy() }
    }
    return player
}

/** Plays the POS sale video full screen. ✕ and system Back close it, which stops the video. */
@Composable
internal fun WooPosOnboardingVideoDialog(
    player: WooPosOnboardingVideoPlayer,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DisposableEffect(player) {
            onDispose { player.stop() }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .reportWooPosUserActivity()
                .background(MaterialTheme.colorScheme.surfaceBright)
                .systemBarsPadding(),
        ) {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(WooPosSpacing.Small.value),
            ) {
                WooPosCloseButton(
                    contentDescription = stringResource(R.string.close),
                    onClick = onDismiss,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                AndroidView(
                    // The web view outlives the dialog, so it's moved over from the last time the video was shown.
                    factory = { player.webView.apply { (parent as? ViewGroup)?.removeView(this) } },
                    // Sized to the video, so the player doesn't letterbox it with black bars.
                    modifier = Modifier
                        .aspectRatio(VIDEO_ASPECT_RATIO)
                        .background(Color.Black),
                )
            }
        }
    }
}

// The sale video is a vertical YouTube Short.
private const val VIDEO_ASPECT_RATIO = 9f / 16f
