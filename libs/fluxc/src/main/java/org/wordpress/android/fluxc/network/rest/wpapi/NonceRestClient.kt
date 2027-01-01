package org.wordpress.android.fluxc.network.rest.wpapi

import com.android.volley.NetworkResponse
import com.android.volley.NoConnectionError
import com.android.volley.Request.Method
import com.android.volley.RequestQueue
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.apache.commons.text.StringEscapeUtils
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.INVALID_SSL_CERTIFICATE
import org.wordpress.android.fluxc.network.UnexpectedStoreResponse
import org.wordpress.android.fluxc.network.UnexpectedStoreResponseKind
import org.wordpress.android.fluxc.network.UnexpectedStoreResponseLogger
import org.wordpress.android.fluxc.network.UserAgent
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints.AdminBaseVerification
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.Available
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceLoginStep
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.FailedRequest
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.Unknown
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse.Error
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse.Success
import org.wordpress.android.fluxc.utils.AppLogWrapper
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import org.wordpress.android.util.AppLog
import org.wordpress.android.util.HtmlUtils
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

private typealias ValidatedEndpoints = CookieNonceAuthenticationEndpoints.ValidationResult.Valid

@Singleton
class NonceRestClient @Inject constructor(
    private val wpApiEncodedBodyRequestBuilder: WPAPIEncodedBodyRequestBuilder,
    private val currentTimeProvider: CurrentTimeProvider,
    private val appLogWrapper: AppLogWrapper,
    dispatcher: Dispatcher,
    @Named("cookies-no-redirects") requestQueue: RequestQueue,
    userAgent: UserAgent
) : BaseWPAPIRestClient(dispatcher, requestQueue, userAgent) {
    private val nonceMap: MutableMap<String, Nonce> = mutableMapOf()

    fun getNonce(siteUrl: String, username: String?): Nonce? =
        nonceMap[siteUrl.nonceCacheIdentity()]?.takeIf { it.username == username }

    fun getNonce(site: SiteModel): Nonce? = getNonce(site.url, site.username)

    suspend fun requestNonce(site: SiteModel): Nonce {
        if (site.username == null || site.password == null) return Unknown(site.username)
        return requestNonce(CookieNonceAuthenticationEndpoints.from(site), site.username, site.password)
    }

    suspend fun requestNonce(siteUrl: String, username: String, password: String) =
        requestNonce(CookieNonceAuthenticationEndpoints(siteUrl), username, password)

    suspend fun requestNonce(
        endpoints: CookieNonceAuthenticationEndpoints,
        username: String,
        password: String
    ): Nonce {
        val siteIdentity = endpoints.siteUrl
        val validated = when (val result = endpoints.validate()) {
            is CookieNonceAuthenticationEndpoints.ValidationResult.Valid -> result
            is CookieNonceAuthenticationEndpoints.ValidationResult.Invalid -> {
                val type = if (result.endpoint == CookieNonceAuthenticationEndpoints.Endpoint.ADMIN) {
                    CookieNonceErrorType.CUSTOM_ADMIN_URL
                } else {
                    CookieNonceErrorType.CUSTOM_LOGIN_URL
                }
                return cache(siteIdentity, failed(username, type))
            }
        }

        val preflight = when (val result = preflightLogin(validated, username)) {
            is LoginPreflight.Success -> result
            is LoginPreflight.Failure -> {
                return cache(siteIdentity, result.nonce.atStep(CookieNonceLoginStep.LOGIN_PAGE))
            }
        }
        val transaction = LoginTransaction(
            endpoints = validated,
            loginUrl = preflight.transactionUrl,
            nonceUrl = validated.nonceUrlFor(preflight.transactionUrl),
            username = username
        )
        val nonce = when (preflight) {
            is LoginPreflight.LoginForm -> postCredentials(transaction, password)
            is LoginPreflight.AlreadyAuthenticated -> verifyAdminDashboardAndRequestNonce(transaction)
        }
        return cache(siteIdentity, nonce.withVerifiedLoginEntry())
    }

    @Suppress("NestedBlockDepth", "ReturnCount")
    private suspend fun preflightLogin(endpoints: ValidatedEndpoints, username: String): LoginPreflight {
        var currentUrl = endpoints.loginEntryUrl
        var redirectsFollowed = 0
        while (true) {
            when (val response = wpApiEncodedBodyRequestBuilder.syncGetRequest(this, currentUrl.toString())) {
                is Success -> {
                    return when {
                        endpoints.isAdminBase(currentUrl) -> LoginPreflight.AlreadyAuthenticated(currentUrl)
                        response.data.isWordPressAdminDashboard() -> {
                            LoginPreflight.Failure(failed(username, CookieNonceErrorType.CUSTOM_ADMIN_URL))
                        }
                        else -> response.data.loginFormSubmissionUrl(currentUrl, endpoints)
                            ?.let(LoginPreflight::LoginForm)
                            ?: LoginPreflight.Failure(
                                failed(
                                    username = username,
                                    type = CookieNonceErrorType.INVALID_RESPONSE,
                                    unexpectedStoreResponse = response.unexpectedContent(Method.GET, currentUrl)
                                )
                            )
                    }
                }
                is Error -> {
                    if (response.error.isUnclassifiedNoConnectionError()) {
                        return LoginPreflight.Failure(Unknown(username))
                    }
                    val networkResponse = response.error.volleyError?.networkResponse
                    if (networkResponse?.statusCode?.isRedirect() != true) {
                        return LoginPreflight.Failure(
                            loginPageFailure(username, response, networkResponse, currentUrl, endpoints)
                        )
                    }
                    if (redirectsFollowed == MAX_ENDPOINT_REDIRECTS) {
                        return LoginPreflight.Failure(
                            unfollowedRedirect(username, CookieNonceErrorType.CUSTOM_LOGIN_URL, response, currentUrl)
                        )
                    }
                    val redirectUrl = networkResponse.location()
                        ?.let(currentUrl::resolve)
                        ?.withoutFragment()
                        ?.takeIf { endpoints.allows(it, currentUrl) }
                        ?: return LoginPreflight.Failure(
                            unfollowedRedirect(username, CookieNonceErrorType.CUSTOM_LOGIN_URL, response, currentUrl)
                        )
                    currentUrl = redirectUrl
                    redirectsFollowed++
                }
            }
        }
    }

    private suspend fun postCredentials(
        transaction: LoginTransaction,
        password: String
    ): Nonce {
        return when (val response = wpApiEncodedBodyRequestBuilder.syncPostRequest(
            restClient = this,
            url = transaction.loginUrl.toString(),
            body = mapOf(
                "log" to transaction.username,
                "pwd" to password,
                "redirect_to" to transaction.nonceUrl.toString()
            )
        )) {
            is Success -> loginBodyFailure(response, transaction).atStep(CookieNonceLoginStep.CREDENTIALS_SUBMISSION)
            is Error -> handleCredentialError(response, transaction)
        }
    }

    private suspend fun handleCredentialError(
        response: Error<String>,
        transaction: LoginTransaction
    ): Nonce {
        if (response.error.isUnclassifiedNoConnectionError()) return Unknown(transaction.username)

        val networkResponse = response.error.volleyError?.networkResponse
        if (networkResponse?.statusCode?.isRedirect() != true) {
            return failed(
                username = transaction.username,
                type = getLoginErrorType(networkResponse),
                response = response,
                unexpectedStoreResponse = response.unexpectedStatus(Method.POST, transaction.loginUrl)
            ).atStep(CookieNonceLoginStep.CREDENTIALS_SUBMISSION)
        }

        val redirectUrl = networkResponse.location()
            ?.let(transaction.loginUrl::resolve)
            ?.withoutFragment()
            ?.takeIf { transaction.endpoints.allows(it, transaction.loginUrl) }
        return when {
            redirectUrl == transaction.nonceUrl -> verifyAdminDashboardAndRequestNonce(transaction)
            transaction.endpoints.isNonceEndpoint(redirectUrl) -> {
                failed(transaction.username, CookieNonceErrorType.CUSTOM_ADMIN_URL, response)
                    .atStep(CookieNonceLoginStep.CREDENTIALS_SUBMISSION)
            }
            else -> failed(
                username = transaction.username,
                type = CookieNonceErrorType.INVALID_NONCE,
                response = response,
                unexpectedStoreResponse = response.unexpectedRedirect(Method.POST, transaction.loginUrl)
            ).atStep(CookieNonceLoginStep.CREDENTIALS_SUBMISSION)
        }
    }

    private suspend fun verifyAdminDashboardAndRequestNonce(transaction: LoginTransaction): Nonce {
        if (transaction.endpoints.adminBaseVerification == AdminBaseVerification.AUTHENTICATED_DASHBOARD) {
            val dashboardUrl = transaction.endpoints.adminBaseUrlFor(transaction.loginUrl)
            verifyAdminDashboard(transaction.endpoints, dashboardUrl, transaction.username)?.let {
                return it.atStep(CookieNonceLoginStep.DASHBOARD_VERIFICATION)
            }
        }
        return requestNonce(transaction.nonceUrl, transaction.username).atStep(CookieNonceLoginStep.NONCE_RETRIEVAL)
    }

    @Suppress("ReturnCount")
    private suspend fun verifyAdminDashboard(
        endpoints: ValidatedEndpoints,
        initialUrl: HttpUrl,
        username: String
    ): Nonce? {
        var currentUrl = initialUrl
        var redirectsFollowed = 0
        while (true) {
            when (val response = wpApiEncodedBodyRequestBuilder.syncGetRequest(this, currentUrl.toString())) {
                is Success -> {
                    return if (response.data.isWordPressAdminDashboard()) {
                        null
                    } else {
                        failed(
                            username = username,
                            type = CookieNonceErrorType.CUSTOM_ADMIN_URL,
                            unexpectedStoreResponse = response.unexpectedContent(Method.GET, currentUrl)
                        )
                    }
                }
                is Error -> {
                    if (response.error.isUnclassifiedNoConnectionError()) {
                        return Unknown(username)
                    }
                    val networkResponse = response.error.volleyError?.networkResponse
                    if (networkResponse?.statusCode?.isRedirect() != true) {
                        return failed(
                            username = username,
                            type = CookieNonceErrorType.CUSTOM_ADMIN_URL,
                            response = response,
                            unexpectedStoreResponse = if (networkResponse?.statusCode.isMissingPage()) {
                                null
                            } else {
                                response.unexpectedStatus(Method.GET, currentUrl) { it.isWordPressAdminDashboard() }
                            }
                        )
                    }
                    if (redirectsFollowed == MAX_ENDPOINT_REDIRECTS) {
                        return unfollowedRedirect(username, CookieNonceErrorType.CUSTOM_ADMIN_URL, response, currentUrl)
                    }
                    val redirectUrl = networkResponse.location()
                        ?.let(currentUrl::resolve)
                        ?.withoutFragment()
                        ?.takeIf { endpoints.allows(it, currentUrl) }
                        ?: return unfollowedRedirect(
                            username,
                            CookieNonceErrorType.CUSTOM_ADMIN_URL,
                            response,
                            currentUrl
                        )
                    currentUrl = redirectUrl
                    redirectsFollowed++
                }
            }
        }
    }

    private fun loginBodyFailure(response: Success<String>, transaction: LoginTransaction): Nonce {
        val responseBody = response.data.orEmpty()
        val errorMessage = extractErrorMessage(responseBody)
        val errorType = if (responseBody.contains(INVALID_CREDENTIAL_HTML_PATTERN) &&
            errorMessage?.contains("captcha", ignoreCase = true) != true
        ) {
            CookieNonceErrorType.INVALID_CREDENTIALS
        } else {
            CookieNonceErrorType.INVALID_RESPONSE
        }
        val isUnexpectedPage = errorType == CookieNonceErrorType.INVALID_RESPONSE && errorMessage == null
        return failed(
            username = transaction.username,
            type = errorType,
            errorMessage = errorMessage,
            unexpectedStoreResponse = if (isUnexpectedPage) {
                response.unexpectedContent(Method.POST, transaction.loginUrl)
            } else {
                null
            }
        )
    }

    private fun loginPageFailure(
        username: String,
        response: Error<String>,
        networkResponse: NetworkResponse?,
        url: HttpUrl,
        endpoints: ValidatedEndpoints
    ): Nonce = failed(
        username = username,
        type = getLoginErrorType(networkResponse),
        response = response,
        unexpectedStoreResponse = if (networkResponse?.statusCode.isMissingPage()) {
            null
        } else {
            response.unexpectedStatus(Method.GET, url) { it.loginFormSubmissionUrl(url, endpoints) != null }
        }
    )

    private fun unfollowedRedirect(
        username: String,
        type: CookieNonceErrorType,
        response: Error<String>,
        url: HttpUrl
    ) = failed(
        username = username,
        type = type,
        response = response,
        unexpectedStoreResponse = response.unexpectedRedirect(Method.GET, url)
    )

    private fun getLoginErrorType(networkResponse: NetworkResponse?): CookieNonceErrorType = when {
        networkResponse?.statusCode == NOT_FOUND_STATUS_CODE ||
            networkResponse?.statusCode == GONE_STATUS_CODE -> CookieNonceErrorType.CUSTOM_LOGIN_URL
        isBasicAuthError(networkResponse) -> CookieNonceErrorType.BASIC_AUTH_REQUIRED
        else -> CookieNonceErrorType.GENERIC_ERROR
    }

    private fun failed(
        username: String,
        type: CookieNonceErrorType,
        response: Error<String>? = null,
        errorMessage: String? = response?.error?.message,
        unexpectedStoreResponse: UnexpectedStoreResponse? = null
    ): FailedRequest {
        unexpectedStoreResponse?.let {
            appLogWrapper.w(AppLog.T.API, UnexpectedStoreResponseLogger.buildMessage(it))
        }
        return FailedRequest(
            timeOfResponse = currentTimeProvider.currentDate().time,
            username = username,
            type = type,
            networkError = response?.error,
            errorMessage = errorMessage,
            unexpectedStoreResponse = unexpectedStoreResponse
        )
    }

    private fun Success<String>.unexpectedContent(method: Int, url: HttpUrl) = UnexpectedStoreResponse.of(
        kind = UnexpectedStoreResponseKind.UNEXPECTED_CONTENT,
        statusCode = this.statusCode ?: SUCCESS_STATUS_CODE,
        contentType = headers.firstOrNull { it.key.equals(CONTENT_TYPE_HEADER, ignoreCase = true) }?.value,
        body = data.orEmpty(),
        requestType = UnexpectedStoreResponse.requestType(method, url.toString())
    )

    private fun Error<String>.unexpectedStatus(
        method: Int,
        url: HttpUrl,
        isExpectedPage: (String) -> Boolean = { false }
    ): UnexpectedStoreResponse? {
        val body = error.volleyError?.networkResponse?.data?.decodeToString().orEmpty()
        return if (body.hasLoginError() || isExpectedPage(body)) null else unacceptableStatus(method, url)
    }

    private fun Error<String>.unacceptableStatus(method: Int, url: HttpUrl): UnexpectedStoreResponse? =
        error.volleyError?.networkResponse?.takeUnless { isBasicAuthError(it) }?.let {
            UnexpectedStoreResponse.of(UnexpectedStoreResponseKind.UNACCEPTABLE_STATUS_CODE, it, method, url.toString())
        }

    /**
     * A nonce response can hold the nonce itself, even as a server error when a fatal error after the nonce turns it
     * into a 500, so only a web page or a JSON error keeps its excerpt. A PHP warning printed before the nonce starts
     * with a tag too, so a page needs a document tag.
     */
    private fun UnexpectedStoreResponse.withoutPlainTextExcerpt(body: String?): UnexpectedStoreResponse {
        val text = body.orEmpty().trimStart()
        val isPage = text.startsWith('<') && DOCUMENT_TAG_PATTERN.containsMatchIn(text)
        return if (isPage || text.startsWith('{')) this else copy(excerpt = null)
    }

    private fun Error<String>.unexpectedRedirect(method: Int, url: HttpUrl): UnexpectedStoreResponse? =
        error.volleyError?.networkResponse?.let {
            UnexpectedStoreResponse.of(UnexpectedStoreResponseKind.UNEXPECTED_CONTENT, it, method, url.toString())
        }

    /**
     * A missing login page, dashboard or nonce endpoint isn't unexpected: the store may use a custom login or admin
     * address.
     */
    private fun Int?.isMissingPage(): Boolean = this == NOT_FOUND_STATUS_CODE || this == GONE_STATUS_CODE

    private fun String.hasLoginError(): Boolean =
        contains(INVALID_CREDENTIAL_HTML_PATTERN) || extractErrorMessage(this) != null

    private fun isBasicAuthError(networkResponse: NetworkResponse?): Boolean =
        networkResponse?.headers?.keys?.any { it.equals(AUTH_HEADER_KEY, ignoreCase = true) } == true &&
            networkResponse.headers?.values?.any { it.contains(BASIC_AUTH_REALM, ignoreCase = true) } == true

    private suspend fun requestNonce(nonceUrl: HttpUrl, username: String): Nonce {
        return when (val response = wpApiEncodedBodyRequestBuilder.syncGetRequest(this, nonceUrl.toString())) {
            is Success -> if (response.data?.isValidNonce() == true) {
                Available(value = response.data, username = username)
            } else {
                failed(
                    username = username,
                    type = CookieNonceErrorType.INVALID_NONCE,
                    unexpectedStoreResponse = response.unexpectedContent(Method.GET, nonceUrl)
                        .withoutPlainTextExcerpt(response.data)
                )
            }

            is Error -> {
                val networkResponse = response.error.volleyError?.networkResponse
                val statusCode = networkResponse?.statusCode
                val errorType = if (statusCode == NOT_FOUND_STATUS_CODE) {
                    CookieNonceErrorType.CUSTOM_ADMIN_URL
                } else {
                    CookieNonceErrorType.GENERIC_ERROR
                }
                failed(
                    username = username,
                    type = errorType,
                    response = response,
                    unexpectedStoreResponse = when {
                        statusCode?.isRedirect() == true -> response.unexpectedRedirect(Method.GET, nonceUrl)
                        statusCode.isMissingPage() -> null
                        // The credentials were already accepted, so the body can't explain a rejected nonce request.
                        statusCode?.isServerError() == true -> response.unacceptableStatus(Method.GET, nonceUrl)
                            ?.withoutPlainTextExcerpt(networkResponse?.data?.decodeToString())
                        else -> response.unacceptableStatus(Method.GET, nonceUrl)
                    }
                )
            }
        }
    }

    private fun String.toNetworkUrlOrNull() = toHttpUrlOrNull()?.takeIf { it.scheme == "http" || it.scheme == "https" }

    private fun WPAPINetworkError.isUnclassifiedNoConnectionError() =
        volleyError is NoConnectionError && type != INVALID_SSL_CERTIFICATE

    private fun HttpUrl.withoutFragment(): HttpUrl = newBuilder().fragment(null).build()

    private fun Int.isRedirect(): Boolean = this in REDIRECT_STATUS_CODE_START..REDIRECT_STATUS_CODE_END

    private fun Int.isServerError(): Boolean = this in SERVER_ERROR_STATUS_CODE_START..SERVER_ERROR_STATUS_CODE_END

    private fun NetworkResponse.location(): String? = allHeaders
        ?.firstOrNull { it.name.equals(LOCATION_HEADER, ignoreCase = true) }
        ?.value

    private fun <T : Nonce> cache(siteIdentity: String, nonce: T): T = nonce.also {
        nonceMap[siteIdentity.nonceCacheIdentity()] = it
    }

    private fun Nonce.atStep(step: CookieNonceLoginStep): Nonce = if (this is FailedRequest) copy(step = step) else this

    private fun Nonce.withVerifiedLoginEntry(): Nonce = when (this) {
        is Available -> this
        is FailedRequest -> copy(loginEntryVerified = true)
        is Unknown -> copy(loginEntryVerified = true)
    }

    private fun String.nonceCacheIdentity(): String {
        val siteBase = toNetworkUrlOrNull()?.withoutFragment() ?: return this
        val normalizedPath = siteBase.encodedPath.trimEnd('/').ifEmpty { "/" }
        return siteBase.newBuilder().encodedPath(normalizedPath).build().toString()
    }

    private fun extractErrorMessage(htmlResponse: String): String? {
        val regex = Regex("<div[^>]*id=\"login_error\"[^>]*>([\\s\\S]+?)</div>")
        val loginErrorDiv = regex.find(htmlResponse)?.groupValues?.get(1) ?: return null
        val urlRegex = Regex("<a[^>]*href=\".*\"[^>]*>[\\s\\S]+?</a>")
        val errorHtml = loginErrorDiv.replace(urlRegex, "")
        return HtmlUtils.fastStripHtml(errorHtml).trim(' ', '\n')
    }

    @Suppress("ReturnCount")
    private fun String?.loginFormSubmissionUrl(documentUrl: HttpUrl, endpoints: ValidatedEndpoints): HttpUrl? {
        val renderedHtml = this?.replace(NON_RENDERED_REGION_PATTERN, "") ?: return null
        if (NON_RENDERED_MARKER_PATTERN.containsMatchIn(renderedHtml)) return null

        val forms = FORM_REGION_PATTERN.findAll(renderedHtml).toList()
        if (FORM_TAG_PATTERN.findAll(renderedHtml).count() != forms.size * 2) return null
        val credentialForms = forms.map { form ->
            val formAttributes = form.groupValues[1].htmlAttributes() ?: return null
            val inputAttributes = form.groupValues[2].inputAttributes() ?: return null
            formAttributes to inputAttributes
        }.filter { (formAttributes, inputAttributes) ->
            formAttributes.isWordPressLoginForm() && inputAttributes.hasWordPressLoginFields()
        }.take(2)
        val formAttributes = credentialForms.singleOrNull()?.first ?: return null
        if (!formAttributes.value("method").equals(POST_METHOD, ignoreCase = true)) return null

        val action = formAttributes.value("action")?.let(StringEscapeUtils::unescapeHtml4)?.trim().orEmpty()
        val submissionUrl = if (action.isEmpty()) documentUrl else documentUrl.resolve(action) ?: return null
        return submissionUrl.withoutFragment().takeIf { endpoints.allows(it, documentUrl) }
    }

    private fun String.inputAttributes(): List<List<MatchResult>>? = INPUT_PATTERN.findAll(this).toList().map { input ->
        input.groupValues[1].htmlAttributes() ?: return null
    }

    private fun List<MatchResult>.isWordPressLoginForm(): Boolean =
        value(ID_ATTRIBUTE) == LOGIN_FORM_ID && value(NAME_ATTRIBUTE) == LOGIN_FORM_NAME

    private fun List<List<MatchResult>>.hasWordPressLoginFields(): Boolean {
        val loginInput = filter { it.isEnabledInput(LOGIN_FIELD_NAME) }.singleOrNull()
        val passwordInput = filter { it.isEnabledInput(PASSWORD_FIELD_NAME) }.singleOrNull()
        return loginInput?.hasLoginSemantics(LOGIN_FIELD_ID, TEXT_INPUT_TYPE) == true &&
            passwordInput?.hasLoginSemantics(PASSWORD_FIELD_ID, PASSWORD_INPUT_TYPE) == true
    }

    private fun List<MatchResult>.isEnabledInput(name: String): Boolean =
        !has(FORM_ATTRIBUTE) &&
            !has(DISABLED_ATTRIBUTE) &&
            value(NAME_ATTRIBUTE) == name

    private fun List<MatchResult>.hasLoginSemantics(id: String, type: String): Boolean =
        value(ID_ATTRIBUTE) == id && value(TYPE_ATTRIBUTE).equals(type, ignoreCase = true)

    private fun String.htmlAttributes(): List<MatchResult>? {
        val attributes = ATTRIBUTE_PATTERN.findAll(this).toList()
        return attributes.takeIf {
            ATTRIBUTE_PATTERN.replace(this, "").isBlank() &&
                attributes.map { match -> match.groupValues[1].lowercase() }.distinct().size == attributes.size
        }
    }

    private fun List<MatchResult>.has(name: String) = any { it.groupValues[1].equals(name, ignoreCase = true) }

    private fun List<MatchResult>.value(name: String): String? = firstOrNull {
        it.groupValues[1].equals(name, ignoreCase = true)
    }?.groups?.drop(2)?.firstNotNullOfOrNull { it?.value }

    private fun String.isValidNonce(): Boolean = matches(NONCE_PATTERN)

    private fun String?.isWordPressAdminDashboard(): Boolean {
        val body = this ?: return false
        val bodyClasses = BODY_CLASS_PATTERN.find(body)?.groupValues?.get(2) ?: return false
        val classNames = bodyClasses.lowercase().split(WHITESPACE_PATTERN).toSet()
        return "wp-admin" in classNames &&
            "index-php" in classNames &&
            DASHBOARD_WIDGETS_PATTERN.containsMatchIn(body)
    }

    private sealed interface LoginPreflight {
        sealed interface Success : LoginPreflight {
            val transactionUrl: HttpUrl
        }

        data class LoginForm(override val transactionUrl: HttpUrl) : Success
        data class AlreadyAuthenticated(override val transactionUrl: HttpUrl) : Success
        data class Failure(val nonce: Nonce) : LoginPreflight
    }

    private data class LoginTransaction(
        val endpoints: ValidatedEndpoints,
        val loginUrl: HttpUrl,
        val nonceUrl: HttpUrl,
        val username: String
    )

    companion object {
        const val INVALID_CREDENTIAL_HTML_PATTERN = "document.querySelector('form').classList.add('shake')"
        const val AUTH_HEADER_KEY = "WWW-Authenticate"
        const val BASIC_AUTH_REALM = "Basic realm"
        private val BODY_CLASS_PATTERN = Regex(
            """<body\b[^>]*\bclass\s*=\s*(['"])(.*?)\1""", RegexOption.IGNORE_CASE
        )
        private val DASHBOARD_WIDGETS_PATTERN = Regex(
            pattern = """<[^>]*\bid\s*=\s*(['"])dashboard-widgets-wrap\1[^>]*>""",
            option = RegexOption.IGNORE_CASE
        )
        private val NON_RENDERED_REGION_PATTERN = Regex(
            pattern = """<!--.*?-->|<(script|style|template|textarea|title|iframe|noembed|noframes|xmp|svg|math)""" +
                """\b[^>]*>.*?</\1\s*>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val NON_RENDERED_MARKER_PATTERN = Regex(
            pattern = """<!--|</?(?:script|style|template|textarea|title|iframe|noembed|noframes|xmp|svg|math)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val FORM_REGION_PATTERN = Regex(
            pattern = """<form\b([^>]*)>(.*?)</form\s*>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val FORM_TAG_PATTERN = Regex("""</?form\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val INPUT_PATTERN = Regex(
            pattern = """<input\b([^>]*?)\s*/?>""",
            option = RegexOption.IGNORE_CASE
        )
        private val ATTRIBUTE_PATTERN = Regex(
            pattern = """(?:^|\s+)([A-Za-z_:][A-Za-z0-9_.:-]*)""" +
                """(?:\s*=\s*(?:\"([^\"]*)\"|'([^']*)'|([^\s\"'=<>`]+)))?"""
        )
        private val WHITESPACE_PATTERN = Regex("\\s+")
        private val NONCE_PATTERN = Regex("[0-9a-zA-Z]{2,}")
        private val DOCUMENT_TAG_PATTERN = Regex("""<(!doctype|html|head|body|title)\b""", RegexOption.IGNORE_CASE)
        private const val ID_ATTRIBUTE = "id"
        private const val NAME_ATTRIBUTE = "name"
        private const val TYPE_ATTRIBUTE = "type"
        private const val FORM_ATTRIBUTE = "form"
        private const val DISABLED_ATTRIBUTE = "disabled"
        private const val LOGIN_FORM_ID = "loginform"
        private const val LOGIN_FORM_NAME = "loginform"
        private const val LOGIN_FIELD_NAME = "log"
        private const val LOGIN_FIELD_ID = "user_login"
        private const val PASSWORD_FIELD_NAME = "pwd"
        private const val PASSWORD_FIELD_ID = "user_pass"
        private const val TEXT_INPUT_TYPE = "text"
        private const val PASSWORD_INPUT_TYPE = "password"
        private const val POST_METHOD = "post"
        private const val LOCATION_HEADER = "Location"
        private const val CONTENT_TYPE_HEADER = "Content-Type"
        private const val SUCCESS_STATUS_CODE = 200
        private const val NOT_FOUND_STATUS_CODE = 404
        private const val GONE_STATUS_CODE = 410
        private const val MAX_ENDPOINT_REDIRECTS = 3
        private const val REDIRECT_STATUS_CODE_START = 300
        private const val REDIRECT_STATUS_CODE_END = 399
        private const val SERVER_ERROR_STATUS_CODE_START = 500
        private const val SERVER_ERROR_STATUS_CODE_END = 599
    }
}
