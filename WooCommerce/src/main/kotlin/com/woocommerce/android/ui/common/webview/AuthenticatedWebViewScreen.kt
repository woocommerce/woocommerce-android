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
import com.woocommerce.android.ui.compose.designsystem.icons.Share
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons

@Composable
fun AuthenticatedWebViewScreen(
    viewModel: AuthenticatedWebViewViewModel,
    host: AuthenticatedWebViewHost?,
) {
    val viewState = viewModel.viewState
    val onClose = viewModel::onClose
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
                    if (viewState.storeUrlToShare != null) {
                        IconAction(
                            imageVector = WooIcons.Regular.Share,
                            contentDescription = stringResource(R.string.share_store_button),
                            onClick = viewModel::onShareStoreClicked,
                        )
                    }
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
        val modifier = Modifier.padding(paddingValues).fillMaxSize()
        if (host == null) {
            viewModel.DefaultWebContent(modifier)
        } else {
            host.AuthenticatedWebContent(viewModel, modifier)
        }
    }
}

@Composable
internal fun AuthenticatedWebViewViewModel.DefaultWebContent(modifier: Modifier) {
    WCWebView(
        url = viewState.urlToLoad,
        userAgent = userAgent,
        modifier = modifier,
        onUrlLoaded = ::onUrlLoaded,
        captureBackPresses = viewState.captureBackButton,
        authenticator = webViewAuthenticator,
    )
}
