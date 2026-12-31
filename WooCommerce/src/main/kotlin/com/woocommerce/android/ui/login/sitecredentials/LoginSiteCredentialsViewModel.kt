package com.woocommerce.android.ui.login.sitecredentials

import android.os.Parcelable
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.OnChangedException
import com.woocommerce.android.R
import com.woocommerce.android.WooException
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsEvent.LOGIN_SITE_CREDENTIALS_LOGIN_FAILED
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.applicationpasswords.ApplicationPasswordGenerationException
import com.woocommerce.android.applicationpasswords.ApplicationPasswordsNotifier
import com.woocommerce.android.extensions.combine
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.network.sanitizeStoreErrorMessage
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.WPApiSiteRepository
import com.woocommerce.android.ui.login.WPApiSiteRepository.CookieNonceAuthenticationException
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseFailure
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseSupport
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseFailure.Flow as UnexpectedResponseFlow
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseFailure.Step as UnexpectedResponseStep
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseTracker
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseTracker.Action
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getNullableStateFlow
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType.INVALID_SSL_CERTIFICATE
import org.wordpress.android.fluxc.network.UnexpectedStoreResponse
import org.wordpress.android.fluxc.network.UnexpectedStoreResponseKind
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints.AdminBaseVerification
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints.Endpoint as ValidationEndpoint
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints.ValidationError.INVALID_URL
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints.ValidationResult
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType.BASIC_AUTH_REQUIRED
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType.CUSTOM_ADMIN_URL
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType.INVALID_CREDENTIALS
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceErrorType.INVALID_RESPONSE
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce.CookieNonceLoginStep
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsConfiguration
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsNetwork
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.store.SiteStore.SiteError
import org.wordpress.android.fluxc.utils.HttpsUrlNormalizer
import org.wordpress.android.login.LoginAnalyticsListener
import org.wordpress.android.util.UrlUtils
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.URI
import java.net.URLDecoder
import java.security.GeneralSecurityException
import javax.inject.Inject

@HiltViewModel
@Suppress("LargeClass")
class LoginSiteCredentialsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val httpsUrlNormalizer: HttpsUrlNormalizer,
    private val wpApiSiteRepository: WPApiSiteRepository,
    private val selectedSite: SelectedSite,
    private val loginAnalyticsListener: LoginAnalyticsListener,
    private val unifiedLoginTracker: UnifiedLoginTracker,
    applicationPasswordsNotifier: ApplicationPasswordsNotifier,
    private val analyticsTracker: AnalyticsTrackerWrapper,
    private val appPrefs: AppPrefsWrapper,
    private val resourceProvider: ResourceProvider,
    private val applicationPasswordsConfiguration: ApplicationPasswordsConfiguration,
    private val unexpectedResponseTracker: LoginUnexpectedResponseTracker,
    private val unexpectedResponseSupport: LoginUnexpectedResponseSupport
) : ScopedViewModel(savedStateHandle) {
    companion object {
        const val SITE_ADDRESS_KEY = "site-address"
        const val USERNAME_KEY = "username"
        const val PASSWORD_KEY = "password"
        const val IS_JETPACK_CONNECTED_KEY = "is-jetpack-connected"
        const val WAS_URL_NORMALIZED_TO_HTTPS_KEY = "was-url-normalized-to-https"
        private const val REDIRECTION_URL = "woocommerce://login"
        private const val SUCCESS_PARAMETER = "success"
        private const val USERNAME_PARAMETER = "user_login"
        private const val PASSWORD_PARAMETER = "password"
        private const val SITE_URL_PARAMETER = "site_url"
        private const val HAS_RECONCILED_SITE_URL_KEY = "has-reconciled-site-url"
        private const val LOGIN_ENTRY_URL_KEY = "login-entry-url"
        private const val ADMIN_BASE_URL_KEY = "admin-base-url"
        private const val TUTORIAL_AFTER_ALERT_KEY = "tutorial-after-alert"
        private const val BROWSER_LOGIN_ON_FORM_KEY = "browser-login-on-form"
        private const val APPROVAL_SITE_URL_KEY = "approval-site-url"
    }

    private val wasSiteAddressNormalizedToHttps =
        savedStateHandle[WAS_URL_NORMALIZED_TO_HTTPS_KEY]
            ?: normalizeToHttps(requireNotNull(savedStateHandle.get<String>(SITE_ADDRESS_KEY)))?.wasUpgraded
            ?: false

    private var siteAddress: String
        get() {
            val rawUrl = requireNotNull(savedStateHandle.get<String>(SITE_ADDRESS_KEY))
            return normalizeToHttps(rawUrl)?.normalizedUrl ?: rawUrl
        }
        set(value) {
            savedStateHandle[SITE_ADDRESS_KEY] = normalizeToHttps(value)?.normalizedUrl ?: value
        }

    private fun normalizeToHttps(rawUrl: String): HttpsUrlNormalizer.Result? =
        try {
            httpsUrlNormalizer.normalize(rawUrl, addHttpsSchemeIfMissing = true)
        } catch (_: IllegalArgumentException) {
            null
        }

    // The URL the WP.com `connect/site-info` endpoint reports as the canonical site URL is
    // sometimes wrong — its cache can return an http URL for a site that 301s to https. Once
    // FluxC's WP-API discovery resolves the real scheme, we adopt it and re-attempt login
    // (guarded so a misbehaving server can't trigger a ping-pong update).
    private var hasReconciledSiteUrl: Boolean
        get() = savedStateHandle[HAS_RECONCILED_SITE_URL_KEY] ?: false
        set(value) {
            savedStateHandle[HAS_RECONCILED_SITE_URL_KEY] = value
        }

    private var approvalSiteUrl: String?
        get() = savedStateHandle[APPROVAL_SITE_URL_KEY]
        set(value) {
            savedStateHandle[APPROVAL_SITE_URL_KEY] = value
        }

    private val authError = savedStateHandle.getNullableStateFlow(
        scope = viewModelScope,
        initialValue = null,
        clazz = AuthenticationError::class.java,
        key = "site-credentials-auth-error"
    )
    private val fetchedSiteId = savedStateHandle.getStateFlow(viewModelScope, -1, "site-id")

    private val loadingMessage = savedStateHandle.getStateFlow(viewModelScope, 0, "loading-message")
    private val endpointRecovery = savedStateHandle.getNullableStateFlow(
        scope = viewModelScope,
        initialValue = null,
        clazz = EndpointRecovery::class.java,
        key = "endpoint-recovery"
    )
    private val unexpectedResponse = savedStateHandle.getNullableStateFlow(
        scope = viewModelScope,
        initialValue = null,
        clazz = LoginUnexpectedResponseFailure::class.java,
        key = "unexpected-response"
    )
    private val offersBrowserLogin = savedStateHandle.getStateFlow(viewModelScope, false, BROWSER_LOGIN_ON_FORM_KEY)
    private val formUnexpectedResponse = savedStateHandle.getNullableStateFlow(
        scope = viewModelScope,
        initialValue = null,
        clazz = LoginUnexpectedResponseFailure::class.java,
        key = "form-unexpected-response"
    )
    private val tutorialErrorMessage = savedStateHandle.getNullableStateFlow(
        scope = viewModelScope,
        initialValue = null,
        clazz = UiString::class.java,
        key = "tutorial-error-message"
    )
    private val credentialsLoginFlow = savedStateHandle.getStateFlow(
        scope = viewModelScope,
        initialValue = UnexpectedResponseFlow.SITE_CREDENTIALS,
        key = "credentials-login-flow"
    )
    private var pendingUnexpectedResponse: LoginUnexpectedResponseFailure? = null
    private var retryingStep: UnexpectedResponseStep? = null
    private var hasPassedRetryingStep = false

    private val SiteModel?.applicationPasswordAuthorizationUrl: String?
        get() = this?.applicationPasswordsAuthorizeUrl
            ?.let { url ->
                "$url?app_name=${applicationPasswordsConfiguration.applicationName}&success_url=$REDIRECTION_URL"
            }

    private val username: String
        get() = savedStateHandle[USERNAME_KEY] ?: ""

    private val password: String
        get() = savedStateHandle[PASSWORD_KEY] ?: ""

    val viewState = combine(
        flowOf(siteAddress.removeSchemeAndSuffix()),
        savedStateHandle.getStateFlow(USERNAME_KEY, ""),
        savedStateHandle.getStateFlow(PASSWORD_KEY, ""),
        loadingMessage.map { message -> message.takeIf { it != 0 } },
        authError,
        endpointRecovery,
        unexpectedResponse,
        offersBrowserLogin,
        formUnexpectedResponse
    ) { siteAddress, username, password, loadingMessage, authenticationError, endpointRecovery, unexpectedResponse,
        offersBrowserLogin, formUnexpectedResponse ->
        ViewState(
            siteUrl = siteAddress,
            username = username,
            password = password,
            loadingMessage = loadingMessage,
            authenticationError = authenticationError,
            endpointRecovery = endpointRecovery,
            unexpectedResponse = unexpectedResponse,
            offersBrowserLogin = offersBrowserLogin,
            formUnexpectedResponse = formUnexpectedResponse
        )
    }.asLiveData()

    init {
        loginAnalyticsListener.trackUsernamePasswordFormViewed(isWpcom = false)
        applicationPasswordsNotifier.featureUnavailableEvents
            .onEach {
                triggerEvent(
                    ShowApplicationPasswordsUnavailableScreen(
                        siteAddress = siteAddress,
                        isJetpackConnected = savedStateHandle[IS_JETPACK_CONNECTED_KEY]!!
                    )
                )
            }
            .launchIn(this)
        recordShownErrors()
    }

    private fun recordShownErrors() {
        merge(
            authError.filterNotNull().map { it.errorMessage.toPresentableString() },
            endpointRecovery.mapNotNull { it?.errorMessage?.toPresentableString() },
            unexpectedResponse.filterNotNull().map {
                resourceProvider.getString(R.string.login_unexpected_response_title)
            }
        )
            .onEach { unifiedLoginTracker.onErrorShown(it) }
            .launchIn(this)
    }

    private fun showErrorSnackbar(@StringRes message: Int) {
        unifiedLoginTracker.onErrorShown(resourceProvider.getString(message))
        triggerEvent(ShowSnackbar(message))
    }

    fun onUsernameChanged(username: String) {
        savedState[USERNAME_KEY] = username
        fetchedSiteId.value = -1
    }

    fun onPasswordChanged(password: String) {
        savedState[PASSWORD_KEY] = password
        fetchedSiteId.value = -1
    }

    fun onEndpointUrlChanged(url: String) {
        endpointRecovery.value = endpointRecovery.value?.copy(url = url, errorMessage = null)
    }

    private suspend fun continueEndpointRecovery(recovery: EndpointRecovery): Boolean {
        val candidateUrl = normalizeToHttps(recovery.url)?.normalizedUrl ?: recovery.url
        val endpoints = currentAuthenticationEndpoints(recovery.copy(url = candidateUrl))
            .withSiteSchemeFrom(candidateUrl)
        return when (val validation = endpoints.validate()) {
            is ValidationResult.Valid -> {
                val validatedEndpoints = endpoints.withValidatedUrls(validation)
                endpointRecovery.value = recovery.copy(
                    url = when (recovery.type) {
                        EndpointType.LOGIN -> validation.loginEntryUrl.toString()
                        EndpointType.ADMIN -> validation.adminBaseUrl.toString()
                    },
                    errorMessage = null
                )
                login(validatedEndpoints, recovery.type)
            }

            is ValidationResult.Invalid -> {
                val errorMessage = validation.error.toUiString()
                if (validation.endpoint == recovery.type.validationEndpoint) {
                    endpointRecovery.value = recovery.copy(errorMessage = errorMessage)
                } else {
                    endpointRecovery.value = recovery.copy(errorMessage = null)
                    authError.value = AuthenticationError(
                        errorMessage = if (validation.endpoint == ValidationEndpoint.CANONICAL) {
                            UiStringRes(R.string.error_generic)
                        } else {
                            errorMessage
                        },
                        showWpAdminFallbackOption = true
                    )
                }
                false
            }
        }
    }

    fun onEndpointRecoveryCancelClick() {
        endpointRecovery.value = null
    }

    fun onContinueClick() = launch {
        clearUnexpectedResponseOptions()
        endpointRecovery.value?.let {
            continueEndpointRecovery(it)
            return@launch
        }
        loginAnalyticsListener.trackSubmitClicked()
        val site = fetchedSiteId.value.takeIf { it != -1 }?.let { wpApiSiteRepository.getSiteByLocalId(it) }
        if (site?.username != null) {
            // The login already succeeded, proceed to fetching user info
            fetchUserInfo()
        } else {
            login()
        }
    }

    fun onErrorDialogDismissed() {
        authError.value = null
    }

    fun onUnexpectedResponseRetryClick() {
        val failure = unexpectedResponse.value ?: return
        unexpectedResponseTracker.trackActionTapped(failure, Action.RETRY)
        unexpectedResponse.value = null
        authError.value = null
        clearUnexpectedResponseOptions()
        launch {
            unexpectedResponseTracker.trackRetryResult(failure, isSuccess = retry(failure.step))
        }
    }

    fun onUnexpectedResponseContactSupportClick() {
        val failure = formUnexpectedResponse.value ?: return
        unexpectedResponseTracker.trackActionTapped(failure, Action.CONTACT_SUPPORT)
        triggerEvent(
            unexpectedResponseSupport.contactSupportEvent(failure, siteAddress)
        )
    }

    fun onUnexpectedResponseDismissClick() {
        val failure = unexpectedResponse.value ?: return
        unexpectedResponseTracker.trackActionTapped(failure, Action.DISMISS)
        unexpectedResponse.value = null
    }

    fun onUnexpectedResponseBrowserLoginClick() {
        if (!offersBrowserLogin.value) return
        val tutorial = savedStateHandle.remove<ApplicationPasswordTutorial>(TUTORIAL_AFTER_ALERT_KEY)
        if (tutorial != null && fetchedSiteId.value != -1) {
            triggerEvent(tutorial.toEvent())
        } else {
            onStartWebAuthorizationClick()
        }
    }

    fun onResetPasswordClick() {
        triggerEvent(ShowResetPasswordScreen(siteAddress))
    }

    fun onStartWebAuthorizationClick() {
        launch {
            authError.value = null
            fetchSiteForTutorial()
        }
    }

    fun onPasswordTutorialAborted() {
        fetchedSiteId.value = -1
    }

    fun onBackClick() {
        triggerEvent(Exit)
    }

    fun onHelpButtonClick() {
        viewState.value?.let {
            triggerEvent(ShowHelpScreen(siteAddress, it.username))
        }
    }

    fun onWebAuthorizationUrlLoaded(url: String) {
        if (url.startsWith(REDIRECTION_URL)) {
            launch {
                val params = url.redirectionQueryParameters()

                val isSuccess = params[SUCCESS_PARAMETER]?.toBoolean() ?: true
                if (!isSuccess) {
                    fetchedSiteId.value = -1

                    analyticsTracker.track(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_REJECTED)
                    showErrorSnackbar(R.string.login_site_credentials_web_authorization_connection_rejected)
                    return@launch
                }

                if (!isApprovedByThisStore(params[SITE_URL_PARAMETER])) {
                    onAuthorizationSiteMismatch(AnalyticsTracker.VALUE_STEP_AFTER_APPROVAL)
                    return@launch
                }

                val username = params[USERNAME_PARAMETER]
                val password = params[PASSWORD_PARAMETER]
                if (username.isNullOrEmpty() || password.isNullOrEmpty()) {
                    fetchedSiteId.value = -1
                    showErrorSnackbar(R.string.error_generic)
                    return@launch
                }

                analyticsTracker.track(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_APPROVED)
                try {
                    wpApiSiteRepository.saveApplicationPassword(fetchedSiteId.value, username, password)
                } catch (e: GeneralSecurityException) {
                    WooLog.e(WooLog.T.LOGIN, "Failed to save the application password", e)
                    fetchedSiteId.value = -1
                    showErrorSnackbar(R.string.error_generic)
                    return@launch
                }
                credentialsLoginFlow.value = UnexpectedResponseFlow.APP_PASSWORD
                fetchUserInfo()
            }
        }
    }

    private fun isApprovedByThisStore(redirectSiteUrl: String?): Boolean =
        ApplicationPasswordSiteMatcher.isWithinSite(siteAddress, redirectSiteUrl) ||
            ApplicationPasswordSiteMatcher.isWithinSite(approvalSiteUrl, redirectSiteUrl)

    fun onWebAuthorizationForeignHost() {
        onAuthorizationSiteMismatch(AnalyticsTracker.VALUE_STEP_DURING_APPROVAL)
    }

    private fun onAuthorizationSiteMismatch(step: String) {
        fetchedSiteId.value = -1
        loadingMessage.value = 0
        analyticsTracker.track(
            AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
            properties = mapOf(AnalyticsTracker.KEY_STEP to step)
        )
        showErrorSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch)
    }

    private fun String.redirectionQueryParameters(): Map<String, String> {
        val query = runCatching { URI(this).rawQuery }.getOrNull() ?: return emptyMap()
        return query.split("&")
            .mapNotNull { parameter ->
                val name = parameter.substringBefore("=", missingDelimiterValue = "")
                if (name.isEmpty()) return@mapNotNull null
                runCatching {
                    URLDecoder.decode(name, Charsets.UTF_8.name()) to
                        URLDecoder.decode(parameter.substringAfter("="), Charsets.UTF_8.name())
                }.getOrNull()
            }
            .toMap()
    }

    fun onWooInstallationAttempted() = launch {
        // Retry fetching the site to check if WooCommerce was installed
        fetchSite()
    }

    fun retryApplicationPasswordsCheck() = launch {
        fetchedSiteId.value = -1
        endpointRecovery.value?.let { continueEndpointRecovery(it) } ?: login()
    }

    private suspend fun login(
        endpoints: CookieNonceAuthenticationEndpoints = currentAuthenticationEndpoints(),
        retryingEndpoint: EndpointType? = null
    ): Boolean {
        loadingMessage.value = R.string.logging_in
        credentialsLoginFlow.value = UnexpectedResponseFlow.SITE_CREDENTIALS
        pendingUnexpectedResponse = null
        val result = wpApiSiteRepository.login(
            url = siteAddress,
            username = username,
            password = password,
            endpoints = endpoints
        )
        result.fold(
            onSuccess = { completeNativeAuthentication(endpoints) },
            onFailure = { handleLoginFailure(it, endpoints, retryingEndpoint) }
        )
        loadingMessage.value = 0
        return result.isSuccess
    }

    private suspend fun retry(step: UnexpectedResponseStep): Boolean = when (step) {
        UnexpectedResponseStep.LOGIN_PAGE,
        UnexpectedResponseStep.CREDENTIALS_SUBMISSION,
        UnexpectedResponseStep.DASHBOARD_VERIFICATION,
        UnexpectedResponseStep.NONCE_RETRIEVAL -> retryLogin(step)
        UnexpectedResponseStep.APP_PASSWORD_GENERATION ->
            fetchUserInfo().exceptionOrNull()?.isPasswordGenerationFailure() != true
        UnexpectedResponseStep.USER_ROLE_CHECK -> fetchUserInfo().getOrDefault(false)
        UnexpectedResponseStep.WOO_PLUGIN_CHECK -> fetchSite()
        UnexpectedResponseStep.APP_PASSWORD_AUTHORIZATION_URL -> fetchSiteForTutorial(tutorialErrorMessage.value)
    }

    /**
     * Counts as a success once any login attempt gets past the step that failed, even if a later step fails.
     */
    private suspend fun retryLogin(failedStep: UnexpectedResponseStep): Boolean {
        retryingStep = failedStep
        hasPassedRetryingStep = false
        endpointRecovery.value?.let { continueEndpointRecovery(it) } ?: login()
        retryingStep = null
        return hasPassedRetryingStep
    }

    private fun CookieNonceLoginStep.isAfter(step: UnexpectedResponseStep): Boolean {
        val failedStep = CookieNonceLoginStep.entries.firstOrNull { UnexpectedResponseStep.of(it) == step }
            ?: return false
        return ordinal > failedStep.ordinal
    }

    private suspend fun completeNativeAuthentication(endpoints: CookieNonceAuthenticationEndpoints) {
        if (retryingStep != null) hasPassedRetryingStep = true
        promoteValidatedEndpoints(endpoints)
        endpointRecovery.value = null
        fetchSite()
    }

    private suspend fun handleLoginFailure(
        exception: Throwable,
        endpoints: CookieNonceAuthenticationEndpoints,
        retryingEndpoint: EndpointType?
    ) {
        val authenticationError = exception as? CookieNonceAuthenticationException
        val loginEntryWasVerified = authenticationError?.loginEntryVerified == true ||
            authenticationError?.errorType == CUSTOM_ADMIN_URL
        val hasVerifiedCustomLoginEntry = endpoints.loginEntryUrl != null && loginEntryWasVerified

        if (retryingEndpoint == EndpointType.LOGIN && hasVerifiedCustomLoginEntry) {
            promoteValidatedEndpoint(EndpointType.LOGIN, endpoints)
            endpointRecovery.value = null
        }

        val failedStep = authenticationError?.step
        val retryingStep = retryingStep
        if (failedStep != null && retryingStep != null && failedStep.isAfter(retryingStep)) {
            hasPassedRetryingStep = true
        }
        pendingUnexpectedResponse = authenticationError?.toUnexpectedResponseFailure()
            ?.takeUnless { it.isAtTypedAddress(retryingEndpoint) }
        routeLoginFailure(authenticationError, endpoints, retryingEndpoint, hasVerifiedCustomLoginEntry)
        pendingUnexpectedResponse?.let { showUnexpectedResponse(it) }
        trackLoginFailure(
            step = Step.AUTHENTICATION,
            errorContext = exception.javaClass.simpleName,
            errorType = authenticationError?.errorType?.name,
            errorDescription = exception.message,
            statusCode = authenticationError?.networkStatusCode
        )
    }

    private suspend fun routeLoginFailure(
        authenticationError: CookieNonceAuthenticationException?,
        endpoints: CookieNonceAuthenticationEndpoints,
        retryingEndpoint: EndpointType?,
        hasVerifiedCustomLoginEntry: Boolean
    ) {
        when (authenticationError?.errorType) {
            CUSTOM_LOGIN_URL -> when {
                hasVerifiedCustomLoginEntry -> showNativeAuthenticationError(authenticationError.errorMessage)
                // A redirect the login can't follow, like to another site, can't be fixed by typing an address.
                pendingUnexpectedResponse != null -> Unit
                else -> handleEndpointRecovery(EndpointType.LOGIN, retryingEndpoint == EndpointType.LOGIN)
            }

            CUSTOM_ADMIN_URL -> handleEndpointRecovery(
                EndpointType.ADMIN,
                retryingEndpoint == EndpointType.ADMIN
            )

            INVALID_CREDENTIALS -> authError.value = AuthenticationError(
                errorMessage = authenticationError.errorMessage,
                showWpAdminFallbackOption = true
            )

            BASIC_AUTH_REQUIRED -> showNativeAuthenticationError(authenticationError.errorMessage)
            else -> routeUnknownLoginFailure(
                authenticationError,
                endpoints,
                retryingEndpoint,
                hasVerifiedCustomLoginEntry
            )
        }
    }

    private suspend fun routeUnknownLoginFailure(
        authenticationError: CookieNonceAuthenticationException?,
        endpoints: CookieNonceAuthenticationEndpoints,
        retryingEndpoint: EndpointType?,
        hasVerifiedCustomLoginEntry: Boolean
    ) {
        when {
            authenticationError?.networkErrorType == INVALID_SSL_CERTIFICATE -> {
                showNativeAuthenticationError(authenticationError.errorMessage)
            }

            hasVerifiedCustomLoginEntry -> authError.value = AuthenticationError(
                errorMessage = requireNotNull(authenticationError).errorMessage,
                showWpAdminFallbackOption = authenticationError.errorType == INVALID_RESPONSE
            )

            authenticationError?.errorType == INVALID_RESPONSE && endpoints.loginEntryUrl != null -> {
                showEndpointRecovery(EndpointType.LOGIN, showError = true)
            }

            retryingEndpoint != null || endpoints.loginEntryUrl != null -> showNativeAuthenticationError(
                authenticationError?.errorMessage ?: UiStringRes(R.string.error_generic)
            )

            else -> {
                fetchSiteForTutorial(detectedErrorMessage = authenticationError?.errorMessage)
                analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_INVALID_LOGIN_PAGE_DETECTED)
            }
        }
    }

    private fun CookieNonceAuthenticationException.toUnexpectedResponseFailure(): LoginUnexpectedResponseFailure? {
        val response = unexpectedStoreResponse ?: return null
        val step = step ?: return null
        return LoginUnexpectedResponseFailure.siteCredentials(step, response)
    }

    /**
     * A page other than the login page or the dashboard at the address the merchant typed most likely means a wrong
     * address, so the error the app already shows for that address covers it.
     */
    private fun LoginUnexpectedResponseFailure.isAtTypedAddress(retryingEndpoint: EndpointType?): Boolean =
        response.kind == UnexpectedStoreResponseKind.UNEXPECTED_CONTENT && when (retryingEndpoint) {
            EndpointType.LOGIN -> step == UnexpectedResponseStep.LOGIN_PAGE
            EndpointType.ADMIN -> step == UnexpectedResponseStep.DASHBOARD_VERIFICATION
            null -> false
        }

    private fun showUnexpectedResponse(failure: LoginUnexpectedResponseFailure) {
        pendingUnexpectedResponse = null
        offersBrowserLogin.value = authError.value?.showWpAdminFallbackOption == true ||
            savedStateHandle.contains(TUTORIAL_AFTER_ALERT_KEY)
        authError.value = null
        unexpectedResponse.value = failure
        formUnexpectedResponse.value = failure
        unexpectedResponseTracker.trackErrorShown(failure)
    }

    private fun clearUnexpectedResponseOptions() {
        offersBrowserLogin.value = false
        formUnexpectedResponse.value = null
        if (savedStateHandle.remove<ApplicationPasswordTutorial>(TUTORIAL_AFTER_ALERT_KEY) != null) {
            fetchedSiteId.value = -1
        }
    }

    /**
     * After an unexpected response, the alert comes first and the form offers the browser login instead of opening it.
     */
    private fun showApplicationPasswordTutorial(tutorial: ApplicationPasswordTutorial) {
        val failure = pendingUnexpectedResponse
        if (failure == null) {
            triggerEvent(tutorial.toEvent())
        } else {
            savedStateHandle[TUTORIAL_AFTER_ALERT_KEY] = tutorial
            showUnexpectedResponse(failure)
        }
    }

    private fun showApplicationPasswordRejected(error: WooError) {
        val storeMessage = sanitizeStoreErrorMessage(error.message)
        showNativeAuthenticationError(
            if (storeMessage != null) {
                UiStringRes(
                    R.string.login_application_password_rejected_with_message,
                    listOf(UiStringText(storeMessage))
                )
            } else {
                UiStringRes(R.string.login_application_password_rejected)
            }
        )
    }

    private fun showNativeAuthenticationError(errorMessage: UiString) {
        authError.value = AuthenticationError(
            errorMessage = errorMessage,
            showWpAdminFallbackOption = false
        )
    }

    private suspend fun fetchSiteForTutorial(detectedErrorMessage: UiString? = null): Boolean {
        loadingMessage.value = R.string.login_site_credentials_fetching_site
        val result = wpApiSiteRepository.fetchSiteForBrowserLogin(
            url = siteAddress,
            wasUrlNormalizedToHttps = wasSiteAddressNormalizedToHttps,
        )
        result.fold(
            onSuccess = { site ->
                val canonicalUrl = site.url
                if (!hasReconciledSiteUrl && !canonicalUrl.isNullOrEmpty() && canonicalUrl != siteAddress) {
                    hasReconciledSiteUrl = true
                    siteAddress = canonicalUrl
                    login()
                    return@fold
                }
                if (site.hasWooCommerce) {
                    fetchedSiteId.value = site.id
                    loadingMessage.value = 0
                    val errorMessage = detectedErrorMessage
                        ?.toPresentableString()
                        ?: resourceProvider.getString(R.string.error_generic)
                    showAuthorizationFor(site, errorMessage)
                } else {
                    pendingUnexpectedResponse = null
                    triggerEvent(ShowNonWooErrorScreen(siteAddress))
                }
            },
            onFailure = {
                loadingMessage.value = 0
                tutorialErrorMessage.value = detectedErrorMessage
                handleSiteFetchingError(
                    it,
                    UnexpectedResponseFlow.APP_PASSWORD,
                    UnexpectedResponseStep.APP_PASSWORD_AUTHORIZATION_URL
                )
            }
        )
        return !result.getOrNull()?.applicationPasswordsAuthorizeUrl.isNullOrEmpty()
    }

    private suspend fun showAuthorizationFor(site: SiteModel, errorMessage: String) {
        val applicationPasswordAuthorizationUrl = site.applicationPasswordAuthorizationUrl
        if (applicationPasswordAuthorizationUrl.isNullOrEmpty()) {
            pendingUnexpectedResponse = null
            analyticsTracker.track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_URL_NOT_AVAILABLE,
                properties = mapOf(
                    AnalyticsTracker.KEY_SITE_URL to siteAddress
                )
            )
            triggerEvent(ShowApplicationPasswordsUnavailableScreen(siteAddress, site.isJetpackConnected))
        } else if (!isApprovalPageOfThisStore(site.applicationPasswordsAuthorizeUrl)) {
            onAuthorizationSiteMismatch(AnalyticsTracker.VALUE_STEP_BEFORE_APPROVAL)
            // The snackbar explains why login stopped, so skip the generic alert but keep Contact support on the
            // form for a store whose authorization page is legitimately on another host.
            pendingUnexpectedResponse?.let { failure ->
                pendingUnexpectedResponse = null
                formUnexpectedResponse.value = failure
            }
        } else {
            showApplicationPasswordTutorial(
                ApplicationPasswordTutorial(
                    verifiedLoginUrl = savedStateHandle.get<String>(LOGIN_ENTRY_URL_KEY),
                    applicationPasswordAuthorizationUrl = applicationPasswordAuthorizationUrl,
                    errorMessage = errorMessage
                )
            )
        }
    }

    /**
     * The approval page belongs to this store when it sits within the store's address, or when the WordPress
     * serving it reports the store's address as its home. A lookalike store can't make another store's WordPress
     * report that.
     */
    private suspend fun isApprovalPageOfThisStore(authorizationUrl: String?): Boolean {
        approvalSiteUrl = null
        val candidate = ApplicationPasswordSiteMatcher.approvalSiteUrl(authorizationUrl) ?: return false
        if (ApplicationPasswordSiteMatcher.isWithinSite(siteAddress, authorizationUrl)) return true
        loadingMessage.value = R.string.login_site_credentials_fetching_site
        val candidateHome = wpApiSiteRepository.fetchSiteHomeUrl(candidate)
        loadingMessage.value = 0
        return ApplicationPasswordSiteMatcher.isSameSiteAddress(siteAddress, candidateHome).also { verified ->
            if (verified) approvalSiteUrl = candidate
        }
    }

    private suspend fun fetchSite(): Boolean {
        loadingMessage.value = R.string.logging_in
        val result = wpApiSiteRepository.fetchSite(
            url = siteAddress,
            username = username,
            password = password,
            wasUrlNormalizedToHttps = wasSiteAddressNormalizedToHttps,
        )
        result.fold(
            onSuccess = { site ->
                if (site.hasWooCommerce) {
                    persistAuthenticationEndpoints(site)
                } else {
                    triggerEvent(ShowNonWooErrorScreen(siteAddress))
                }
            },
            onFailure = {
                handleSiteFetchingError(
                    it,
                    UnexpectedResponseFlow.SITE_CREDENTIALS,
                    UnexpectedResponseStep.WOO_PLUGIN_CHECK
                )
            }
        )
        loadingMessage.value = 0
        return result.isSuccess
    }

    private fun handleSiteFetchingError(
        exception: Throwable,
        flow: UnexpectedResponseFlow,
        step: UnexpectedResponseStep
    ) {
        val siteError = (exception as? OnChangedException)?.error as? SiteError

        val unexpectedStoreResponse = siteError?.unexpectedStoreResponse
        // Try again already does what the browser login option does here: it fetches the authorization address again.
        if (unexpectedStoreResponse == null || step != UnexpectedResponseStep.APP_PASSWORD_AUTHORIZATION_URL) {
            this.authError.value = AuthenticationError(
                errorMessage = UiStringRes(R.string.login_site_credentials_fetching_site_failed)
            )
        }
        unexpectedStoreResponse?.let {
            showUnexpectedResponse(LoginUnexpectedResponseFailure(flow, step, it))
        }

        val error = (exception as? OnChangedException)?.error ?: exception
        trackLoginFailure(
            step = Step.AUTHENTICATION,
            errorContext = error.javaClass.simpleName,
            errorType = siteError?.type?.name,
            errorDescription = exception.message
        )
    }

    private suspend fun persistAuthenticationEndpoints(site: SiteModel) {
        val endpoints = currentAuthenticationEndpoints(recovery = null)
        if (endpoints.loginEntryUrl == null && endpoints.adminBaseUrl == null) {
            fetchedSiteId.value = site.id
            fetchUserInfo(site)
        } else {
            wpApiSiteRepository.saveAuthenticationEndpoints(site, endpoints).fold(
                onSuccess = {
                    fetchedSiteId.value = it.id
                    fetchUserInfo(it)
                },
                onFailure = ::handleEndpointPersistenceFailure
            )
        }
    }

    private suspend fun fetchUserInfo(site: SiteModel? = null): Result<Boolean> {
        val resolvedSite = site ?: requireNotNull(wpApiSiteRepository.getSiteByLocalId(fetchedSiteId.value)) {
            "Site credentials login: Site not found in DB after login"
        }
        loadingMessage.value = R.string.logging_in
        val result = checkEligibilityAndCompleteLogin(resolvedSite)
        loadingMessage.value = 0
        return result
    }

    private suspend fun checkEligibilityAndCompleteLogin(site: SiteModel): Result<Boolean> {
        val applicationPasswordException = wpApiSiteRepository.ensureApplicationPassword(site).exceptionOrNull()
        if (applicationPasswordException != null) {
            handleUserInfoFailure(site, applicationPasswordException)
            return Result.failure(applicationPasswordException)
        }

        val result = wpApiSiteRepository.checkIfUserIsEligible(site)
        result.fold(
            onSuccess = { isEligible ->
                if (isEligible) {
                    // Track success only if the user is eligible, for the other cases, the user eligibility screen will
                    // handle the flow
                    loginAnalyticsListener.trackAnalyticsSignIn(false)
                    // This route never reaches the store picker, so the step the picker reports on
                    // every other login has to come from here — the merchant has a store either way.
                    unifiedLoginTracker.track(
                        flow = UnifiedLoginTracker.Flow.LOGIN_STORE_CREDS,
                        step = UnifiedLoginTracker.Step.SUCCESS
                    )
                }
                appPrefs.removeLoginSiteAddress()
                selectedSite.set(site)
                triggerEvent(LoggedIn(selectedSite.getSelectedSiteId()))
            },
            onFailure = { handleUserInfoFailure(site, it) }
        )
        return result
    }

    private fun handleEndpointPersistenceFailure(exception: Throwable) {
        showErrorSnackbar(R.string.login_site_credentials_endpoint_persistence_failed)
        val siteError = (exception as? OnChangedException)?.error as? SiteError
        val error = (exception as? OnChangedException)?.error ?: exception
        trackLoginFailure(
            step = Step.ENDPOINT_PERSISTENCE,
            errorContext = error.javaClass.simpleName,
            errorType = siteError?.type?.name,
            errorDescription = exception.message
        )
    }

    private fun handleUserInfoFailure(site: SiteModel, exception: Throwable) {
        val wooError = (exception as? WooException)?.error
        if (wooError?.isApplicationPasswordRejected == true) {
            wpApiSiteRepository.deleteLocalApplicationPassword(site)
            fetchedSiteId.value = -1
            showApplicationPasswordRejected(wooError)
            trackLoginFailure(
                step = Step.USER_ROLE,
                errorContext = wooError.javaClass.simpleName,
                errorType = wooError.type.name,
                errorDescription = exception.message,
                statusCode = HTTP_UNAUTHORIZED
            )
            return
        }

        val unexpectedResponseFailure = exception.toUserInfoUnexpectedResponseFailure()
        if (unexpectedResponseFailure != null) {
            showUnexpectedResponse(unexpectedResponseFailure)
        } else {
            showErrorSnackbar(R.string.user_role_access_error_fetch_failed)
        }
        val applicationPasswordError = (exception as? ApplicationPasswordGenerationException)?.networkError
        if (applicationPasswordError != null) {
            trackLoginFailure(
                step = Step.APPLICATION_PASSWORD_GENERATION,
                errorContext = applicationPasswordError.javaClass.simpleName,
                errorType = applicationPasswordError.type.name,
                errorDescription = exception.message
            )
        } else {
            trackLoginFailure(
                step = Step.USER_ROLE,
                errorContext = (wooError ?: exception).javaClass.simpleName,
                errorType = wooError?.type?.name,
                errorDescription = exception.message
            )
        }
    }

    /**
     * A failed password creation arrives as an ApplicationPasswordGenerationException, before any user request.
     * A prefixed WooException means the user request hit a rejected saved password and couldn't replace it.
     * When app passwords are disabled, the unavailable screen handles the error instead.
     */
    private fun Throwable.toUserInfoUnexpectedResponseFailure(): LoginUnexpectedResponseFailure? = when {
        this is ApplicationPasswordGenerationException -> networkError.unexpectedStoreResponse?.let {
            userInfoFailure(UnexpectedResponseStep.APP_PASSWORD_GENERATION, it)
        }
        this is WooException && !isPasswordGenerationFailure() -> error.unexpectedStoreResponse?.let {
            userInfoFailure(UnexpectedResponseStep.USER_ROLE_CHECK, it)
        }
        else -> null
    }

    private fun Throwable.isPasswordGenerationFailure() = this is ApplicationPasswordGenerationException ||
        (this as? WooException)?.error?.apiErrorCode.orEmpty()
            .startsWith(ApplicationPasswordsNetwork.APP_PASSWORDS_GENERATION_FAILURE_ERROR_CODE_PREFIX)

    private fun userInfoFailure(step: UnexpectedResponseStep, response: UnexpectedStoreResponse) =
        LoginUnexpectedResponseFailure(flow = credentialsLoginFlow.value, step = step, response = response)

    private fun trackLoginFailure(
        step: Step,
        errorContext: String?,
        errorType: String?,
        errorDescription: String?,
        statusCode: Int? = null
    ) {
        unifiedLoginTracker.trackFailure(errorDescription)

        analyticsTracker.track(
            LOGIN_SITE_CREDENTIALS_LOGIN_FAILED,
            mapOf(
                AnalyticsTracker.KEY_STEP to step.name.lowercase(),
                AnalyticsTracker.KEY_NETWORK_STATUS_CODE to statusCode?.toString().orEmpty(),
                AnalyticsTracker.KEY_URL_WAS_NORMALIZED_TO_HTTPS to wasSiteAddressNormalizedToHttps.toString(),
            ),
            errorContext = errorContext,
            errorType = errorType,
            errorDescription = errorDescription,
        )
    }

    private fun String.removeSchemeAndSuffix() = UrlUtils.removeScheme(UrlUtils.removeXmlrpcSuffix(this))

    private fun currentAuthenticationEndpoints(
        recovery: EndpointRecovery? = null
    ): CookieNonceAuthenticationEndpoints {
        val savedLoginUrl = savedStateHandle.get<String>(LOGIN_ENTRY_URL_KEY)
        val savedAdminUrl = savedStateHandle.get<String>(ADMIN_BASE_URL_KEY)
        return CookieNonceAuthenticationEndpoints(
            siteUrl = siteAddress,
            loginEntryUrl = if (recovery?.type == EndpointType.LOGIN) recovery.url else savedLoginUrl,
            adminBaseUrl = if (recovery?.type == EndpointType.ADMIN) recovery.url else savedAdminUrl,
            adminBaseVerification = if (recovery?.type == EndpointType.ADMIN) {
                AdminBaseVerification.AUTHENTICATED_DASHBOARD
            } else {
                AdminBaseVerification.NONE
            }
        )
    }

    private fun promoteValidatedEndpoints(endpoints: CookieNonceAuthenticationEndpoints) {
        val validation = endpoints.withSiteSchemeFrom(
            endpoints.loginEntryUrl ?: endpoints.adminBaseUrl
        ).validate() as? ValidationResult.Valid ?: return
        val validatedEndpoints = endpoints.withValidatedUrls(validation)
        EndpointType.entries.forEach { type ->
            promoteEndpoint(type, validatedEndpoints)
        }
    }

    private fun promoteValidatedEndpoint(
        type: EndpointType,
        endpoints: CookieNonceAuthenticationEndpoints
    ) {
        val validation = endpoints.withSiteSchemeFrom(type.urlFrom(endpoints)).validate()
            as? ValidationResult.Valid ?: return
        promoteEndpoint(type, endpoints.withValidatedUrls(validation))
    }

    private fun promoteEndpoint(type: EndpointType, endpoints: CookieNonceAuthenticationEndpoints) {
        when (type) {
            EndpointType.LOGIN -> endpoints.loginEntryUrl?.let { savedStateHandle[LOGIN_ENTRY_URL_KEY] = it }
            EndpointType.ADMIN -> endpoints.adminBaseUrl?.let { savedStateHandle[ADMIN_BASE_URL_KEY] = it }
        }
    }

    private fun showEndpointRecovery(type: EndpointType, showError: Boolean) {
        val endpoints = currentAuthenticationEndpoints(recovery = null)
        val defaults = endpoints.withSiteSchemeFrom(
            type.urlFrom(endpoints) ?: endpoints.loginEntryUrl ?: endpoints.adminBaseUrl
        ).validate() as? ValidationResult.Valid
        val url = endpointRecovery.value?.takeIf { it.type == type }?.url ?: when (type) {
            EndpointType.LOGIN -> endpoints.loginEntryUrl ?: defaults?.loginEntryUrl?.toString().orEmpty()
            EndpointType.ADMIN -> endpoints.adminBaseUrl ?: defaults?.adminBaseUrl?.toString().orEmpty()
        }
        endpointRecovery.value = EndpointRecovery(
            type = type,
            url = url,
            errorMessage = UiStringRes(type.missingUrlError).takeIf { showError }
        )
    }

    private suspend fun handleEndpointRecovery(type: EndpointType, isRetry: Boolean) {
        if (!isRetry && !hasReconciledSiteUrl) {
            val canonicalUrl = wpApiSiteRepository.fetchSite(
                url = siteAddress,
                wasUrlNormalizedToHttps = wasSiteAddressNormalizedToHttps,
            ).getOrNull()?.url
            val reconciledSiteAddress = canonicalUrl?.toSafeReconciledSiteAddress()
            if (reconciledSiteAddress != null) {
                hasReconciledSiteUrl = true
                siteAddress = reconciledSiteAddress
                login()
                return
            }
        }
        showEndpointRecovery(type, isRetry)
    }

    private fun String.toSafeReconciledSiteAddress(): String? {
        if (isEmpty() || this == siteAddress) return null
        val currentEndpoints = CookieNonceAuthenticationEndpoints(siteAddress)
            .withSiteSchemeFrom(this)
            .validate() as? ValidationResult.Valid ?: return null
        val candidateEndpoints = CookieNonceAuthenticationEndpoints(this).validate()
            as? ValidationResult.Valid ?: return null
        return takeIf { currentEndpoints.allows(candidateEndpoints.siteUrl) }
    }

    private fun CookieNonceAuthenticationEndpoints.withSiteSchemeFrom(
        endpointUrl: String?
    ): CookieNonceAuthenticationEndpoints {
        if (siteUrl.toHttpUrlOrNull() != null) return this
        val scheme = endpointUrl?.toHttpUrlOrNull()?.scheme ?: "https"
        val schemeLessSiteUrl = siteUrl.substringAfter("://").trimStart('/')
        return copy(
            siteUrl = "$scheme://$schemeLessSiteUrl"
        )
    }

    private fun CookieNonceAuthenticationEndpoints.withValidatedUrls(
        validation: ValidationResult.Valid
    ) = copy(
        siteUrl = validation.siteUrl.toString(),
        loginEntryUrl = loginEntryUrl?.let { validation.loginEntryUrl.toString() },
        adminBaseUrl = adminBaseUrl?.let { validation.adminBaseUrl.toString() }
    )

    private fun CookieNonceAuthenticationEndpoints.ValidationError.toUiString() = UiStringRes(
        if (this == INVALID_URL) {
            R.string.login_site_credentials_endpoint_invalid_url_error
        } else {
            R.string.login_site_credentials_endpoint_same_site_error
        }
    )

    @Suppress("SpreadOperator")
    private fun UiString.toPresentableString(): String = when (this) {
        is UiStringRes -> resourceProvider.getString(
            stringRes,
            *params.map { it.toPresentableString() }.toTypedArray()
        )
        is UiStringText -> text
    }

    data class ViewState(
        val siteUrl: String,
        val username: String = "",
        val password: String = "",
        @StringRes val loadingMessage: Int? = null,
        val authenticationError: AuthenticationError? = null,
        val endpointRecovery: EndpointRecovery? = null,
        val unexpectedResponse: LoginUnexpectedResponseFailure? = null,
        val offersBrowserLogin: Boolean = false,
        val formUnexpectedResponse: LoginUnexpectedResponseFailure? = null
    ) {
        val isValid = username.isNotBlank() && password.isNotBlank()
    }

    @Parcelize
    data class AuthenticationError(
        val errorMessage: UiString,
        val showWpAdminFallbackOption: Boolean = true
    ) : Parcelable

    enum class EndpointType(
        @StringRes val missingUrlError: Int,
        val validationEndpoint: ValidationEndpoint
    ) {
        LOGIN(R.string.login_site_credentials_login_url_not_found_error, ValidationEndpoint.LOGIN),
        ADMIN(R.string.login_site_credentials_admin_url_not_found_error, ValidationEndpoint.ADMIN);

        fun urlFrom(endpoints: CookieNonceAuthenticationEndpoints) = when (this) {
            LOGIN -> endpoints.loginEntryUrl
            ADMIN -> endpoints.adminBaseUrl
        }
    }

    @Parcelize
    data class ApplicationPasswordTutorial(
        val verifiedLoginUrl: String?,
        val applicationPasswordAuthorizationUrl: String,
        val errorMessage: String
    ) : Parcelable {
        fun toEvent() = ShowApplicationPasswordTutorialScreen(
            verifiedLoginUrl = verifiedLoginUrl,
            applicationPasswordAuthorizationUrl = applicationPasswordAuthorizationUrl,
            errorMessage = errorMessage
        )
    }

    @Parcelize
    data class EndpointRecovery(
        val type: EndpointType,
        val url: String,
        val errorMessage: UiString? = null
    ) : Parcelable

    @VisibleForTesting
    enum class Step {
        AUTHENTICATION, APPLICATION_PASSWORD_GENERATION, ENDPOINT_PERSISTENCE, USER_ROLE
    }

    data class LoggedIn(val localSiteId: Int) : MultiLiveEvent.Event()
    data class ShowResetPasswordScreen(val siteAddress: String) : MultiLiveEvent.Event()
    data class ShowNonWooErrorScreen(val siteAddress: String) : MultiLiveEvent.Event()
    data class ShowApplicationPasswordsUnavailableScreen(
        val siteAddress: String,
        val isJetpackConnected: Boolean
    ) : MultiLiveEvent.Event()

    data class ShowHelpScreen(
        val siteAddress: String,
        val username: String?
    ) : MultiLiveEvent.Event()

    data class ShowApplicationPasswordTutorialScreen(
        val verifiedLoginUrl: String?,
        val applicationPasswordAuthorizationUrl: String,
        val errorMessage: String
    ) : MultiLiveEvent.Event()
}
