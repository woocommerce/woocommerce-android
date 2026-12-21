package com.woocommerce.android.ui.login

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.JetpackConnectionStatus
import com.woocommerce.android.model.JetpackSiteRegistrationStatus
import com.woocommerce.android.model.JetpackStatus
import com.woocommerce.android.model.RequestResult
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.jetpack.FetchJetpackStatus
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.util.WooLog.T.LOGIN
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wordpress.android.login.LoginAnalyticsListener
import javax.inject.Inject

@HiltViewModel
class MagicLinkInterceptViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val magicLinkInterceptRepository: MagicLinkInterceptRepository,
    private val appPrefsWrapper: AppPrefsWrapper,
    private val selectedSite: SelectedSite,
    private val fetchJetpackStatus: FetchJetpackStatus,
    private val loginAnalyticsListener: LoginAnalyticsListener,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
) : ScopedViewModel(savedState) {
    private val _viewState = MutableStateFlow<ViewState>(ViewState.Loading(isCancellable = true))
    val viewState: StateFlow<ViewState> = _viewState.asStateFlow()

    var isLinkAdmitted = false
        private set

    private var authToken: String? = null
    private var flow: MagicLinkFlow? = null
    private var hasHandledMagicLink = false

    fun handleMagicLink(authToken: String, flow: MagicLinkFlow?, wasLinkAdmittedBeforeRestart: Boolean) {
        if (hasHandledMagicLink) return
        hasHandledMagicLink = true
        this.authToken = authToken
        this.flow = flow

        if (wasLinkAdmittedBeforeRestart && magicLinkInterceptRepository.isStoredWpComToken(authToken)) {
            isLinkAdmitted = true
            _viewState.value = ViewState.Retry(isTokenStored = true)
            return
        }

        performPreFlightLookup()
    }

    fun onApproveLoginClick() {
        if (_viewState.value !is ViewState.ConfirmAccount) return
        admitLoggedOutAndStoreToken(requireNotNull(authToken), clearPendingLoginRequest = false)
    }

    fun onCancelClick() {
        val state = _viewState.value
        if (state == ViewState.Loading(isCancellable = false)) return
        if (state == ViewState.Retry(isTokenStored = true) && isJetpackSetupFlow()) {
            magicLinkInterceptRepository.clearWpComToken()
        }
        triggerEvent(CancelMagicLink)
    }

    fun onRetryClick() {
        val state = _viewState.value as? ViewState.Retry ?: return
        analyticsTrackerWrapper.track(AnalyticsEvent.LOGIN_MAGIC_LINK_INTERCEPT_RETRY_TAPPED)
        if (state.isTokenStored) {
            retryPostStoreFetch()
        } else {
            performPreFlightLookup()
        }
    }

    private fun performPreFlightLookup() {
        val token = requireNotNull(authToken)
        val isSiteCredentialsSession = selectedSite.connectionType == SiteConnectionType.ApplicationPasswords
        val isJetpackSetupLink = isSiteCredentialsSession && flow == MagicLinkFlow.JetpackConnection
        when {
            isJetpackSetupLink && !isJetpackSetupRequestValid() -> ignoreMagicLink(R.string.magic_link_ignored_expired)
            isJetpackSetupLink -> runPreFlightLookup(token, isJetpackSetupLink = true)
            isSiteCredentialsSession || magicLinkInterceptRepository.hasWpComToken() ->
                ignoreMagicLink(R.string.magic_link_ignored_logged_in)
            else -> runPreFlightLookup(token, isJetpackSetupLink = false)
        }
    }

    private fun runPreFlightLookup(token: String, isJetpackSetupLink: Boolean) {
        launch {
            _viewState.value = ViewState.Loading(isCancellable = true)
            val result = magicLinkInterceptRepository.fetchPreFlightAccountInfo(token)
            if (!isJetpackSetupLink && isLoggedInSession()) {
                ignoreMagicLink(R.string.magic_link_ignored_logged_in)
                return@launch
            }
            when (result) {
                is MagicLinkAccountLookupResult.Success -> if (isJetpackSetupLink) {
                    handleJetpackSetupAccount(token, result.account)
                } else {
                    handleLoggedOutAccount(token, result.account)
                }

                MagicLinkAccountLookupResult.InvalidToken -> if (isJetpackSetupLink) {
                    ignoreMagicLink(R.string.magic_link_ignored_expired)
                } else {
                    triggerEvent(OpenLogin(R.string.magic_link_ignored_expired))
                }

                MagicLinkAccountLookupResult.TransientError -> _viewState.value = ViewState.Retry(isTokenStored = false)
            }
        }
    }

    private fun handleJetpackSetupAccount(token: String, account: MagicLinkAccountInfo) {
        // The pre-flight lookup is asynchronous, so the session and the request window may have changed meanwhile.
        if (selectedSite.connectionType != SiteConnectionType.ApplicationPasswords) {
            ignoreMagicLink(R.string.magic_link_ignored_logged_in)
            return
        }
        if (!isJetpackSetupRequestValid()) {
            ignoreMagicLink(R.string.magic_link_ignored_expired)
            return
        }
        if (account.matchesIdentifier(appPrefsWrapper.jetpackSetupMagicLinkRequestedAccount)) {
            appPrefsWrapper.clearJetpackSetupMagicLinkRequest()
            admitAndStoreToken(token)
        } else {
            ignoreMagicLink(R.string.magic_link_ignored_wrong_account)
        }
    }

    private fun handleLoggedOutAccount(token: String, account: MagicLinkAccountInfo) {
        val requestedAccount = appPrefsWrapper.loginMagicLinkRequestedAccount
        if (isLoginMagicLinkRequestValid() && account.matchesIdentifier(requestedAccount)) {
            admitLoggedOutAndStoreToken(token, clearPendingLoginRequest = true)
        } else {
            analyticsTrackerWrapper.track(AnalyticsEvent.LOGIN_MAGIC_LINK_ACCOUNT_CONFIRMATION_SHOWN)
            _viewState.value = ViewState.ConfirmAccount(account)
        }
    }

    private fun admitLoggedOutAndStoreToken(token: String, clearPendingLoginRequest: Boolean) {
        if (isLoggedInSession()) {
            ignoreMagicLink(R.string.magic_link_ignored_logged_in)
            return
        }
        if (clearPendingLoginRequest) appPrefsWrapper.clearLoginMagicLinkRequest()
        admitAndStoreToken(token)
    }

    private fun isLoggedInSession(): Boolean =
        magicLinkInterceptRepository.hasWpComToken() ||
            selectedSite.connectionType == SiteConnectionType.ApplicationPasswords

    private fun admitAndStoreToken(token: String) {
        isLinkAdmitted = true
        launch {
            _viewState.value = ViewState.Loading(isCancellable = false)
            handleRequestResult(magicLinkInterceptRepository.updateMagicLinkAuthToken(token))
        }
    }

    private fun retryPostStoreFetch() {
        launch {
            _viewState.value = ViewState.Loading(isCancellable = false)
            handleRequestResult(magicLinkInterceptRepository.fetchAccountInfo())
        }
    }

    private fun handleRequestResult(requestResult: RequestResult) {
        when (requestResult) {
            RequestResult.SUCCESS -> {
                loginAnalyticsListener.trackAnalyticsSignIn(true)
                if (isJetpackSetupFlow()) {
                    handleJetpackConnectionFlow()
                } else {
                    triggerEvent(OpenSitePicker)
                }
            }

            // Errors can occur if the auth token was not updated to the FluxC cache
            // or if the user is not logged in
            RequestResult.ERROR -> if (isJetpackSetupFlow()) {
                magicLinkInterceptRepository.clearWpComToken()
                ignoreMagicLink(R.string.magic_link_update_error)
            } else {
                triggerEvent(OpenLogin(R.string.magic_link_update_error))
            }

            // The token is stored but account or site info could not be fetched, so offer a retry
            RequestResult.RETRY,
            RequestResult.NO_ACTION_NEEDED,
            RequestResult.API_ERROR -> _viewState.value = ViewState.Retry(isTokenStored = true)
        }
    }

    private fun handleJetpackConnectionFlow() {
        launch {
            _viewState.value = ViewState.Loading(isCancellable = false)
            fetchJetpackStatus(selectedSite.get(), useApplicationPasswords = true).fold(
                onSuccess = { result ->
                    val jetpackStatus = when (result) {
                        is FetchJetpackStatus.JetpackStatusFetchResponse.Success -> result.status

                        FetchJetpackStatus.JetpackStatusFetchResponse.ConnectionForbidden -> {
                            // Shouldn't happen unless the user changed their account's role after starting the setup.
                            // If this occurs, we'll just use a default value, and then the next screens
                            // will show an error message.
                            JetpackStatus(
                                isJetpackInstalled = false,
                                jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                                    siteRegistrationStatus = JetpackSiteRegistrationStatus.NOT_REGISTERED,
                                    blogId = null
                                )
                            )
                        }
                    }
                    triggerEvent(ContinueJetpackActivation(jetpackStatus, selectedSite.get().url))
                },
                onFailure = {
                    _viewState.value = ViewState.Retry(isTokenStored = true)
                }
            )
        }
    }

    private fun isJetpackSetupFlow(): Boolean =
        flow == MagicLinkFlow.JetpackConnection &&
            selectedSite.connectionType == SiteConnectionType.ApplicationPasswords

    private fun isJetpackSetupRequestValid() =
        isWithinValidityWindow(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt) &&
            appPrefsWrapper.jetpackSetupMagicLinkRequestedAccount.isNotBlank()

    private fun isLoginMagicLinkRequestValid() =
        isWithinValidityWindow(appPrefsWrapper.loginMagicLinkRequestedAt) &&
            appPrefsWrapper.loginMagicLinkRequestedAccount.isNotBlank()

    private fun isWithinValidityWindow(requestedAt: Long) =
        System.currentTimeMillis() - requestedAt in 0..MAGIC_LINK_REQUEST_VALIDITY_MS

    private fun MagicLinkAccountInfo.matchesIdentifier(identifier: String): Boolean {
        val expected = identifier.trim()
        return expected.isNotBlank() &&
            (email.isNotBlank() && email.equals(expected, ignoreCase = true) ||
                userName.isNotBlank() && userName.equals(expected, ignoreCase = true))
    }

    private fun ignoreMagicLink(@StringRes message: Int) {
        WooLog.w(LOGIN, "Magic link ignored")
        triggerEvent(IgnoreMagicLink(message))
    }

    override fun onCleared() {
        super.onCleared()
        magicLinkInterceptRepository.onCleanup()
    }

    sealed interface ViewState {
        data class Loading(val isCancellable: Boolean) : ViewState
        data class ConfirmAccount(val account: MagicLinkAccountInfo) : ViewState
        data class Retry(val isTokenStored: Boolean) : ViewState
    }

    object OpenSitePicker : MultiLiveEvent.Event()
    data class OpenLogin(@StringRes val message: Int? = null) : MultiLiveEvent.Event()
    object CancelMagicLink : MultiLiveEvent.Event()
    data class IgnoreMagicLink(@StringRes val message: Int) : MultiLiveEvent.Event()
    data class ContinueJetpackActivation(
        val jetpackStatus: JetpackStatus,
        val siteUrl: String
    ) : MultiLiveEvent.Event()

    companion object {
        private const val MAGIC_LINK_REQUEST_VALIDITY_MS = 15 * 60 * 1000L
    }
}
