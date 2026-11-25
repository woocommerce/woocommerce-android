package com.woocommerce.android.ui.common.webview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.common.webview.AuthenticatedWebViewViewModel.DisplayMode
import com.woocommerce.android.ui.compose.component.Toolbar
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WooPosIsolatedWebView
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import org.wordpress.android.fluxc.network.UserAgent

@Composable
fun AuthenticatedWebViewScreen(
    viewViewModel: AuthenticatedWebViewViewModel,
    posSessionState: WooPosAccessSessionState?,
    canAuthenticate: () -> Boolean,
) {
    AuthenticatedWebViewScreen(
        viewState = viewViewModel.viewState,
        posSessionState = posSessionState,
        canAuthenticate = canAuthenticate,
        wpcomWebViewAuthenticator = viewViewModel.webViewAuthenticator,
        userAgent = viewViewModel.userAgent,
        onUrlLoaded = viewViewModel::onUrlLoaded,
        onClose = viewViewModel::onClose
    )
}

@Composable
private fun AuthenticatedWebViewScreen(
    viewState: AuthenticatedWebViewViewModel.ViewState,
    posSessionState: WooPosAccessSessionState?,
    canAuthenticate: () -> Boolean,
    wpcomWebViewAuthenticator: WebViewAuthenticator,
    userAgent: UserAgent,
    onUrlLoaded: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            Toolbar(
                title = viewState.title ?: stringResource(id = R.string.app_name),
                onNavigationButtonClick = onClose,
                navigationIcon = ImageVector.vectorResource(
                    when (viewState.displayMode) {
                        DisplayMode.REGULAR -> R.drawable.ic_back_24dp
                        DisplayMode.MODAL, DisplayMode.TASK -> R.drawable.ic_close_24dp
                    }
                ),
                actions = {
                    if (viewState.displayMode == DisplayMode.TASK) {
                        TextAction(
                            text = stringResource(id = R.string.done),
                            onClick = onClose,
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        val contentModifier = Modifier.padding(paddingValues).fillMaxSize()
        val protected = posSessionState != null && posSessionState != WooPosAccessSessionState.Unprotected
        if (protected && !canAuthenticate()) {
            WooPosTheme {
                if (!posSessionState.isLocked) {
                    WooPosIsolatedWebView(
                        url = viewState.urlToLoad,
                        userAgent = userAgent,
                        modifier = contentModifier,
                        onUrlLoaded = onUrlLoaded,
                    )
                }
            }
        } else if (posSessionState?.isLocked != true) {
            WCWebView(
                url = viewState.urlToLoad,
                userAgent = userAgent,
                authenticator = wpcomWebViewAuthenticator,
                canAuthenticate = canAuthenticate,
                disablePopups = protected,
                onRelease = { if (protected) it.destroy() },
                onUrlLoaded = onUrlLoaded,
                captureBackPresses = viewState.captureBackButton,
                modifier = contentModifier,
            )
        }
    }
}
