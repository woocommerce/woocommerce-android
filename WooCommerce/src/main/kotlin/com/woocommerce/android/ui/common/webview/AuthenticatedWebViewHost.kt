package com.woocommerce.android.ui.common.webview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

interface AuthenticatedWebViewHost {
    val webViewRoute: Route

    @Composable
    fun AuthenticatedWebContent(viewModel: AuthenticatedWebViewViewModel, modifier: Modifier)

    enum class Route { Default, InApp, Blocked }
}
