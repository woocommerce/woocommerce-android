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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCircularLoadingIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCloseButton
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity

/**
 * Keeps YouTube's privacy-enhanced embed of the POS sale [video] loaded while the onboarding guide is open,
 * so the video is ready when the merchant opens it.
 * Opening youtube.com shows a cookie consent page over the video in some regions; the embed doesn't.
 */
internal class WooPosOnboardingVideoPlayer(
    private val context: Context,
    val video: WooPosOnboardingVideo,
) {
    private var loadedWebView: WebView? = null

    var isLoading by mutableStateOf(true)
        private set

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
        setBackgroundColor(Color.Transparent.toArgb())
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            // Keeps the merchant in the player: its links (the YouTube logo, the title) would open youtube.com,
            // which brings back the cookie consent page the embed avoids.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.isForMainFrame

            override fun onPageFinished(view: WebView, url: String?) {
                isLoading = false
            }
        }
        loadPlayer(this)
    }

    private fun loadPlayer(webView: WebView) {
        isLoading = true
        // YouTube refuses to play embeds without a referrer (player error 153), so the page needs an https origin.
        webView.loadDataWithBaseURL("https://${context.packageName}", playerHtml(video.url), "text/html", "UTF-8", null)
    }

    private companion object {
        fun playerHtml(videoUrl: String) = """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
            <meta name="referrer" content="strict-origin-when-cross-origin">
            <style>
            html, body { margin: 0; height: 100%; }
            iframe { border: 0; width: 100%; height: 100%; }
            </style>
            </head>
            <body>
            <iframe src="$videoUrl"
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
internal fun rememberWooPosOnboardingVideoPlayer(video: WooPosOnboardingVideo): WooPosOnboardingVideoPlayer {
    val context = LocalContext.current
    val player = remember(context, video) { WooPosOnboardingVideoPlayer(context, video) }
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
                Box(
                    contentAlignment = Alignment.Center,
                    // Sized to the video, so the player doesn't letterbox it with black bars.
                    modifier = Modifier
                        .aspectRatio(player.video.aspectRatio)
                        .background(Color.Black),
                ) {
                    // Behind the web view, which is transparent until YouTube draws its player over the spinner.
                    if (player.isLoading) {
                        WooPosCircularLoadingIndicator(
                            modifier = Modifier.size(WooPosComponentSize.Large.value).progressSemantics(),
                        )
                    }
                    AndroidView(
                        // The web view outlives the dialog, so it's moved over from the last time the video was shown.
                        factory = { player.webView.apply { (parent as? ViewGroup)?.removeView(this) } },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
