package com.woocommerce.android.ui.compose.component.web

import android.content.Intent
import android.net.Uri
import android.os.Message
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import com.woocommerce.android.extensions.findActivity
import com.woocommerce.android.media.isContentFromAnotherApp
import java.util.UUID

open class WCWebChromeClient : WebChromeClient() {
    var onProgressChanged: (Int) -> Unit = {}

    /**
     * This method is called when the user chooses a file for file upload.
     *
     * Important: this implementation doesn't handle configuration changes, during which the flow
     * will just be interrupted.
     * Our WebView implementation doesn't survive configuration changes either, so this is fine for now.
     *
     * If we need to handle configuration changes, we'll need the following:
     * - Find a way to keep the WebView instance across configuration changes.
     * - Store the [filePathCallback] during configuration changes (possibly in a ViewModel).
     * - Move the ActivityResultLauncher outside of this method to make sure it's called after the configuration change.
     */
    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams
    ): Boolean {
        val activity = webView.context.findActivity() as? ComponentActivity ?: return false

        val contract = ActivityResultContracts.StartActivityForResult()
        lateinit var launcher: ActivityResultLauncher<Intent>
        launcher = activity.activityResultRegistry.register(
            "WebViewChooser-${UUID.randomUUID()}",
            contract
        ) { result ->
            launcher.unregister()
            val uris = FileChooserParams.parseResult(result.resultCode, result.data)
                ?.filter { it.isContentFromAnotherApp(activity) }
                ?.takeIf { it.isNotEmpty() }
                ?.toTypedArray()
            filePathCallback.onReceiveValue(uris)
        }

        val intent = fileChooserParams.createIntent()
        launcher.launch(intent)

        return true
    }

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        onProgressChanged(newProgress)
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message
    ): Boolean {
        require(view.parent is FrameLayout) {
            "Ensure the WebView is added to a FrameLayout to support popups. Check WCWebView implementation."
        }

        val popupContainer = view.parent as FrameLayout

        val popupWebView = WebView(view.context).apply {
            settings.useWideViewPort = view.settings.useWideViewPort
            settings.loadWithOverviewMode = view.settings.loadWithOverviewMode
            settings.javaScriptEnabled = view.settings.javaScriptEnabled
            settings.domStorageEnabled = view.settings.domStorageEnabled
            settings.setSupportMultipleWindows(true)
        }

        popupWebView.webViewClient = view.webViewClient
        popupWebView.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView) {
                popupContainer.removeView(popupWebView)
                view.isVisible = true
            }
        }

        popupContainer.layoutParams = view.layoutParams
        popupContainer.addView(popupWebView)
        view.isVisible = false

        (resultMsg.obj as WebView.WebViewTransport).webView = popupWebView
        resultMsg.sendToTarget()

        return true
    }
}
