package com.woocommerce.android.ui.login.sitecredentials.applicationpassword

import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.ui.common.webview.ClearWebViewData
import com.woocommerce.android.ui.login.sitecredentials.ApplicationPasswordSiteMatcher
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ExitWithResult
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.wordpress.android.fluxc.network.UserAgent
import javax.inject.Inject

@HiltViewModel
class ApplicationPasswordTutorialViewModel @Inject constructor(
    private val analyticsTracker: AnalyticsTrackerWrapper,
    val userAgent: UserAgent,
    private val clearWebViewData: ClearWebViewData,
    savedState: SavedStateHandle
) : ScopedViewModel(savedState) {
    private val _viewState = savedState.getStateFlow(
        scope = viewModelScope,
        initialValue = ViewState()
    )
    val viewState = _viewState.asLiveData()

    // Kept out of ViewState, which survives process death and would leave the button loading forever.
    private val _isStartingAuthorization = MutableStateFlow(false)
    val isStartingAuthorization = _isStartingAuthorization.asLiveData()

    fun onContinueClicked() {
        if (_isStartingAuthorization.value) return
        analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_APP_PASSWORD_EXPLANATION_CONTINUE_BUTTON_TAPPED)
        _isStartingAuthorization.value = true
        launch {
            clearWebViewData()
            _viewState.update { it.copy(authorizationStarted = true) }
            _isStartingAuthorization.value = false
        }
    }

    fun onContactSupportClicked() {
        analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_APP_PASSWORD_EXPLANATION_CONTACT_SUPPORT_TAPPED)
        triggerEvent(OnContactSupport)
    }

    fun onWebPageLoaded(url: String) {
        analyticsTracker.track(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_WEB_VIEW_SHOWN)
        if (url.startsWith(REDIRECTION_URL)) {
            triggerEvent(ExitWithResult(url))
            return
        }
        if (isForeignApprovalPage(url)) {
            triggerEvent(ExitWithResult(FOREIGN_HOST_RESULT))
            return
        }

        recoverAuthorizationIfNeeded(url)
    }

    fun onWebNavigationRequested(url: String): Boolean {
        if (isForeignApprovalPage(url)) {
            triggerEvent(ExitWithResult(FOREIGN_HOST_RESULT))
            return true
        }
        return recoverAuthorizationIfNeeded(url)
    }

    // Logins may pass through other hosts (SSO, hosted 2FA). Only the approval page itself, which creates the
    // password and hands it to the redirect, has to stay within the WordPress the app already checked.
    private fun isForeignApprovalPage(url: String): Boolean {
        if (!ApplicationPasswordSiteMatcher.isApprovalPage(url)) return false
        val approvalSite = ApplicationPasswordSiteMatcher.approvalSiteUrl(
            _viewState.value.applicationPasswordAuthorizationUrl
        )
        return !ApplicationPasswordSiteMatcher.isWithinSite(approvalSite, url)
    }

    fun onNavigationButtonClicked() {
        if (_viewState.value.authorizationStarted) {
            analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_APP_PASSWORD_LOGIN_EXIT_CONFIRMATION)
            triggerEvent(ShowExitConfirmationDialog)
        } else {
            analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_APP_PASSWORD_LOGIN_DISMISSED)
            triggerEvent(ExitWithResult(""))
        }
    }

    fun onExitConfirmed() {
        analyticsTracker.track(AnalyticsEvent.LOGIN_SITE_CREDENTIALS_APP_PASSWORD_LOGIN_DISMISSED)
        triggerEvent(ExitWithResult(""))
    }

    fun onWebViewDataAvailable(
        verifiedLoginUrl: String?,
        applicationPasswordAuthorizationUrl: String,
        errorMessage: String?
    ) {
        _viewState.update { state ->
            if (state.webViewUrl != null) {
                state
            } else {
                state.copy(
                    webViewUrl = buildWebViewUrl(
                        verifiedLoginUrl = verifiedLoginUrl,
                        applicationPasswordAuthorizationUrl = applicationPasswordAuthorizationUrl
                    ),
                    applicationPasswordAuthorizationUrl = applicationPasswordAuthorizationUrl,
                    errorMessage = errorMessage
                )
            }
        }
    }

    private fun buildWebViewUrl(
        verifiedLoginUrl: String?,
        applicationPasswordAuthorizationUrl: String
    ): String {
        val loginUrl = verifiedLoginUrl?.toHttpUrlOrNull() ?: return applicationPasswordAuthorizationUrl
        return loginUrl.newBuilder()
            .setQueryParameter("redirect_to", applicationPasswordAuthorizationUrl)
            .build()
            .toString()
    }

    private fun ViewState.shouldRecoverAuthorization(loadedUrl: String): Boolean {
        val authorizationPageUrl = applicationPasswordAuthorizationUrl?.toHttpUrlOrNull()
        val startUrl = webViewUrl?.toHttpUrlOrNull()
        val currentUrl = loadedUrl.toHttpUrlOrNull()
        return !authorizationRecoveryAttempted &&
            webViewUrl != applicationPasswordAuthorizationUrl &&
            authorizationPageUrl != null &&
            startUrl != null &&
            currentUrl != null &&
            currentUrl.isAuthorizationRecoveryLanding(authorizationPageUrl, startUrl)
    }

    private fun HttpUrl.isAuthorizationRecoveryLanding(
        authorizationPageUrl: HttpUrl,
        startUrl: HttpUrl
    ) = hasSameOrigin(authorizationPageUrl) &&
        isWithinAdminDirectory(authorizationPageUrl) &&
        encodedPath != authorizationPageUrl.encodedPath &&
        encodedPath != startUrl.encodedPath

    private fun HttpUrl.hasSameOrigin(other: HttpUrl) =
        scheme == other.scheme && host == other.host && port == other.port

    private fun HttpUrl.isWithinAdminDirectory(authorizationPageUrl: HttpUrl): Boolean {
        val adminDirectorySegments = authorizationPageUrl.encodedPathSegments.dropLast(1)
        return adminDirectorySegments.isNotEmpty() &&
            encodedPathSegments.size >= adminDirectorySegments.size &&
            encodedPathSegments.take(adminDirectorySegments.size) == adminDirectorySegments
    }

    private fun recoverAuthorizationIfNeeded(url: String): Boolean {
        if (!_viewState.value.shouldRecoverAuthorization(url)) return false

        _viewState.update {
            it.copy(
                webViewUrl = it.applicationPasswordAuthorizationUrl,
                authorizationRecoveryAttempted = true
            )
        }
        return true
    }

    object OnContactSupport : Event()
    object ShowExitConfirmationDialog : Event()

    @Parcelize
    data class ViewState(
        val authorizationStarted: Boolean = false,
        val webViewUrl: String? = null,
        val applicationPasswordAuthorizationUrl: String? = null,
        val authorizationRecoveryAttempted: Boolean = false,
        val errorMessage: String? = null,
    ) : Parcelable

    companion object {
        private const val REDIRECTION_URL = "woocommerce://login"
        const val FOREIGN_HOST_RESULT = "woomob-4508:foreign-host"
    }
}
