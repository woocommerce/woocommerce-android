package com.woocommerce.android.ui.login.sitecredentials

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.OnChangedException
import com.woocommerce.android.WooException
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.applicationpasswords.ApplicationPasswordGenerationException
import com.woocommerce.android.applicationpasswords.ApplicationPasswordsNotifier
import com.woocommerce.android.model.UiString
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.WPApiSiteRepository
import com.woocommerce.android.ui.login.WPApiSiteRepository.CookieNonceAuthenticationException
import com.woocommerce.android.ui.login.sitecredentials.LoginSiteCredentialsViewModel.EndpointType
import com.woocommerce.android.ui.login.sitecredentials.LoginSiteCredentialsViewModel.LoggedIn
import com.woocommerce.android.ui.login.sitecredentials.LoginSiteCredentialsViewModel.ShowApplicationPasswordsUnavailableScreen
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseFailure
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseSupport
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseTracker
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseTracker.Action
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.util.getOrAwaitValue
import com.woocommerce.android.util.observeForTesting
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowSnackbar
import com.woocommerce.android.viewmodel.ResourceProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.UnexpectedStoreResponse
import org.wordpress.android.fluxc.network.UnexpectedStoreResponseKind
import org.wordpress.android.fluxc.network.rest.wpapi.CookieNonceAuthenticationEndpoints
import org.wordpress.android.fluxc.network.rest.wpapi.Nonce
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsConfiguration
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.store.SiteStore.SiteError
import org.wordpress.android.fluxc.store.SiteStore.SiteErrorType
import org.wordpress.android.fluxc.utils.HttpsUrlNormalizer
import org.wordpress.android.login.LoginAnalyticsListener
import java.security.GeneralSecurityException

private typealias ShowApplicationPasswordTutorialScreen =
    LoginSiteCredentialsViewModel.ShowApplicationPasswordTutorialScreen

@OptIn(ExperimentalCoroutinesApi::class)
class LoginSiteCredentialsViewModelTest : BaseUnitTest() {
    private val site = SiteModel().apply {
        id = SITE_ID
        url = SITE_URL
        hasWooCommerce = true
        applicationPasswordsAuthorizeUrl = "$SITE_URL/wp-admin/authorize-application.php"
    }
    private val persistedSite = SiteModel().apply {
        id = SITE_ID
        url = SITE_URL
        hasWooCommerce = true
    }
    private val repository: WPApiSiteRepository = mock {
        on { login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS) } doReturn Result.success(Unit)
        on { fetchSite(SITE_URL, USERNAME, PASSWORD) } doReturn Result.success(site)
        on { fetchSite(SITE_URL) } doReturn Result.success(site)
        on { fetchSiteForBrowserLogin(SITE_URL) } doReturn Result.success(site)
        on { getSiteByLocalId(SITE_ID) } doReturn site
        on { ensureApplicationPassword(site) } doReturn Result.success(Unit)
        on { ensureApplicationPassword(persistedSite) } doReturn Result.success(Unit)
        on { checkIfUserIsEligible(site) } doReturn Result.success(true)
        on { checkIfUserIsEligible(persistedSite) } doReturn Result.success(true)
        on { saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS) } doReturn Result.success(persistedSite)
    }
    private val selectedSite: SelectedSite = mock()
    private val notifier: ApplicationPasswordsNotifier = mock {
        on { featureUnavailableEvents } doReturn MutableSharedFlow<WPAPINetworkError>()
    }
    private val analytics: AnalyticsTrackerWrapper = mock()
    private val loginAnalytics: LoginAnalyticsListener = mock()
    private val unifiedLoginTracker: UnifiedLoginTracker = mock()
    private val appPrefs: AppPrefsWrapper = mock()
    private val resourceProvider: ResourceProvider = mock {
        on { getString(R.string.error_generic) } doReturn "error"
        on { getString(R.string.login_unexpected_response_title) } doReturn "Unable to log in"
    }
    private val unexpectedResponseTracker: LoginUnexpectedResponseTracker = mock()
    private val unexpectedResponseSupport: LoginUnexpectedResponseSupport = mock()
    private lateinit var savedState: SavedStateHandle
    private lateinit var viewModel: LoginSiteCredentialsViewModel


    @Test
    fun `given an eligible user, when the store credentials login completes, then success is reported`() =
        testBlocking {
            // GIVEN a login that reaches the merchant's store without the picker
            setup()

            // WHEN
            viewModel.viewState.observeForTesting { enterCredentialsAndContinue() }

            // THEN the step the picker reports on every other route comes from here instead
            verify(unifiedLoginTracker, times(1)).track(
                flow = eq(UnifiedLoginTracker.Flow.LOGIN_STORE_CREDS),
                step = eq(UnifiedLoginTracker.Step.SUCCESS),
                properties = any()
            )
        }

    @Test
    fun `given an ineligible user, when the store credentials login completes, then success is not reported`() =
        testBlocking {
            // GIVEN a user whose role cannot manage the store, handled by the eligibility screen
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.success(false))
            setup()

            // WHEN
            viewModel.viewState.observeForTesting { enterCredentialsAndContinue() }

            // THEN they have not finished logging in to anything
            verify(unifiedLoginTracker, never()).track(
                flow = anyOrNull(),
                step = eq(UnifiedLoginTracker.Step.SUCCESS),
                properties = any()
            )
        }

    @Test
    fun `given application password creation fails, when checking eligibility, then track failure without user check`() =
        testBlocking {
            val networkError = WPAPINetworkError(BaseNetworkError(GenericErrorType.SERVER_ERROR, "generation failed"))
            val exception = ApplicationPasswordGenerationException(networkError)
            whenever(repository.ensureApplicationPassword(site)).thenReturn(Result.failure(exception))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            verify(repository).ensureApplicationPassword(site)
            verify(repository, never()).checkIfUserIsEligible(site)
            verify(analytics).track(
                stat = AnalyticsEvent.LOGIN_SITE_CREDENTIALS_LOGIN_FAILED,
                properties = mapOf(
                    AnalyticsTracker.KEY_STEP to "application_password_generation",
                    AnalyticsTracker.KEY_NETWORK_STATUS_CODE to "",
                    AnalyticsTracker.KEY_URL_WAS_NORMALIZED_TO_HTTPS to "false"
                ),
                errorContext = WPAPINetworkError::class.java.simpleName,
                errorType = GenericErrorType.SERVER_ERROR.name,
                errorDescription = exception.message
            )
        }

    @Test
    fun `given default native authentication succeeds, when submitting, then keep the existing login flow`() =
        testBlocking {
            setup()

            viewModel.viewState.observeForTesting { enterCredentialsAndContinue() }

            verify(repository).checkIfUserIsEligible(site)
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
            verify(selectedSite).set(site)
            assertThat(viewModel.event.value).isEqualTo(LoggedIn(0))
        }

    @Test
    fun `given default login, when credentials are invalid, then keep the browser fallback`() = testBlocking {
        val invalidCredentials = cookieNonceError(Nonce.CookieNonceErrorType.INVALID_CREDENTIALS)
        whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
            .thenReturn(Result.failure(invalidCredentials))
        setup()

        // WHEN
        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            advanceUntilIdle()
        }

        // THEN
        val state = viewModel.viewState.value
        assertThat(state?.endpointRecovery).isNull()
        assertThat(state?.authenticationError?.errorMessage).isEqualTo(invalidCredentials.errorMessage)
        assertThat(state?.authenticationError?.showWpAdminFallbackOption).isTrue()
    }

    @Test
    fun `given scheme-less site, when recovering with HTTPS login URL, then validate matching origin`() =
        testBlocking {
            val loginUrl = "https://$SCHEMELESS_SITE/private-login"
            val expectedEndpoints = CookieNonceAuthenticationEndpoints(
                siteUrl = "$SITE_URL/",
                loginEntryUrl = loginUrl
            )
            val invalidCredentials = cookieNonceError(
                Nonce.CookieNonceErrorType.INVALID_CREDENTIALS,
                loginEntryVerified = true
            )
            whenever(repository.login(eq(SITE_URL), eq(USERNAME), eq(PASSWORD), any()))
                .thenReturn(Result.failure(invalidCredentials))
            setup(recoveryState(EndpointType.LOGIN, loginUrl, SCHEMELESS_SITE))

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.endpointRecovery).isNull()
            assertThat(viewModel.viewState.value?.authenticationError?.errorMessage)
                .isEqualTo(invalidCredentials.errorMessage)
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, expectedEndpoints)
        }

    @Test
    fun `given scheme-less site, when recovery is first shown, then prefill a safe https URL`() = testBlocking {
        val schemeLessSite = SiteModel().apply {
            id = SITE_ID
            url = SCHEMELESS_SITE
            hasWooCommerce = true
        }
        whenever(repository.login(eq(SITE_URL), eq(USERNAME), eq(PASSWORD), any()))
            .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
        whenever(repository.fetchSite(SITE_URL)).thenReturn(Result.success(schemeLessSite))
        setup(siteAddress = SCHEMELESS_SITE)

        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            advanceUntilIdle()
        }

        assertThat(viewModel.viewState.value?.endpointRecovery).isEqualTo(
            LoginSiteCredentialsViewModel.EndpointRecovery(
                EndpointType.LOGIN,
                "https://$SCHEMELESS_SITE/wp-login.php"
            )
        )
        verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
    }

    @Test
    fun `given invalid edited recovery URL, when continuing, then show only its inline validation error`() =
        testBlocking {
            listOf(
                "" to R.string.login_site_credentials_endpoint_invalid_url_error,
                "not a URL" to R.string.login_site_credentials_endpoint_invalid_url_error,
                "ftp://$SCHEMELESS_SITE/private-login" to R.string.login_site_credentials_endpoint_invalid_url_error,
                "https://other.example/private-login" to
                    R.string.login_site_credentials_endpoint_same_site_error,
                "other.example/private-login" to
                    R.string.login_site_credentials_endpoint_same_site_error
            ).forEach { (url, errorRes) ->
                // GIVEN
                setup(recoveryState(EndpointType.LOGIN, url))

                // WHEN
                viewModel.viewState.observeForTesting {
                    viewModel.onContinueClick()
                    advanceUntilIdle()
                }

                // THEN
                val state = viewModel.viewState.value
                assertThat(state?.endpointRecovery?.url).isEqualTo(url)
                assertThat(state?.endpointRecovery?.errorMessage).isEqualTo(UiStringRes(errorRes))
                assertThat(state?.authenticationError).isNull()
            }
            verify(repository, never()).login(any(), any(), any(), any())
        }

    @Test
    fun `given a scheme-less or http recovery address, when continuing, then normalize to https and log in`() =
        testBlocking {
            listOf(
                "$SCHEMELESS_SITE/private-login",
                "http://$SCHEMELESS_SITE/private-login"
            ).forEach { rawUrl ->
                // GIVEN
                whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                    .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
                setup(recoveryState(EndpointType.LOGIN, rawUrl))

                // WHEN
                viewModel.viewState.observeForTesting {
                    viewModel.onContinueClick()
                    advanceUntilIdle()
                }

                // THEN
                assertThat(viewModel.viewState.value?.endpointRecovery?.url).isEqualTo(LOGIN_URL)
            }
            verify(repository, times(2)).login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)
        }

    @Test
    fun `given a login address without scheme in recovery, when retrying the app passwords check, then normalize to https and log in`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            setup(recoveryState(EndpointType.LOGIN, "$SCHEMELESS_SITE/private-login"))

            // WHEN
            viewModel.viewState.observeForTesting {
                viewModel.retryApplicationPasswordsCheck()
                advanceUntilIdle()
            }

            // THEN
            assertThat(viewModel.viewState.value?.endpointRecovery?.url).isEqualTo(LOGIN_URL)
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)
        }

    @Test
    fun `given a blank login address in recovery, when retrying the app passwords check, then show its inline error`() =
        testBlocking {
            // GIVEN
            setup(recoveryState(EndpointType.LOGIN, ""))

            // WHEN
            viewModel.viewState.observeForTesting {
                viewModel.retryApplicationPasswordsCheck()
                advanceUntilIdle()
            }

            // THEN
            assertThat(viewModel.viewState.value?.endpointRecovery?.errorMessage)
                .isEqualTo(UiStringRes(R.string.login_site_credentials_endpoint_invalid_url_error))
            verify(repository, never()).login(any(), any(), any(), any())
        }

    @Test
    fun `given a login address without scheme in recovery, when the browser login switches to the store's own address, then log in without it`() =
        testBlocking {
            // GIVEN
            val storeUrl = "https://www.$SCHEMELESS_SITE"
            val storeEndpoints = CookieNonceAuthenticationEndpoints(storeUrl)
            whenever(repository.fetchSiteForBrowserLogin(SITE_URL)).thenReturn(Result.success(siteWithUrl(storeUrl)))
            whenever(repository.login(storeUrl, USERNAME, PASSWORD, storeEndpoints))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            setup(recoveryState(EndpointType.LOGIN, "$SCHEMELESS_SITE/private-login"))

            // WHEN
            viewModel.viewState.observeForTesting {
                viewModel.onStartWebAuthorizationClick()
                advanceUntilIdle()
            }

            // THEN
            verify(repository).login(storeUrl, USERNAME, PASSWORD, storeEndpoints)
        }

    @Test
    fun `given another endpoint is invalid, when validating edited URL, then show a general error without inline blame`() =
        testBlocking {
            val state = recoveryState(EndpointType.ADMIN, ADMIN_URL).apply {
                this[LOGIN_ENTRY_URL_STATE_KEY] = "https://other.example/private-login"
            }
            setup(state)

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val viewState = viewModel.viewState.value
            assertThat(viewState?.endpointRecovery?.errorMessage).isNull()
            assertThat(viewState?.authenticationError?.errorMessage)
                .isEqualTo(UiStringRes(R.string.login_site_credentials_endpoint_same_site_error))
            assertThat(viewState?.authenticationError?.showWpAdminFallbackOption).isTrue()
            verify(repository, never()).login(any(), any(), any(), any())
        }

    @Test
    fun `given canonical origin is invalid, when validating edited URL, then show fallback error without inline blame`() =
        testBlocking {
            setup(recoveryState(EndpointType.LOGIN, LOGIN_URL, siteAddress = "not a site"))

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.endpointRecovery?.errorMessage).isNull()
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(UiStringRes(R.string.error_generic))
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isTrue()
            verify(repository, never()).login(any(), any(), any(), any())
        }

    @Test
    fun `given HTTP input, when logging in, then authentication and fetch use only HTTPS`() =
        testBlocking {
            val originalSiteUrl = "http://site.example"
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            whenever(repository.fetchSite(SITE_URL, USERNAME, PASSWORD, true)).thenReturn(Result.success(site))
            setup(siteAddress = originalSiteUrl)

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(repository).fetchSite(SITE_URL, USERNAME, PASSWORD, true)
            verify(repository, never()).login(eq(originalSiteUrl), any(), any(), any())
            verify(repository).checkIfUserIsEligible(site)
            assertThat(viewModel.viewState.value?.endpointRecovery).isNull()
            assertThat(viewModel.event.value).isEqualTo(LoggedIn(0))
        }

    @Test
    fun `given HTTP input and certificate failure, when logging in, then show guidance without fallback`() =
        testBlocking {
            val originalSiteUrl = "http://site.example"
            val certificateError = cookieNonceError(
                type = Nonce.CookieNonceErrorType.GENERIC_ERROR,
                errorMessage = UiStringRes(R.string.error_site_url_remote_certificate),
                networkErrorType = GenericErrorType.INVALID_SSL_CERTIFICATE
            )
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(certificateError))
            setup(siteAddress = originalSiteUrl)

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(certificateError.errorMessage)
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isFalse()
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(repository, never()).login(eq(originalSiteUrl), any(), any(), any())
            verify(repository, never()).fetchSiteForBrowserLogin(SITE_URL)
            verify(repository, never()).fetchSite(SITE_URL, USERNAME, PASSWORD)
            verify(selectedSite, never()).set(any())
            assertThat(viewModel.event.value).isNull()
        }

    @Test
    fun `given discovery returns an off-host URL, when recovering endpoint, then keep original origin`() =
        testBlocking {
            val discoveredSite = siteWithUrl("https://other.example")
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.fetchSite(SITE_URL)).thenReturn(Result.success(discoveredSite))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.siteUrl).isEqualTo("site.example")
            assertThat(viewModel.viewState.value?.endpointRecovery?.url).isEqualTo("$SITE_URL/wp-login.php")
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(repository, never()).login(eq("https://other.example"), any(), any(), any())
        }

    @Test
    fun `given discovery changes the port, when recovering endpoint, then keep original origin`() = testBlocking {
        val originalSiteUrl = "https://site.example:8443"
        val originalEndpoints = CookieNonceAuthenticationEndpoints(originalSiteUrl)
        val discoveredSite = siteWithUrl("https://site.example:9443")
        whenever(repository.login(originalSiteUrl, USERNAME, PASSWORD, originalEndpoints))
            .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
        whenever(repository.fetchSite(originalSiteUrl)).thenReturn(Result.success(discoveredSite))
        setup(siteAddress = originalSiteUrl)

        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            advanceUntilIdle()
        }

        assertThat(viewModel.viewState.value?.siteUrl).isEqualTo("site.example:8443")
        assertThat(viewModel.viewState.value?.endpointRecovery?.url)
            .isEqualTo("$originalSiteUrl/wp-login.php")
        verify(repository).login(originalSiteUrl, USERNAME, PASSWORD, originalEndpoints)
        verify(repository, never()).login(eq("https://site.example:9443"), any(), any(), any())
    }

    @Test
    fun `given discovery downgrades HTTPS to HTTP, when recovering endpoint, then keep original origin`() =
        testBlocking {
            val discoveredSite = siteWithUrl("http://site.example")
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.fetchSite(SITE_URL)).thenReturn(Result.success(discoveredSite))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.siteUrl).isEqualTo("site.example")
            assertThat(viewModel.viewState.value?.endpointRecovery?.url).isEqualTo("$SITE_URL/wp-login.php")
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(repository, never()).login(eq("http://site.example"), any(), any(), any())
        }

    @Test
    fun `given verified custom login, when post response fails, then retain it and offer browser fallback`() =
        testBlocking {
            val responseError = cookieNonceError(
                Nonce.CookieNonceErrorType.INVALID_RESPONSE,
                loginEntryVerified = true
            )
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(responseError))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, PENDING_LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(responseError))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.username).isEqualTo(USERNAME)
            assertThat(state?.password).isEqualTo(PASSWORD)
            assertThat(state?.endpointRecovery).isNull()
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(responseError.errorMessage)
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isTrue()
            assertThat(savedState.get<String>(LOGIN_ENTRY_URL_STATE_KEY)).isEqualTo(LOGIN_URL)
            assertThat(viewModel.event.value).isNull()
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())

            viewModel.viewState.observeForTesting {
                viewModel.onErrorDialogDismissed()
                viewModel.onContinueClick()
                advanceUntilIdle()
            }
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, PENDING_LOGIN_ENDPOINTS)
        }

    @Test
    fun `given verified custom login, when post network or nonce fails, then do not blame its URL`() = testBlocking {
        listOf(
            Nonce.CookieNonceErrorType.UNKNOWN,
            Nonce.CookieNonceErrorType.INVALID_NONCE
        ).forEach { errorType ->
            val authenticationError = cookieNonceError(errorType, loginEntryVerified = true)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(authenticationError))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.endpointRecovery).isNull()
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(authenticationError.errorMessage)
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isFalse()
        }
    }

    @Test
    fun `given custom login soft page, when preflight is unverified, then keep URL recovery semantics`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.INVALID_RESPONSE)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val recovery = viewModel.viewState.value?.endpointRecovery
            assertThat(recovery?.type).isEqualTo(EndpointType.LOGIN)
            assertThat(recovery?.url).isEqualTo(LOGIN_URL)
            assertThat(recovery?.errorMessage)
                .isEqualTo(UiStringRes(R.string.login_site_credentials_login_url_not_found_error))
            assertThat(viewModel.viewState.value?.authenticationError).isNull()
        }

    @Test
    fun `given active custom login prompt, when preflight server fails, then preserve text and show actual error`() =
        testBlocking {
            val serverError = cookieNonceError(Nonce.CookieNonceErrorType.GENERIC_ERROR)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(serverError))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.endpointRecovery?.url).isEqualTo(LOGIN_URL)
            assertThat(state?.endpointRecovery?.errorMessage).isNull()
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(serverError.errorMessage)
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isFalse()
        }

    @Test
    fun `given retained custom login, when next preflight loses network, then stay in native credentials`() =
        testBlocking {
            val invalidCredentials = cookieNonceError(
                Nonce.CookieNonceErrorType.INVALID_CREDENTIALS,
                loginEntryVerified = true
            )
            val networkError = cookieNonceError(Nonce.CookieNonceErrorType.UNKNOWN)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(invalidCredentials))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, PENDING_LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(networkError))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onErrorDialogDismissed()
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val state = viewModel.viewState.value
            assertThat(state?.endpointRecovery).isNull()
            assertThat(state?.authenticationError?.errorMessage).isEqualTo(networkError.errorMessage)
            assertThat(state?.authenticationError?.showWpAdminFallbackOption).isFalse()
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, PENDING_LOGIN_ENDPOINTS)
            verify(repository, times(1)).fetchSite(SITE_URL)
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
        }

    @Test
    fun `given custom login invalid credentials, when retrying and recreating, then retain it with browser fallback`() =
        testBlocking {
            val invalidCredentials = cookieNonceError(
                Nonce.CookieNonceErrorType.INVALID_CREDENTIALS,
                loginEntryVerified = true
            )
            givenCustomLoginRetriesBeforeNativeSuccess(invalidCredentials)

            // GIVEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(EndpointType.LOGIN)

                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            val firstFailureState = viewModel.viewState.value
            assertThat(firstFailureState?.username).isEqualTo(USERNAME)
            assertThat(firstFailureState?.password).isEqualTo(PASSWORD)
            assertThat(firstFailureState?.endpointRecovery).isNull()
            assertThat(firstFailureState?.authenticationError?.errorMessage)
                .isEqualTo(invalidCredentials.errorMessage)
            assertThat(firstFailureState?.authenticationError?.showWpAdminFallbackOption).isTrue()
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
            verify(selectedSite, never()).set(any())

            // WHEN
            viewModel.viewState.observeForTesting {
                viewModel.onErrorDialogDismissed()
                viewModel.onPasswordChanged(STILL_WRONG_PASSWORD)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            // THEN
            val repeatedFailureState = viewModel.viewState.value
            assertThat(repeatedFailureState?.endpointRecovery).isNull()
            assertThat(repeatedFailureState?.authenticationError?.errorMessage)
                .isEqualTo(invalidCredentials.errorMessage)
            assertThat(repeatedFailureState?.authenticationError?.showWpAdminFallbackOption).isTrue()
            verify(repository).login(SITE_URL, USERNAME, STILL_WRONG_PASSWORD, PENDING_LOGIN_ENDPOINTS)

            val restoredState = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })
            setup(restoredState)
            val recreatedState = viewModel.viewState.getOrAwaitValue()
            assertThat(recreatedState.endpointRecovery).isNull()
            assertThat(recreatedState.authenticationError?.showWpAdminFallbackOption).isTrue()

            viewModel.viewState.observeForTesting {
                viewModel.onErrorDialogDismissed()
                viewModel.onPasswordChanged(CORRECT_PASSWORD)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(EndpointType.ADMIN)
            verify(repository).login(SITE_URL, USERNAME, CORRECT_PASSWORD, PENDING_LOGIN_ENDPOINTS)
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())

            viewModel.viewState.observeForTesting {
                viewModel.onEndpointUrlChanged(ADMIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            verify(repository).login(SITE_URL, USERNAME, CORRECT_PASSWORD, ADMIN_RETRY_ENDPOINTS)
            verify(repository).saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS)
            verify(selectedSite).set(persistedSite)
        }

    @Test
    fun `given login and admin recovery, when native proof succeeds, then persist endpoints before eligibility`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_ADMIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            whenever(repository.checkIfUserIsEligible(persistedSite))
                .thenReturn(Result.failure(Exception("ineligible")))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(EndpointType.LOGIN)
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(EndpointType.ADMIN)
                viewModel.onEndpointUrlChanged(ADMIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            inOrder(repository) {
                verify(repository).saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS)
                verify(repository).checkIfUserIsEligible(persistedSite)
            }
            verify(selectedSite, never()).set(any())
        }

    @Test
    fun `given admin index URL, when native proof succeeds, then promote normalized login and admin endpoints`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            setup(
                recoveryState(EndpointType.ADMIN, ADMIN_INDEX_URL).apply {
                    this[LOGIN_ENTRY_URL_STATE_KEY] = LOGIN_URL
                }
            )

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            verify(repository).login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS)
            verify(repository).saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS)
            verify(repository).checkIfUserIsEligible(persistedSite)
            assertThat(savedState.get<String>(LOGIN_ENTRY_URL_STATE_KEY)).isEqualTo(LOGIN_URL)
            assertThat(savedState.get<String>(ADMIN_BASE_URL_STATE_KEY)).isEqualTo(ADMIN_URL)
        }

    @Test
    fun `given endpoint persistence fails, when native proof succeeds, then show accurate error and SiteError analytics`() =
        testBlocking {
            val siteError = SiteError(SiteErrorType.GENERIC_ERROR, PERSISTENCE_ERROR)
            val exception = OnChangedException(siteError, PERSISTENCE_ERROR)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, PROVEN_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            whenever(repository.saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS))
                .thenReturn(Result.failure(exception))
            setup(
                credentialsState().apply {
                    this[LOGIN_ENTRY_URL_STATE_KEY] = LOGIN_URL
                    this[ADMIN_BASE_URL_STATE_KEY] = ADMIN_URL
                }
            )

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_endpoint_persistence_failed))
            verify(repository, never()).checkIfUserIsEligible(any())
            verify(analytics).track(
                stat = AnalyticsEvent.LOGIN_SITE_CREDENTIALS_LOGIN_FAILED,
                properties = mapOf(
                    AnalyticsTracker.KEY_STEP to
                        LoginSiteCredentialsViewModel.Step.ENDPOINT_PERSISTENCE.name.lowercase(),
                    AnalyticsTracker.KEY_NETWORK_STATUS_CODE to "",
                    AnalyticsTracker.KEY_URL_WAS_NORMALIZED_TO_HTTPS to "false"
                ),
                errorContext = SiteError::class.java.simpleName,
                errorType = SiteErrorType.GENERIC_ERROR.name,
                errorDescription = PERSISTENCE_ERROR
            )
        }

    @Test
    fun `given custom endpoints, when persistence completes, then publish fetched site marker only on success`() =
        testBlocking {
            var persistenceResult = CompletableDeferred<Result<SiteModel>>()
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_ADMIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            whenever(repository.saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS)).doSuspendableAnswer {
                persistenceResult.await()
            }
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(ADMIN_URL)
                viewModel.onContinueClick()
                runCurrent()
                assertThat(savedState.get<Int>("site-id")).isEqualTo(-1)

                persistenceResult.complete(Result.failure(Exception("save failed")))
                advanceUntilIdle()
                assertThat(savedState.get<Int>("site-id")).isEqualTo(-1)
            }

            val restoredState = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })
            persistenceResult = CompletableDeferred()
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, PROVEN_ENDPOINTS))
                .thenReturn(Result.success(Unit))
            setup(restoredState)

            viewModel.viewState.observeForTesting {
                viewModel.onContinueClick()
                runCurrent()
                assertThat(savedState.get<Int>("site-id")).isEqualTo(-1)

                persistenceResult.complete(Result.success(persistedSite))
                advanceUntilIdle()
            }

            assertThat(savedState.get<Int>("site-id")).isEqualTo(SITE_ID)
            verify(repository, times(2)).saveAuthenticationEndpoints(site, PROVEN_ENDPOINTS)
            verify(repository).checkIfUserIsEligible(persistedSite)
        }

    @Test
    fun `given edited recovery input, when recreated after process death, then restore it as pending`() = testBlocking {
        whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
            .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
        setup()
        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            viewModel.onEndpointUrlChanged(LOGIN_URL)
        }
        val restored = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })

        setup(restored)

        assertThat(viewModel.viewState.getOrAwaitValue().endpointRecovery).isEqualTo(
            LoginSiteCredentialsViewModel.EndpointRecovery(EndpointType.LOGIN, LOGIN_URL)
        )
        verify(repository, never()).saveAuthenticationEndpoints(any(), any())
    }

    @Test
    fun `given login or admin recovery, when WP Admin fallback is selected, then open the existing tutorial`() =
        testBlocking {
            EndpointType.entries.forEach { type ->
                setup(recoveryState(type, type.recoveryUrl))

                viewModel.viewState.observeForTesting {
                    viewModel.onStartWebAuthorizationClick()
                    advanceUntilIdle()
                }

                assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(type)
                assertThat(viewModel.event.value).isEqualTo(
                    ShowApplicationPasswordTutorialScreen(
                        verifiedLoginUrl = null,
                        applicationPasswordAuthorizationUrl = "$SITE_URL/wp-admin/authorize-application.php" +
                            "?app_name=woo_android&success_url=woocommerce://login",
                        errorMessage = "error"
                    )
                )
            }

            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
            verify(repository, times(2)).fetchSiteForBrowserLogin(SITE_URL)
        }

    @Test
    fun `given verified login and advertised authorization URLs, when fallback is selected, then pass both unchanged`() =
        testBlocking {
            val loginUrl = "$LOGIN_URL?security_token=abc&redirect_to=stale"
            val customAuthorizationUrl = "$SITE_URL/private-admin/authorize-application.php"
            val fetchedSite = SiteModel().apply {
                id = SITE_ID
                url = SITE_URL
                hasWooCommerce = true
                applicationPasswordsAuthorizeUrl = customAuthorizationUrl
            }
            whenever(repository.fetchSiteForBrowserLogin(SITE_URL)).thenReturn(Result.success(fetchedSite))
            setup(
                credentialsState().apply {
                    this[LOGIN_ENTRY_URL_STATE_KEY] = loginUrl
                }
            )

            viewModel.viewState.observeForTesting {
                viewModel.onStartWebAuthorizationClick()
                advanceUntilIdle()
            }

            val event = viewModel.event.value as ShowApplicationPasswordTutorialScreen
            assertThat(event.verifiedLoginUrl).isEqualTo(loginUrl)
            assertThat(event.applicationPasswordAuthorizationUrl).isEqualTo(
                "$customAuthorizationUrl?app_name=woo_android&success_url=woocommerce://login"
            )
        }

    @Test
    fun `given authorize URL on another host, when starting web authorization, then do not open the tutorial`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()
            val events = viewModel.event.captureValues()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(events).noneMatch { it is ShowApplicationPasswordTutorialScreen }
        }

    @Test
    fun `given authorize URL on another host, when starting web authorization, then show the site mismatch snackbar without loading`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
            assertThat(viewModel.viewState.value?.loadingMessage).isNull()
        }

    @Test
    fun `given cookie login gets an unexpected response and authorize URL on another host, when logging in, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given cookie login gets an unexpected response and authorize URL on another host, when logging in, then do not show the unexpected response alert`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            // THEN
            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            verify(unexpectedResponseTracker, never()).trackErrorShown(any())
        }

    @Test
    fun `given cookie login gets an unexpected response and authorize URL on another host, when logging in, then offer contact support on the form`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            // THEN
            assertThat(viewModel.viewState.value?.formUnexpectedResponse).isEqualTo(LOGIN_PAGE_FAILURE)
        }

    @Test
    fun `given cookie login gets an unexpected response and authorize URL on another host, when logging in, then do not open the tutorial`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()
            val events = viewModel.event.captureValues()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            // THEN
            assertThat(events).noneMatch { it is ShowApplicationPasswordTutorialScreen }
        }

    @Test
    fun `given authorize URL on another host, when starting web authorization, then track mismatch before approval`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            verify(analytics).track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
                mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_BEFORE_APPROVAL)
            )
        }

    @Test
    fun `given the approval web view navigated to another host, when it reports back, then show the mismatch snackbar`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            viewModel.onWebAuthorizationForeignHost()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
            verify(analytics).track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
                mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_DURING_APPROVAL)
            )
        }

    @Test
    fun `given the approval web view navigated to another host, when it reports back, then do not save a password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            viewModel.onWebAuthorizationForeignHost()
            advanceUntilIdle()

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given authorize URL on a lookalike host, when starting web authorization, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$LOOKALIKE_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given authorize URL with a www prefix, when starting web authorization, then open the tutorial`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("https://www.site.example$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordTutorialScreen::class.java)
        }

    @Test
    fun `given approval page on another host that serves this store, when starting web authorization, then open the tutorial`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$APPROVAL_SITE_URL$AUTHORIZE_PATH")
            whenever(repository.fetchSiteHomeUrl(APPROVAL_SITE_URL)).thenReturn(SITE_URL)
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordTutorialScreen::class.java)
        }

    @Test
    fun `given approval page on another host that serves another store, when starting web authorization, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            whenever(repository.fetchSiteHomeUrl(OTHER_SITE_URL)).thenReturn(OTHER_SITE_URL)
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given approval page on another host, when starting web authorization, then ask that host for its home address`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$OTHER_SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            verify(repository).fetchSiteHomeUrl(OTHER_SITE_URL)
        }

    @Test
    fun `given approval page on the store host, when starting web authorization, then don't ask any host for its home address`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            verify(repository, never()).fetchSiteHomeUrl(any())
        }

    @Test
    fun `given a verified approval host, when the redirect reports that host, then save the application password`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$APPROVAL_SITE_URL$AUTHORIZE_PATH")
            whenever(repository.fetchSiteHomeUrl(APPROVAL_SITE_URL)).thenReturn(SITE_URL)
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=https%3A%2F%2Fwp.site.example")

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given the approval page on the store host, when the redirect reports a subdomain, then don't save`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$SITE_URL$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=https%3A%2F%2Fwp.site.example")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given a listed authorization URL that isn't the approval page, when starting web authorization, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("$SITE_URL/ea-authorize/")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given a subsite store, when the approval page belongs to a sibling subsite, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            val subsiteUrl = "https://network.example/evil"
            val fetchedSite = siteWithUrl(subsiteUrl).apply {
                applicationPasswordsAuthorizeUrl = "https://network.example/shop$AUTHORIZE_PATH"
            }
            whenever(repository.fetchSiteForBrowserLogin(subsiteUrl)).thenReturn(Result.success(fetchedSite))
            whenever(repository.fetchSiteHomeUrl("https://network.example/shop")).thenReturn("https://network.example/shop")
            setup(siteAddress = subsiteUrl)

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given authorize URL with an uppercase host, when starting web authorization, then open the tutorial`() =
        testBlocking {
            // GIVEN
            givenAuthorizeUrl("https://SITE.Example$AUTHORIZE_PATH")
            setup()

            // WHEN
            whenStartingWebAuthorization()

            // THEN
            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordTutorialScreen::class.java)
        }

    @Test
    fun `given login or admin recovery, when browser completes, then do not promote pending endpoints`() =
        testBlocking {
            EndpointType.entries.forEach { type ->
                setup(recoveryState(type, type.recoveryUrl))

                viewModel.viewState.observeForTesting {
                    viewModel.onStartWebAuthorizationClick()
                    advanceUntilIdle()
                    viewModel.onWebAuthorizationUrlLoaded(WEB_SUCCESS_URL)
                    advanceUntilIdle()
                }
            }

            verify(repository, times(2)).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
            verify(repository, times(2)).checkIfUserIsEligible(site)
        }

    @Test
    fun `given the password can't be saved, when web authorization redirects, then show an error`() = testBlocking {
        // GIVEN
        setup()
        doAnswer { throw GeneralSecurityException() }
            .whenever(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)

        // WHEN
        whenWebAuthorizationRedirects(WEB_SUCCESS_URL)

        // THEN
        assertThat(viewModel.event.value).isEqualTo(ShowSnackbar(R.string.error_generic))
        verify(repository, never()).checkIfUserIsEligible(any())
    }

    @Test
    fun `given happy path, when web authorization redirects, then save the application password`() = testBlocking {
        // GIVEN
        setup()

        // WHEN
        whenWebAuthorizationRedirects(WEB_SUCCESS_URL)

        // THEN
        verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
    }

    @Test
    fun `given happy path, when web authorization redirects, then track the approval`() = testBlocking {
        // GIVEN
        setup()

        // WHEN
        whenWebAuthorizationRedirects(WEB_SUCCESS_URL)

        // THEN
        verify(analytics).track(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_APPROVED)
    }

    @Test
    fun `given redirect without site URL, when web authorization redirects, then do not save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects(WEB_CREDENTIALS_URL)

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given redirect site URL on another host, when web authorization redirects, then do not save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$OTHER_SITE_URL")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given redirect site URL on a lookalike host, when web authorization redirects, then do not save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$LOOKALIKE_SITE_URL")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given redirect site URL on another host, when web authorization redirects, then show the site mismatch snackbar`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$OTHER_SITE_URL")

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        }

    @Test
    fun `given redirect site URL on another host, when web authorization redirects, then track mismatch after approval`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$OTHER_SITE_URL")

            // THEN
            verify(analytics).track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
                mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_AFTER_APPROVAL)
            )
        }

    @Test
    fun `given redirect site URL on another host, when web authorization redirects, then do not track the approval`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$OTHER_SITE_URL")

            // THEN
            verify(analytics, never()).track(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_APPROVED)
        }

    @Test
    fun `given redirect without username, when web authorization redirects, then do not save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?password=$PASSWORD&site_url=$SITE_URL")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given redirect with an empty password, when web authorization redirects, then do not save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?user_login=$USERNAME&password=&site_url=$SITE_URL")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
        }

    @Test
    fun `given redirect without username, when web authorization redirects, then show the generic error snackbar`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?password=$PASSWORD&site_url=$SITE_URL")

            // THEN
            assertThat(viewModel.event.value).isEqualTo(ShowSnackbar(R.string.error_generic))
        }

    @Test
    fun `given redirect with an empty password, when web authorization redirects, then show the generic error snackbar`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?user_login=$USERNAME&password=&site_url=$SITE_URL")

            // THEN
            assertThat(viewModel.event.value).isEqualTo(ShowSnackbar(R.string.error_generic))
        }

    @Test
    fun `given redirect without username, when web authorization redirects, then do not track the site mismatch`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?password=$PASSWORD&site_url=$SITE_URL")

            // THEN
            verify(analytics, never()).track(
                eq(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH),
                any()
            )
        }

    @Test
    fun `given redirect without site URL, when web authorization redirects, then track mismatch after approval`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects(WEB_CREDENTIALS_URL)

            // THEN
            verify(analytics).track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
                mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_AFTER_APPROVAL)
            )
        }

    @Test
    fun `given redirect site URL on a lookalike host, when web authorization redirects, then track mismatch after approval`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$LOOKALIKE_SITE_URL")

            // THEN
            verify(analytics).track(
                AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
                mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_AFTER_APPROVAL)
            )
        }

    @Test
    fun `given redirect site URL with http scheme, when web authorization redirects, then save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=http://site.example")

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given redirect site URL with a www prefix, when web authorization redirects, then save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=https://www.site.example")

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given redirect site URL in a subfolder, when web authorization redirects, then save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=$SITE_URL/wp")

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given URL-encoded redirect site URL, when web authorization redirects, then save the application password`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_CREDENTIALS_URL&site_url=https%3A%2F%2Fsite.example")

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given URL-encoded credentials, when web authorization redirects, then save the decoded credentials`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects(
                "$WEB_REDIRECT_URL?user_login=shop%20manager%40site.example" +
                    "&password=abc%2Bdef%26ghi%3D&site_url=$SITE_URL"
            )

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, "shop manager@site.example", "abc+def&ghi=")
        }

    @Test
    fun `given redirect without a query, when web authorization redirects, then stop as a site mismatch without saving`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects(WEB_REDIRECT_URL)

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
            thenSiteMismatchAfterApprovalIsReported()
        }

    @Test
    fun `given redirect with an empty query, when web authorization redirects, then stop as a site mismatch without saving`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
            thenSiteMismatchAfterApprovalIsReported()
        }

    @Test
    fun `given redirect with a parameter without a value, when web authorization redirects, then show the generic error without saving`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?user_login&password=$PASSWORD&site_url=$SITE_URL")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
            assertThat(viewModel.event.value).isEqualTo(ShowSnackbar(R.string.error_generic))
        }

    @Test
    fun `given redirect with a parameter without a value, when web authorization redirects, then do not track the site mismatch`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?user_login&password=$PASSWORD&site_url=$SITE_URL")

            // THEN
            verify(analytics, never()).track(
                eq(AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH),
                any()
            )
        }

    @Test
    fun `given redirect that is not a valid URI, when web authorization redirects, then stop as a site mismatch without saving`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_SUCCESS_URL&broken=%%")

            // THEN
            verify(repository, never()).saveApplicationPassword(any(), any(), any())
            thenSiteMismatchAfterApprovalIsReported()
        }

    @Test
    fun `given redirect with success false, when web authorization redirects, then show the rejected snackbar`() =
        testBlocking {
            // GIVEN
            setup()

            // WHEN
            whenWebAuthorizationRedirects("$WEB_REDIRECT_URL?success=false")

            // THEN
            assertThat(viewModel.event.value)
                .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_connection_rejected))
        }

    @Test
    fun `given recovery is cancelled, when credentials are retried, then use no pending manual endpoint`() =
        testBlocking {
            val customLoginError = cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(customLoginError), Result.success(Unit))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onEndpointRecoveryCancelClick()
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.endpointRecovery).isNull()
            assertThat(savedState.get<String>(LOGIN_ENTRY_URL_STATE_KEY)).isNull()
            verify(repository, times(2)).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(repository, never()).saveAuthenticationEndpoints(any(), any())
            verify(repository).checkIfUserIsEligible(site)
        }

    @Test
    fun `given the alert is dismissed after an unexpected response, when tapping the browser login, then open it`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.unexpectedResponse).isEqualTo(LOGIN_PAGE_FAILURE)
                assertThat(viewModel.event.value is ShowApplicationPasswordTutorialScreen).isFalse()
                viewModel.onUnexpectedResponseDismissClick()
                assertThat(viewModel.viewState.value?.offersBrowserLogin).isTrue()
                viewModel.onUnexpectedResponseBrowserLoginClick()
            }

            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordTutorialScreen::class.java)
            verify(unexpectedResponseTracker).trackErrorShown(LOGIN_PAGE_FAILURE)
            verify(repository).fetchSiteForBrowserLogin(SITE_URL)
        }

    @Test
    fun `given the password is edited after the alert, when the browser login is approved, then save the application password for the fetched site`() =
        testBlocking {
            // GIVEN
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            setup()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseDismissClick()
                viewModel.onPasswordChanged(CORRECT_PASSWORD)
                viewModel.onUnexpectedResponseBrowserLoginClick()
                advanceUntilIdle()
                viewModel.onWebAuthorizationUrlLoaded(WEB_SUCCESS_URL)
                advanceUntilIdle()
            }

            // THEN
            verify(repository).saveApplicationPassword(SITE_ID, USERNAME, PASSWORD)
        }

    @Test
    fun `given the form offers the browser login, when continuing again, then stop offering it`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()), Result.success(Unit))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseDismissClick()
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.offersBrowserLogin).isFalse()
            assertThat(viewModel.event.value is ShowApplicationPasswordTutorialScreen).isFalse()
        }

    @Test
    fun `given cookie login gets an unexpected response, when dismissing the alert, then stay on the form`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseDismissClick()
            }

            assertThat(viewModel.event.value is ShowApplicationPasswordTutorialScreen).isFalse()
            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            assertThat(viewModel.viewState.value?.authenticationError).isNull()
            assertThat(viewModel.viewState.value?.offersBrowserLogin).isTrue()
        }

    @Test
    fun `given the site check fails after an unexpected response, when tapping the browser login, then check again`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            whenever(repository.fetchSiteForBrowserLogin(SITE_URL))
                .thenReturn(Result.failure(Exception("503")), Result.success(site))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.authenticationError).isNull()
                viewModel.onUnexpectedResponseDismissClick()
                assertThat(viewModel.viewState.value?.offersBrowserLogin).isTrue()
                viewModel.onUnexpectedResponseBrowserLoginClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordTutorialScreen::class.java)
            verify(repository, times(2)).fetchSiteForBrowserLogin(SITE_URL)
        }

    @Test
    fun `given the site has no app passwords, when cookie login gets an unexpected response, then skip the alert`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            whenever(repository.fetchSiteForBrowserLogin(SITE_URL)).thenReturn(Result.success(siteWithUrl(SITE_URL)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value).isInstanceOf(ShowApplicationPasswordsUnavailableScreen::class.java)
            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            verify(unexpectedResponseTracker, never()).trackErrorShown(any())
        }

    @Test
    fun `given an unexpected response at the login address recovery, when contacting support, then open support`() =
        testBlocking {
            val failure = LOGIN_PAGE_FAILURE.copy(step = LoginUnexpectedResponseFailure.Step.CREDENTIALS_SUBMISSION)
            val supportEvent = LoginUnexpectedResponseSupport.OpenAiSupportChat(failure, SITE_URL)
            whenever(
                unexpectedResponseSupport.contactSupportEvent(failure, SITE_URL)
            ).thenReturn(supportEvent)
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)).thenReturn(
                Result.failure(unexpectedResponseError(step = Nonce.CookieNonceLoginStep.CREDENTIALS_SUBMISSION))
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseDismissClick()
                assertThat(viewModel.viewState.value?.formUnexpectedResponse).isEqualTo(failure)
                viewModel.onUnexpectedResponseContactSupportClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value).isEqualTo(supportEvent)
            verify(unexpectedResponseTracker).trackActionTapped(failure, Action.CONTACT_SUPPORT)
        }

    @Test
    fun `given the login alert, when trying again successfully, then log in and track it`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()), Result.success(Unit))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value).isEqualTo(LoggedIn(0))
            verify(unexpectedResponseTracker).trackRetryResult(LOGIN_PAGE_FAILURE, isSuccess = true)
        }

    @Test
    fun `given the login page alert, when trying again gets past the login page but fails later, then track a success`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)).thenReturn(
                Result.failure(unexpectedResponseError()),
                Result.failure(
                    cookieNonceError(Nonce.CookieNonceErrorType.INVALID_CREDENTIALS)
                        .copy(step = Nonce.CookieNonceLoginStep.CREDENTIALS_SUBMISSION)
                )
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            verify(unexpectedResponseTracker).trackRetryResult(LOGIN_PAGE_FAILURE, isSuccess = true)
        }

    @Test
    fun `given the login alert, when trying again fails, then show it again and track it`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError()))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.unexpectedResponse).isEqualTo(LOGIN_PAGE_FAILURE)
            verify(repository, times(2)).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(unexpectedResponseTracker, times(2)).trackErrorShown(LOGIN_PAGE_FAILURE)
            verify(unexpectedResponseTracker).trackRetryResult(LOGIN_PAGE_FAILURE, isSuccess = false)
        }

    @Test
    fun `given the typed sign-in address isn't a login page, when continuing, then show the address error without the alert`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(unexpectedResponseError(step = Nonce.CookieNonceLoginStep.LOGIN_PAGE)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            assertThat(viewModel.viewState.value?.endpointRecovery?.errorMessage).isNotNull()
            verify(unexpectedResponseTracker, never()).trackErrorShown(any())
        }

    @Test
    fun `given the typed admin address isn't the dashboard, when continuing, then do not show the alert`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_ADMIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS)).thenReturn(
                Result.failure(unexpectedResponseError(step = Nonce.CookieNonceLoginStep.DASHBOARD_VERIFICATION))
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(ADMIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            verify(repository).login(SITE_URL, USERNAME, PASSWORD, ADMIN_RETRY_ENDPOINTS)
            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            verify(unexpectedResponseTracker, never()).trackErrorShown(any())
        }

    @Test
    fun `given the alert over the login address recovery, when dismissing it, then keep the recovery`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)).thenReturn(
                Result.failure(unexpectedResponseError(step = Nonce.CookieNonceLoginStep.CREDENTIALS_SUBMISSION))
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseDismissClick()
                advanceUntilIdle()
            }

            val failure = LOGIN_PAGE_FAILURE.copy(step = LoginUnexpectedResponseFailure.Step.CREDENTIALS_SUBMISSION)
            assertThat(viewModel.viewState.value?.unexpectedResponse).isNull()
            assertThat(viewModel.viewState.value?.endpointRecovery?.type).isEqualTo(EndpointType.LOGIN)
            verify(unexpectedResponseTracker).trackActionTapped(failure, Action.DISMISS)
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)
        }

    @Test
    fun `given the login page redirects to another site, when trying again, then retry without the address prompt`() =
        testBlocking {
            val redirectError = cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL).copy(
                unexpectedStoreResponse = UNEXPECTED_RESPONSE,
                step = Nonce.CookieNonceLoginStep.LOGIN_PAGE
            )
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(redirectError))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.unexpectedResponse).isEqualTo(LOGIN_PAGE_FAILURE)
                assertThat(viewModel.viewState.value?.endpointRecovery).isNull()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.endpointRecovery).isNull()
            verify(repository, times(2)).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
            verify(unexpectedResponseTracker, times(2)).trackErrorShown(LOGIN_PAGE_FAILURE)
        }

    @Test
    fun `given custom login recovery gets an unexpected response, when trying again, then reuse the address`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)).thenReturn(
                Result.failure(unexpectedResponseError(step = Nonce.CookieNonceLoginStep.CREDENTIALS_SUBMISSION))
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onEndpointUrlChanged(LOGIN_URL)
                viewModel.onContinueClick()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            verify(repository, times(2)).login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS)
            verify(unexpectedResponseTracker, times(2)).trackErrorShown(
                LOGIN_PAGE_FAILURE.copy(step = LoginUnexpectedResponseFailure.Step.CREDENTIALS_SUBMISSION)
            )
        }

    @Test
    fun `given the site check gets an unexpected response, when logging in, then show the alert`() = testBlocking {
        whenever(repository.fetchSite(SITE_URL, USERNAME, PASSWORD)).thenReturn(Result.failure(siteFetchError()))
        setup()

        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            advanceUntilIdle()
        }

        assertThat(viewModel.viewState.value?.unexpectedResponse)
            .isEqualTo(loginStepFailure(LoginUnexpectedResponseFailure.Step.WOO_PLUGIN_CHECK))
        assertThat(viewModel.viewState.value?.authenticationError).isNull()
    }

    @Test
    fun `given the site check gets an unexpected response, when logging in, then the alert title is the shown error`() =
        testBlocking {
            // GIVEN
            whenever(repository.fetchSite(SITE_URL, USERNAME, PASSWORD)).thenReturn(Result.failure(siteFetchError()))
            setup()

            // WHEN
            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            // THEN
            verify(unifiedLoginTracker).onErrorShown("Unable to log in")
        }

    @Test
    fun `given the site check alert, when trying again successfully, then log in and track it`() = testBlocking {
        whenever(repository.fetchSite(SITE_URL, USERNAME, PASSWORD))
            .thenReturn(Result.failure(siteFetchError()), Result.success(site))
        setup()

        viewModel.viewState.observeForTesting {
            enterCredentialsAndContinue()
            advanceUntilIdle()
            viewModel.onUnexpectedResponseRetryClick()
            advanceUntilIdle()
        }

        assertThat(viewModel.event.value).isEqualTo(LoggedIn(0))
        verify(repository, times(1)).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
        verify(unexpectedResponseTracker).trackRetryResult(
            loginStepFailure(LoginUnexpectedResponseFailure.Step.WOO_PLUGIN_CHECK),
            isSuccess = true
        )
    }

    @Test
    fun `given the store rejects the app password with a message, when logging in, then show the sanitized message`() =
        testBlocking {
            val rejection = wooError(apiErrorCode = "custom_plugin_code").copy(
                message = "<b>Blocked</b> by a plugin",
                unexpectedStoreResponse = null,
                isApplicationPasswordRejected = true,
            )
            val exception = WooException(rejection)
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.failure(exception))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            val authError = viewModel.viewState.value?.authenticationError
            assertThat(authError?.errorMessage).isEqualTo(
                UiStringRes(
                    R.string.login_application_password_rejected_with_message,
                    listOf(UiStringText("Blocked by a plugin"))
                )
            )
            assertThat(authError?.showWpAdminFallbackOption).isFalse()
            verify(analytics).track(
                stat = AnalyticsEvent.LOGIN_SITE_CREDENTIALS_LOGIN_FAILED,
                properties = mapOf(
                    AnalyticsTracker.KEY_STEP to "user_role",
                    AnalyticsTracker.KEY_NETWORK_STATUS_CODE to "401",
                    AnalyticsTracker.KEY_URL_WAS_NORMALIZED_TO_HTTPS to "false"
                ),
                errorContext = WooError::class.java.simpleName,
                errorType = WooErrorType.GENERIC_ERROR.name,
                errorDescription = exception.message
            )
        }

    @Test
    fun `given the store rejects the app password without a message, when logging in, then show the generic rejection`() =
        testBlocking {
            val rejection = wooError().copy(
                message = null,
                unexpectedStoreResponse = null,
                isApplicationPasswordRejected = true,
            )
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.failure(WooException(rejection)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.authenticationError?.errorMessage)
                .isEqualTo(UiStringRes(R.string.login_application_password_rejected))
        }

    @Test
    fun `given the store rejects the app password, when logging in, then delete the local application password`() =
        testBlocking {
            val rejection = wooError().copy(
                message = null,
                unexpectedStoreResponse = null,
                isApplicationPasswordRejected = true,
            )
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.failure(WooException(rejection)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            verify(repository).deleteLocalApplicationPassword(site)
        }

    @Test
    fun `given the user info check fails for another reason, when logging in, then keep the local application password`() =
        testBlocking {
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.failure(WooException(wooError())))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            verify(repository).checkIfUserIsEligible(site)
            verify(repository, never()).deleteLocalApplicationPassword(site)
        }

    @Test
    fun `given the store rejects a browser approved password, when the merchant continues, then log in again`() =
        testBlocking {
            site.username = USERNAME
            val rejection = wooError().copy(
                message = null,
                unexpectedStoreResponse = null,
                isApplicationPasswordRejected = true,
            )
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(
                Result.failure(WooException(rejection)),
                Result.success(true)
            )
            setup()

            viewModel.onUsernameChanged(USERNAME)
            viewModel.onPasswordChanged(PASSWORD)
            viewModel.viewState.observeForTesting {
                viewModel.onStartWebAuthorizationClick()
                advanceUntilIdle()
                viewModel.onWebAuthorizationUrlLoaded(WEB_SUCCESS_URL)
                advanceUntilIdle()
                viewModel.onContinueClick()
                advanceUntilIdle()
            }

            verify(repository).deleteLocalApplicationPassword(site)
            verify(repository).login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS)
        }

    @Test
    fun `given app password generation gets an unexpected response, when logging in, then show the alert`() =
        testBlocking {
            val networkError = WPAPINetworkError(BaseNetworkError(GenericErrorType.UNKNOWN)).apply {
                unexpectedStoreResponse = UNEXPECTED_RESPONSE
            }
            whenever(repository.checkIfUserIsEligible(site))
                .thenReturn(Result.failure(ApplicationPasswordGenerationException(networkError)))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.unexpectedResponse)
                .isEqualTo(loginStepFailure(LoginUnexpectedResponseFailure.Step.APP_PASSWORD_GENERATION))
            assertThat(viewModel.event.value).isNull()
        }

    @Test
    fun `given the app password alert, when trying again creates the password but the user check fails, then track a success`() =
        testBlocking {
            val networkError = WPAPINetworkError(BaseNetworkError(GenericErrorType.UNKNOWN)).apply {
                unexpectedStoreResponse = UNEXPECTED_RESPONSE
            }
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(
                Result.failure(ApplicationPasswordGenerationException(networkError)),
                Result.failure(WooException(wooError()))
            )
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            verify(unexpectedResponseTracker).trackRetryResult(
                loginStepFailure(LoginUnexpectedResponseFailure.Step.APP_PASSWORD_GENERATION),
                isSuccess = true
            )
        }

    @Test
    fun `given the user check gets an unexpected response, when trying again, then check the user again`() =
        testBlocking {
            whenever(repository.checkIfUserIsEligible(site))
                .thenReturn(Result.failure(WooException(wooError())), Result.success(true))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.unexpectedResponse)
                    .isEqualTo(loginStepFailure(LoginUnexpectedResponseFailure.Step.USER_ROLE_CHECK))
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            assertThat(viewModel.event.value).isEqualTo(LoggedIn(0))
            verify(repository, times(2)).checkIfUserIsEligible(site)
        }

    @Test
    fun `given browser login, when the user check gets an unexpected response, then show it for the app password flow`() =
        testBlocking {
            whenever(repository.checkIfUserIsEligible(site)).thenReturn(Result.failure(WooException(wooError())))
            setup()

            viewModel.viewState.observeForTesting {
                viewModel.onStartWebAuthorizationClick()
                advanceUntilIdle()
                viewModel.onWebAuthorizationUrlLoaded(WEB_SUCCESS_URL)
                advanceUntilIdle()
            }

            assertThat(viewModel.viewState.value?.unexpectedResponse).isEqualTo(
                loginStepFailure(LoginUnexpectedResponseFailure.Step.USER_ROLE_CHECK, APP_PASSWORD_FLOW)
            )
        }

    @Test
    fun `given the browser login site check fails, when trying again, then open the browser login with the login error`() =
        testBlocking {
            whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
                .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.INVALID_RESPONSE)))
            whenever(repository.fetchSiteForBrowserLogin(SITE_URL))
                .thenReturn(Result.failure(siteFetchError()), Result.success(site))
            setup()

            viewModel.viewState.observeForTesting {
                enterCredentialsAndContinue()
                advanceUntilIdle()
                assertThat(viewModel.viewState.value?.unexpectedResponse)
                    .isEqualTo(
                        loginStepFailure(
                            LoginUnexpectedResponseFailure.Step.APP_PASSWORD_AUTHORIZATION_URL,
                            APP_PASSWORD_FLOW
                        )
                    )
                assertThat(viewModel.viewState.value?.offersBrowserLogin).isFalse()
                viewModel.onUnexpectedResponseRetryClick()
                advanceUntilIdle()
            }

            val event = viewModel.event.value as ShowApplicationPasswordTutorialScreen
            assertThat(event.errorMessage).isEqualTo(Nonce.CookieNonceErrorType.INVALID_RESPONSE.name)
        }

    private suspend fun setup(
        restoredState: SavedStateHandle? = null,
        siteAddress: String = SITE_URL
    ) {
        savedState = restoredState ?: SavedStateHandle(
            mapOf(
                LoginSiteCredentialsViewModel.SITE_ADDRESS_KEY to siteAddress,
                LoginSiteCredentialsViewModel.IS_JETPACK_CONNECTED_KEY to false
            )
        )
        viewModel = LoginSiteCredentialsViewModel(
            savedState,
            HttpsUrlNormalizer(),
            repository,
            selectedSite,
            loginAnalytics,
            unifiedLoginTracker,
            notifier,
            analytics,
            appPrefs,
            resourceProvider,
            object : ApplicationPasswordsConfiguration {
                override val applicationName = "woo_android"
                override suspend fun isEnabledForJetpackAccess() = true
            },
            unexpectedResponseTracker,
            unexpectedResponseSupport
        )
    }

    private suspend fun givenCustomLoginRetriesBeforeNativeSuccess(
        invalidCredentials: CookieNonceAuthenticationException
    ) {
        whenever(repository.login(SITE_URL, USERNAME, PASSWORD, DEFAULT_ENDPOINTS))
            .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_LOGIN_URL)))
        whenever(repository.login(SITE_URL, USERNAME, PASSWORD, LOGIN_ENDPOINTS))
            .thenReturn(Result.failure(invalidCredentials))
        whenever(repository.login(SITE_URL, USERNAME, STILL_WRONG_PASSWORD, PENDING_LOGIN_ENDPOINTS))
            .thenReturn(Result.failure(invalidCredentials))
        whenever(repository.login(SITE_URL, USERNAME, CORRECT_PASSWORD, PENDING_LOGIN_ENDPOINTS))
            .thenReturn(Result.failure(cookieNonceError(Nonce.CookieNonceErrorType.CUSTOM_ADMIN_URL)))
        whenever(repository.login(SITE_URL, USERNAME, CORRECT_PASSWORD, ADMIN_RETRY_ENDPOINTS))
            .thenReturn(Result.success(Unit))
        whenever(repository.fetchSite(SITE_URL, USERNAME, CORRECT_PASSWORD)).thenReturn(Result.success(site))
        setup()
    }

    private fun credentialsState(siteAddress: String = SITE_URL) = SavedStateHandle(
        mapOf(
            LoginSiteCredentialsViewModel.SITE_ADDRESS_KEY to siteAddress,
            LoginSiteCredentialsViewModel.IS_JETPACK_CONNECTED_KEY to false,
            LoginSiteCredentialsViewModel.USERNAME_KEY to USERNAME,
            LoginSiteCredentialsViewModel.PASSWORD_KEY to PASSWORD
        )
    )

    private fun recoveryState(
        type: EndpointType,
        url: String,
        siteAddress: String = SITE_URL
    ) = credentialsState(siteAddress).apply {
        this[ENDPOINT_RECOVERY_STATE_KEY] = LoginSiteCredentialsViewModel.EndpointRecovery(type, url)
    }

    private fun siteWithUrl(siteUrl: String) = SiteModel().apply {
        id = SITE_ID
        url = siteUrl
        hasWooCommerce = true
    }

    private suspend fun givenAuthorizeUrl(authorizeUrl: String) {
        val fetchedSite = siteWithUrl(SITE_URL).apply { applicationPasswordsAuthorizeUrl = authorizeUrl }
        whenever(repository.fetchSiteForBrowserLogin(SITE_URL)).thenReturn(Result.success(fetchedSite))
    }

    private fun TestScope.whenStartingWebAuthorization() {
        viewModel.viewState.observeForTesting {
            viewModel.onStartWebAuthorizationClick()
            advanceUntilIdle()
        }
    }

    private fun TestScope.whenWebAuthorizationRedirects(redirectUrl: String) {
        viewModel.viewState.observeForTesting {
            viewModel.onStartWebAuthorizationClick()
            advanceUntilIdle()
            viewModel.onWebAuthorizationUrlLoaded(redirectUrl)
            advanceUntilIdle()
        }
    }

    private fun thenSiteMismatchAfterApprovalIsReported() {
        assertThat(viewModel.event.value)
            .isEqualTo(ShowSnackbar(R.string.login_site_credentials_web_authorization_site_mismatch))
        verify(analytics).track(
            AnalyticsEvent.APPLICATION_PASSWORDS_AUTHORIZATION_SITE_MISMATCH,
            mapOf(AnalyticsTracker.KEY_STEP to AnalyticsTracker.VALUE_STEP_AFTER_APPROVAL)
        )
    }

    private val EndpointType.recoveryUrl: String
        get() = when (this) {
            EndpointType.LOGIN -> LOGIN_URL
            EndpointType.ADMIN -> ADMIN_URL
        }

    private fun enterCredentialsAndContinue() {
        viewModel.onUsernameChanged(USERNAME)
        viewModel.onPasswordChanged(PASSWORD)
        viewModel.viewState.getOrAwaitValue()
        viewModel.onContinueClick()
    }

    private fun cookieNonceError(
        type: Nonce.CookieNonceErrorType,
        loginEntryVerified: Boolean = false,
        errorMessage: UiString = UiStringText(type.name),
        networkErrorType: GenericErrorType? = null
    ) = CookieNonceAuthenticationException(
        errorMessage = errorMessage,
        errorType = type,
        networkStatusCode = null,
        loginEntryVerified = loginEntryVerified,
        networkErrorType = networkErrorType
    )

    private fun unexpectedResponseError(
        step: Nonce.CookieNonceLoginStep = Nonce.CookieNonceLoginStep.LOGIN_PAGE
    ) = cookieNonceError(Nonce.CookieNonceErrorType.INVALID_RESPONSE).copy(
        unexpectedStoreResponse = UNEXPECTED_RESPONSE,
        step = step
    )

    private fun siteFetchError() = OnChangedException(
        SiteError(type = SiteErrorType.GENERIC_ERROR, unexpectedStoreResponse = UNEXPECTED_RESPONSE)
    )

    private fun wooError(apiErrorCode: String? = null) = WooError(
        type = WooErrorType.GENERIC_ERROR,
        original = GenericErrorType.UNKNOWN,
        apiErrorCode = apiErrorCode,
        unexpectedStoreResponse = UNEXPECTED_RESPONSE
    )

    private fun loginStepFailure(
        step: LoginUnexpectedResponseFailure.Step,
        flow: LoginUnexpectedResponseFailure.Flow = LoginUnexpectedResponseFailure.Flow.SITE_CREDENTIALS
    ) = LoginUnexpectedResponseFailure(flow = flow, step = step, response = UNEXPECTED_RESPONSE)

    private companion object {
        const val SITE_ID = 7
        const val SITE_URL = "https://site.example"
        const val SCHEMELESS_SITE = "site.example"
        const val LOGIN_URL = "$SITE_URL/private-login"
        const val ADMIN_URL = "$SITE_URL/private-admin/"
        const val ADMIN_INDEX_URL = "$SITE_URL/private-admin/index.php"
        const val USERNAME = "merchant"
        const val PASSWORD = "password"
        const val STILL_WRONG_PASSWORD = "still-wrong-password"
        const val CORRECT_PASSWORD = "correct-password"
        const val PERSISTENCE_ERROR = "save failed"
        const val ENDPOINT_RECOVERY_STATE_KEY = "endpoint-recovery"
        const val LOGIN_ENTRY_URL_STATE_KEY = "login-entry-url"
        const val ADMIN_BASE_URL_STATE_KEY = "admin-base-url"
        const val WEB_REDIRECT_URL = "woocommerce://login"
        const val WEB_CREDENTIALS_URL = "$WEB_REDIRECT_URL?user_login=$USERNAME&password=$PASSWORD"
        const val WEB_SUCCESS_URL = "$WEB_CREDENTIALS_URL&site_url=$SITE_URL"
        const val OTHER_SITE_URL = "https://other.example"
        const val APPROVAL_SITE_URL = "https://wp.site.example"
        const val LOOKALIKE_SITE_URL = "https://site.example.evil.test"
        const val AUTHORIZE_PATH = "/wp-admin/authorize-application.php"
        val DEFAULT_ENDPOINTS = CookieNonceAuthenticationEndpoints(SITE_URL)
        val LOGIN_ENDPOINTS = CookieNonceAuthenticationEndpoints("$SITE_URL/", loginEntryUrl = LOGIN_URL)
        val PENDING_LOGIN_ENDPOINTS = CookieNonceAuthenticationEndpoints(SITE_URL, loginEntryUrl = LOGIN_URL)
        val ADMIN_RETRY_ENDPOINTS = CookieNonceAuthenticationEndpoints(
            "$SITE_URL/",
            LOGIN_URL,
            ADMIN_URL,
            CookieNonceAuthenticationEndpoints.AdminBaseVerification.AUTHENTICATED_DASHBOARD
        )
        val PROVEN_ENDPOINTS = CookieNonceAuthenticationEndpoints(SITE_URL, LOGIN_URL, ADMIN_URL)
        val APP_PASSWORD_FLOW = LoginUnexpectedResponseFailure.Flow.APP_PASSWORD
        val UNEXPECTED_RESPONSE = UnexpectedStoreResponse(
            kind = UnexpectedStoreResponseKind.UNEXPECTED_CONTENT,
            statusCode = 202,
            contentType = "text/html",
            requestType = "GET /wp-login.php",
            excerpt = null
        )
        val LOGIN_PAGE_FAILURE = LoginUnexpectedResponseFailure(
            flow = LoginUnexpectedResponseFailure.Flow.SITE_CREDENTIALS,
            step = LoginUnexpectedResponseFailure.Step.LOGIN_PAGE,
            response = UNEXPECTED_RESPONSE
        )
    }
}
