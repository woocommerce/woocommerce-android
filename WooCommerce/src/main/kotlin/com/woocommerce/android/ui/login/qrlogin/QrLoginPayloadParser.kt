package com.woocommerce.android.ui.login.qrlogin

import com.woocommerce.android.ui.login.qrlogin.QrLoginPayloadParser.Companion.TOKEN_REGEX
import com.woocommerce.android.ui.login.qrlogin.QrLoginPayloadParser.Companion.WPCOM_TOKEN_REGEX
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import javax.inject.Inject

/**
 * Parses the deep link encoded in a login QR code:
 *
 * ```
 * woocommerce://qr-login?token=<64–512 alphanumeric chars>&siteUrl=<URL-encoded site URL>
 * ```
 *
 * Also accepts the legacy wc-admin `app-login` QR in two shapes
 * (`woocommerce://app-login?siteUrl=…&username=…` and
 * `woocommerce://app-login?siteUrl=…&wpcomEmail=…`) and routes them to the existing login
 * screens — mirroring the OS-deeplink handler in `LoginActivity.handleAppLoginUri`.
 *
 * The same deeplink shape is also used as a "site-URL only" QR — when `token` is missing or
 * blank, the payload becomes [QrLoginPayload.SiteUrl] and the scanner routes the merchant to
 * the site-address login screen with the URL prefilled instead of attempting an exchange.
 *
 * Anything malformed, missing parameters, with the wrong scheme/host, with a token that doesn't
 * match the expected shape, or with a non-https `siteUrl` returns [QrLoginPayload.Invalid].
 * Legacy app-login payloads accept http or https because they hand off to the existing login
 * flows instead of exchanging a bearer ticket. The token shape mirrors the backend contract
 * (currently `wp_generate_password(64, false)` → 64 alphanumerics); the upper bound of 512
 * leaves headroom if the server lengthens the token without forcing a client release in
 * lockstep. The server is still the authority on whether a given token is valid — this is just
 * a sanity gate so obviously-malformed QRs don't advance into the confirmation/exchange flow.
 * `siteUrl` is parsed via OkHttp's [okhttp3.HttpUrl] and rejected if it carries userinfo, query,
 * or fragment components — those have no role in a Woo site root and are classic spoofing
 * surfaces in the confirmation prompt.
 *
 * Also recognises the WordPress.com magic-login QR
 * (`https://wordpress.com/wp-login.php?action=magic-login&scheme=woocommerce&token=…`) and
 * surfaces it as [QrLoginPayload.WpComMagicLinkUrl] for the scanner to hand off via `ACTION_VIEW`.
 */
class QrLoginPayloadParser @Inject constructor() {

    fun parse(raw: String?): QrLoginPayload {
        parseWpComMagicLinkUrl(raw)?.let { return it }
        if (looksLikeInstallQr(raw)) return QrLoginPayload.InstallQrCode
        parseAppLoginDeeplink(raw)?.let { return it }
        return parseQrLoginDeeplink(raw) ?: QrLoginPayload.Invalid
    }

    /**
     * Validates the wp.com magic-login URL and returns it verbatim. The `scheme=woocommerce`
     * requirement is load-bearing: a QR with `scheme=wordpress` is intended for the WordPress
     * app and we must not silently launch its URL here.
     */
    private fun parseWpComMagicLinkUrl(raw: String?): QrLoginPayload.WpComMagicLinkUrl? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        val matches = parsed.scheme == "https" &&
            parsed.host.equals(WP_COM_HOST, ignoreCase = true) &&
            parsed.encodedPath == WP_COM_MAGIC_LINK_PATH &&
            parsed.queryParameter(PARAM_ACTION)?.lowercase() == ACTION_MAGIC_LOGIN &&
            parsed.queryParameter(PARAM_SCHEME)?.lowercase() == SCHEME &&
            !parsed.queryParameter(PARAM_TOKEN).isNullOrBlank()
        return if (matches) QrLoginPayload.WpComMagicLinkUrl(url = trimmed) else null
    }

    /**
     * Parses the `woocommerce://qr-login?...` deeplink. Three valid shapes:
     *  - `token` (matching [TOKEN_REGEX]) + `siteUrl` → [QrLoginPayload.Ticket] (self-hosted AP)
     *  - `siteUrl` only (no/blank `token`) → [QrLoginPayload.SiteUrl] (site-URL prefill)
     *  - `token` (matching [WPCOM_TOKEN_REGEX]) + `encrypted` (non-blank), no `siteUrl` →
     *    [QrLoginPayload.WpComToken] (wp.com QR app login)
     *
     * Anything else returns `null` and the caller maps it to [QrLoginPayload.Invalid]. The wp.com
     * branch is gated on `siteUrl` being absent so a self-hosted `Ticket` payload is never
     * silently rerouted to wp.com if both query params happen to land on the same QR.
     */
    private fun parseQrLoginDeeplink(raw: String?): QrLoginPayload? {
        val uri = parseDeepLink(raw, QR_LOGIN_HOST) ?: return null
        val rawSiteUrl = uri.queryParam(PARAM_SITE_URL)?.takeIf { it.isNotBlank() }
        val rawToken = uri.queryParam(PARAM_TOKEN)?.takeIf { it.isNotBlank() }
        val rawEncrypted = uri.queryParam(PARAM_ENCRYPTED)?.takeIf { it.isNotBlank() }

        // wp.com branch: siteUrl absent, token + encrypted present. The inner shape gate mirrors
        // the [TOKEN_REGEX] sanity check on the self-hosted branch — server is the authority on
        // validity, but obviously-malformed QRs shouldn't advance into the network exchange. A
        // wp.com-shaped payload with a malformed token falls through to the self-hosted block
        // below and is rejected there for lacking a siteUrl, ending up as [QrLoginPayload.Invalid].
        if (rawSiteUrl == null && rawToken != null && rawEncrypted != null) {
            if (WPCOM_TOKEN_REGEX.matches(rawToken)) {
                return QrLoginPayload.WpComToken(token = rawToken, encrypted = rawEncrypted)
            }
        }

        // Self-hosted branches require a valid siteUrl.
        val siteUrl = rawSiteUrl?.let { normalizeSiteUrl(it) } ?: return null
        return when {
            rawToken == null -> QrLoginPayload.SiteUrl(siteUrl = siteUrl)
            TOKEN_REGEX.matches(rawToken) -> QrLoginPayload.Ticket(token = rawToken, siteUrl = siteUrl)
            else -> null
        }
    }

    /**
     * Mirrors the precedence in [com.woocommerce.android.ui.login.LoginActivity.handleAppLoginUri]:
     * `wpcomEmail` wins over `username` when both are present, so a QR that encodes both routes
     * through the WP.com flow just like the OS deeplink would.
     */
    private fun parseAppLoginDeeplink(raw: String?): QrLoginPayload.AppLogin? {
        val uri = parseDeepLink(raw, APP_LOGIN_HOST) ?: return null
        val siteUrl = uri.queryParam(PARAM_SITE_URL)?.let { normalizeSiteUrl(it, allowHttp = true) } ?: return null
        val email = uri.queryParam(PARAM_WP_COM_EMAIL)?.takeIf { it.isNotBlank() }
        val username = uri.queryParam(PARAM_USERNAME)?.takeIf { it.isNotBlank() }
        return when {
            email != null -> QrLoginPayload.AppLogin.WpComEmail(siteUrl = siteUrl, wpComEmail = email)
            username != null -> QrLoginPayload.AppLogin.Credentials(siteUrl = siteUrl, username = username)
            else -> null
        }
    }

    /**
     * The wp-admin onboarding flow renders a QR that points to
     * `https://woocommerce.com/mobile/...` — its purpose is to land users on the App Store /
     * Play Store install pages. If we see one of those URLs we know the merchant scanned the
     * install QR rather than the sign-in QR; the app is already installed, so we can surface
     * a helpful explanation instead of "Not a WooCommerce code".
     */
    private fun looksLikeInstallQr(raw: String?): Boolean {
        val parsed = raw?.trim()?.takeIf { it.isNotEmpty() }?.toHttpUrlOrNull() ?: return false
        if (!parsed.host.equals(INSTALL_QR_HOST, ignoreCase = true)) return false
        val pathSegments = parsed.encodedPathSegments.filter { it.isNotEmpty() }
        return pathSegments.firstOrNull()?.equals(INSTALL_QR_PATH_FIRST_SEGMENT, ignoreCase = true) == true
    }

    private fun parseDeepLink(raw: String?, expectedHost: String): URI? {
        val trimmed = raw?.trim().orEmpty().takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return null
        }
        val schemeMatches = uri.scheme.equals(SCHEME, ignoreCase = true)
        val hostMatches = uri.host?.equals(expectedHost, ignoreCase = true) == true
        val pathAllowed = uri.rawPath.isNullOrEmpty() || uri.rawPath == "/"
        return uri.takeIf { schemeMatches && hostMatches && pathAllowed }
    }

    private fun URI.queryParam(name: String): String? {
        val query = rawQuery ?: return null
        val rawValue = query.split('&').firstNotNullOfOrNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == name) pair.substring(idx + 1) else null
        } ?: return null
        return try {
            URLDecoder.decode(rawValue, Charsets.UTF_8.name())
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Single normalizer for every site-URL we accept. The userinfo/query/fragment and empty path
     * segment (`//`) rejection is security-load-bearing (those are classic spoofing surfaces in the
     * confirmation prompt and in screens that strip the scheme up to the first `//`), so
     * we keep it in one place. [allowHttp] is opt-in for legacy app-login QRs, which hand off to
     * the existing login flows and don't hit the QR-exchange endpoint; everything else stays
     * https-only.
     */
    private fun normalizeSiteUrl(raw: String, allowHttp: Boolean = false): String? {
        if (raw.isBlank()) return null
        val parsed = raw.toHttpUrlOrNull()
            ?.takeIf { it.scheme == "https" || (allowHttp && it.scheme == "http") }
            ?: return null
        val hasUserInfo = parsed.username.isNotEmpty() || parsed.password.isNotEmpty()
        val hasQueryOrFragment = parsed.querySize > 0 || parsed.fragment != null
        val hasEmptyPathSegment = parsed.encodedPathSegments.dropLast(1).any { it.isEmpty() }
        if (hasUserInfo || hasQueryOrFragment || hasEmptyPathSegment) return null
        // Rebuild from the parsed URL so any normalization OkHttp applies (e.g. lowercased host)
        // is reflected in the value we hand to the exchange client and the confirmation dialog.
        return parsed.newBuilder().build().toString().trimEnd('/')
    }

    private companion object {
        const val SCHEME = "woocommerce"
        const val QR_LOGIN_HOST = "qr-login"
        const val APP_LOGIN_HOST = "app-login"
        const val PARAM_TOKEN = "token"
        const val PARAM_SITE_URL = "siteUrl"
        const val PARAM_USERNAME = "username"
        const val PARAM_WP_COM_EMAIL = "wpcomEmail"
        const val PARAM_ENCRYPTED = "encrypted"
        const val PARAM_ACTION = "action"
        const val PARAM_SCHEME = "scheme"
        const val INSTALL_QR_HOST = "woocommerce.com"
        const val INSTALL_QR_PATH_FIRST_SEGMENT = "mobile"
        const val WP_COM_HOST = "wordpress.com"
        const val WP_COM_MAGIC_LINK_PATH = "/wp-login.php"
        const val ACTION_MAGIC_LOGIN = "magic-login"
        val TOKEN_REGEX = Regex("^[A-Za-z0-9]{64,512}$")
        val WPCOM_TOKEN_REGEX = Regex("^[A-Fa-f0-9]{64}:[A-Fa-f0-9]{32}$")
    }
}
