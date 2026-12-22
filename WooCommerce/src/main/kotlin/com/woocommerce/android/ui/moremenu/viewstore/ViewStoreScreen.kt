package com.woocommerce.android.ui.moremenu.viewstore

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.common.webview.WebViewAuthenticator
import com.woocommerce.android.ui.compose.component.Toolbar
import com.woocommerce.android.ui.compose.component.web.WCWebView
import com.woocommerce.android.ui.compose.designsystem.icons.Share
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import org.wordpress.android.fluxc.network.UserAgent

@Composable
fun ViewStoreScreen(
    viewState: ViewStoreViewModel.ViewState,
    authenticator: WebViewAuthenticator,
    userAgent: UserAgent,
    onShareClick: () -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(
        topBar = {
            Toolbar(
                title = viewState.title,
                onNavigationButtonClick = onClose,
                actions = {
                    if (viewState.isShareVisible) {
                        IconAction(
                            imageVector = WooIcons.Regular.Share,
                            contentDescription = stringResource(R.string.share_store_button),
                            onClick = onShareClick,
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        WCWebView(
            url = viewState.storeUrl,
            userAgent = userAgent,
            authenticator = authenticator,
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize(),
        )
    }
}
