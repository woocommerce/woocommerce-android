package com.woocommerce.android.ui.common.webview

import androidx.annotation.VisibleForTesting
import com.woocommerce.android.extensions.isNotNullOrEmpty
import com.woocommerce.android.tools.SelectedSite
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.store.AccountStore
import javax.inject.Inject

class WebViewAuthenticationFlowResolver @Inject constructor(
    private val selectedSite: SelectedSite,
    private val accountStore: AccountStore
) {
    // A list of domains that we know that wordpress.com supports redirecting to
    private val wpComAuthAcceptedDomains
        get() = listOf(
            "wordpress.com",
            "wp.com",
            "jetpack.com",
            "jetpack.wordpress.com",
            "woocommerce.com",
            "adpurchase.wordpress.com"
        )

    fun resolve(url: String): WebViewAuthenticationFlow {
        val currentSite = selectedSite.getOrNull()
        val urlDomain = url.findDomain() ?: return WebViewAuthenticationFlow.None
        val isWPComAuthenticated = accountStore.accessToken.isNotNullOrEmpty() &&
            accountStore.account.userName.isNotNullOrEmpty()

        return when {
            isWPComAuthenticated && wpComAuthAcceptedDomains.any { it == urlDomain } -> {
                WebViewAuthenticationFlow.WPCom
            }

            isWPComAuthenticated && currentSite?.supportsJetpackSSO() == true && url.isPartOf(currentSite) -> {
                WebViewAuthenticationFlow.JetpackSSO
            }

            currentSite?.hasCredentials() == true && url.isPartOf(currentSite) -> {
                WebViewAuthenticationFlow.SiteCredentials
            }

            else -> {
                WebViewAuthenticationFlow.None
            }
        }
    }

    @VisibleForTesting
    fun String.isPartOf(site: SiteModel): Boolean {
        val urlDomain = findDomain() ?: return false
        val siteDomain = site.url?.findDomain() ?: return false
        return urlDomain == siteDomain || urlDomain.endsWith(".$siteDomain")
    }

    private fun String.findDomain(): String? {
        val url = toHttpUrlOrNull()
            ?: takeUnless { "://" in it }
                ?.let { "http://$it".toHttpUrlOrNull() }
                ?.takeIf { it.username.isEmpty() && it.password.isEmpty() }
        return url?.host?.removePrefix("www.")
    }

    private fun SiteModel.supportsJetpackSSO(): Boolean {
        return jetpackModules?.contains("sso") == true
    }

    private fun SiteModel.hasCredentials(): Boolean {
        return username.isNotNullOrEmpty() && password.isNotNullOrEmpty()
    }

    enum class WebViewAuthenticationFlow {
        WPCom, JetpackSSO, SiteCredentials, None
    }
}
