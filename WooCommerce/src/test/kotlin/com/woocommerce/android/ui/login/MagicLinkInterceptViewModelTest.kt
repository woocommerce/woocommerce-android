package com.woocommerce.android.ui.login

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
import com.woocommerce.android.ui.login.MagicLinkInterceptViewModel.ViewState
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.given
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.login.LoginAnalyticsListener

@OptIn(ExperimentalCoroutinesApi::class)
class MagicLinkInterceptViewModelTest : BaseUnitTest() {
    private val site = SiteModel().apply {
        url = "https://woocommerce.com/"
    }
    private val magicLinkInterceptRepository: MagicLinkInterceptRepository = mock {
        on { fetchPreFlightAccountInfo(AUTH_TOKEN) } doReturn MagicLinkAccountLookupResult.Success(ACCOUNT)
    }
    private val appPrefsWrapper: AppPrefsWrapper = mock {
        on { loginMagicLinkRequestedAccount } doReturn ""
    }
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn site
        on { connectionType } doReturn SiteConnectionType.Jetpack
    }
    private val fetchJetpackStatus: FetchJetpackStatus = mock()
    private val loginAnalyticsListener: LoginAnalyticsListener = mock()
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()

    private lateinit var viewModel: MagicLinkInterceptViewModel

    private suspend fun setup(prepareMocks: suspend () -> Unit = {}) {
        prepareMocks()
        viewModel = MagicLinkInterceptViewModel(
            savedState = SavedStateHandle(),
            magicLinkInterceptRepository = magicLinkInterceptRepository,
            appPrefsWrapper = appPrefsWrapper,
            selectedSite = selectedSite,
            fetchJetpackStatus = fetchJetpackStatus,
            loginAnalyticsListener = loginAnalyticsListener,
            analyticsTrackerWrapper = analyticsTrackerWrapper,
        )
    }

    @Test
    fun `given valid jetpack request and matching account, when handling link, then clear request and store token`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.ERROR)
            }

            viewModel.handleMagicLink(AUTH_TOKEN, MagicLinkFlow.JetpackConnection, wasLinkAdmittedBeforeRestart = false)

            inOrder(magicLinkInterceptRepository, appPrefsWrapper) {
                verify(magicLinkInterceptRepository).fetchPreFlightAccountInfo(AUTH_TOKEN)
                verify(appPrefsWrapper).clearJetpackSetupMagicLinkRequest()
                verify(magicLinkInterceptRepository).updateMagicLinkAuthToken(AUTH_TOKEN)
            }
        }

    @Test
    fun `given valid jetpack request and mismatched account, when handling link, then ignore and keep request`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = "someone.else@example.com")
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_wrong_account)
            )
            verify(appPrefsWrapper, never()).clearJetpackSetupMagicLinkRequest()
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
        }

    @Test
    fun `given valid jetpack request and invalid token, when handling link, then ignore as expired and keep request`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenPreFlightResult(MagicLinkAccountLookupResult.InvalidToken)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(appPrefsWrapper, never()).clearJetpackSetupMagicLinkRequest()
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
        }

    @Test
    fun `given expired jetpack request, when handling link, then ignore as expired without pre-flight lookup`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(
                    requestedAt = System.currentTimeMillis() - FIFTEEN_MINUTES_MS - ONE_MINUTE_MS,
                    account = ACCOUNT.email,
                )
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
        }

    @Test
    fun `given jetpack request without account, when handling link, then ignore as expired without pre-flight lookup`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = "")
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
        }

    @Test
    fun `given jetpack request timestamp in the future, when handling link, then ignore as expired without lookup`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = System.currentTimeMillis() + ONE_MINUTE_MS, account = ACCOUNT.email)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
        }

    @Test
    fun `given jetpack session ends while lookup is in flight, when lookup succeeds, then ignore as logged in`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                whenever(magicLinkInterceptRepository.fetchPreFlightAccountInfo(AUTH_TOKEN)).doSuspendableAnswer {
                    givenLoggedOut()
                    MagicLinkAccountLookupResult.Success(ACCOUNT)
                }
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            verify(appPrefsWrapper, never()).clearJetpackSetupMagicLinkRequest()
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            assertThat(viewModel.isLinkAdmitted).isFalse
        }

    @Test
    fun `given jetpack request window expires while lookup is in flight, when lookup succeeds, then ignore as expired`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                whenever(magicLinkInterceptRepository.fetchPreFlightAccountInfo(AUTH_TOKEN)).doSuspendableAnswer {
                    whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt)
                        .thenReturn(System.currentTimeMillis() - FIFTEEN_MINUTES_MS - ONE_MINUTE_MS)
                    MagicLinkAccountLookupResult.Success(ACCOUNT)
                }
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(appPrefsWrapper, never()).clearJetpackSetupMagicLinkRequest()
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            assertThat(viewModel.isLinkAdmitted).isFalse
        }

    @Test
    fun `given pre-flight retry, when request expires before retry, then ignore as expired without lookup`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenPreFlightResult(MagicLinkAccountLookupResult.TransientError)
            }
            viewModel.handleMagicLink(AUTH_TOKEN, MagicLinkFlow.JetpackConnection, wasLinkAdmittedBeforeRestart = false)
            assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = false))
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt)
                .thenReturn(System.currentTimeMillis() - FIFTEEN_MINUTES_MS - ONE_MINUTE_MS)

            val events = viewModel.event.runAndCaptureValues {
                viewModel.onRetryClick()
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(magicLinkInterceptRepository, times(1)).fetchPreFlightAccountInfo(AUTH_TOKEN)
        }

    @Test
    fun `given wpcom token, when handling link, then ignore as logged in without pre-flight lookup`() = testBlocking {
        setup {
            givenWpComToken()
        }

        val events = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink(AUTH_TOKEN, MagicLinkFlow.JetpackConnection, wasLinkAdmittedBeforeRestart = false)
        }

        assertThat(events.last()).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
        )
        verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
        verify(magicLinkInterceptRepository, never()).isStoredWpComToken(AUTH_TOKEN)
        verifyNoInteractions(analyticsTrackerWrapper)
    }

    @Test
    fun `given site credentials without jetpack flow, when handling link, then ignore as logged in`() = testBlocking {
        setup {
            givenSiteCredentialsSession()
        }

        val events = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
        }

        assertThat(events.last()).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
        )
        verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
    }

    @Test
    fun `given logged out and matching pending login request, when handling link, then clear request and store token`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.userName)
                givenAuthTokenUpdateResult(RequestResult.ERROR)
            }

            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            inOrder(magicLinkInterceptRepository, appPrefsWrapper) {
                verify(magicLinkInterceptRepository).fetchPreFlightAccountInfo(AUTH_TOKEN)
                verify(appPrefsWrapper).clearLoginMagicLinkRequest()
                verify(magicLinkInterceptRepository).updateMagicLinkAuthToken(AUTH_TOKEN)
            }
        }

    @Test
    fun `given logged out and no pending login request, when handling link, then show account confirmation`() =
        testBlocking {
            setup {
                givenLoggedOut()
            }

            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.ConfirmAccount(ACCOUNT))
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            verify(appPrefsWrapper, never()).clearLoginMagicLinkRequest()
        }

    @Test
    fun `given logged out and expired pending login request, when handling link, then show account confirmation`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(
                    requestedAt = System.currentTimeMillis() - FIFTEEN_MINUTES_MS - ONE_MINUTE_MS,
                    account = ACCOUNT.email,
                )
            }

            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.ConfirmAccount(ACCOUNT))
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            verify(appPrefsWrapper, never()).clearLoginMagicLinkRequest()
        }

    @Test
    fun `given logged out and pending login request for another account, when handling link, then show confirmation`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = "someone.else@example.com")
            }

            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.ConfirmAccount(ACCOUNT))
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            verify(appPrefsWrapper, never()).clearLoginMagicLinkRequest()
        }

    @Test
    fun `given logged out, when token was stored by another flow during lookup, then ignore as logged in`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                whenever(magicLinkInterceptRepository.hasWpComToken()).thenReturn(false, true)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
            verify(appPrefsWrapper, never()).clearLoginMagicLinkRequest()
        }

    @Test
    fun `given logged out and invalid token, when handling link, then open login with expired message`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenPreFlightResult(MagicLinkAccountLookupResult.InvalidToken)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.OpenLogin(R.string.magic_link_ignored_expired)
            )
        }

    @Test
    fun `given confirmation shown, when approve tapped, then store token without clearing login request`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenAuthTokenUpdateResult(RequestResult.ERROR)
            }
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            viewModel.onApproveLoginClick()

            verify(magicLinkInterceptRepository).updateMagicLinkAuthToken(AUTH_TOKEN)
            verify(appPrefsWrapper, never()).clearLoginMagicLinkRequest()
        }

    @Test
    fun `given confirmation shown and user logged in meanwhile, when approve tapped, then ignore as logged in`() =
        testBlocking {
            setup {
                givenLoggedOut()
            }
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            whenever(magicLinkInterceptRepository.hasWpComToken()).thenReturn(true)

            val events = viewModel.event.runAndCaptureValues {
                viewModel.onApproveLoginClick()
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
        }

    @Test
    fun `given logged out lookup and user signs in during pre-flight, when lookup finishes, then ignore as logged in`() =
        testBlocking {
            setup {
                givenLoggedOut()
                whenever(magicLinkInterceptRepository.fetchPreFlightAccountInfo(AUTH_TOKEN)).doSuspendableAnswer {
                    whenever(magicLinkInterceptRepository.hasWpComToken()).thenReturn(true)
                    MagicLinkAccountLookupResult.Success(ACCOUNT)
                }
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            assertThat(viewModel.viewState.value).isNotInstanceOf(ViewState.ConfirmAccount::class.java)
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
        }

    @Test
    fun `given confirmation shown, when cancel tapped, then emit cancel magic link`() = testBlocking {
        setup {
            givenLoggedOut()
        }
        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

        val events = viewModel.event.runAndCaptureValues {
            viewModel.onCancelClick()
        }

        assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.CancelMagicLink)
    }

    @Test
    fun `given token store in progress, when cancel tapped, then ignore`() = testBlocking {
        val storeResult = CompletableDeferred<RequestResult>()
        setup {
            givenLoggedOut()
            givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
            whenever(magicLinkInterceptRepository.updateMagicLinkAuthToken(AUTH_TOKEN))
                .doSuspendableAnswer { storeResult.await() }
        }
        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

        val events = viewModel.event.runAndCaptureValues {
            viewModel.onCancelClick()
        }

        assertThat(viewModel.viewState.value).isEqualTo(ViewState.Loading(isCancellable = false))
        assertThat(events).isEmpty()
        storeResult.complete(RequestResult.NO_ACTION_NEEDED)
    }

    @Test
    fun `given pre-flight retry, when retry tapped, then track and run pre-flight lookup again`() = testBlocking {
        setup {
            givenLoggedOut()
            givenPreFlightResult(MagicLinkAccountLookupResult.TransientError)
        }
        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
        givenPreFlightResult(MagicLinkAccountLookupResult.Success(ACCOUNT))
        assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = false))

        viewModel.onRetryClick()

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.LOGIN_MAGIC_LINK_INTERCEPT_RETRY_TAPPED)
        verify(magicLinkInterceptRepository, times(2)).fetchPreFlightAccountInfo(AUTH_TOKEN)
        assertThat(viewModel.viewState.value).isEqualTo(ViewState.ConfirmAccount(ACCOUNT))
    }

    @Test
    fun `given post-store retry, when retry tapped, then refetch account without storing token again`() = testBlocking {
        setup {
            givenLoggedOut()
            givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
            givenAuthTokenUpdateResult(RequestResult.RETRY)
        }
        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
        given(magicLinkInterceptRepository.fetchAccountInfo()).willReturn(RequestResult.SUCCESS)

        val events = viewModel.event.runAndCaptureValues {
            viewModel.onRetryClick()
        }

        verify(analyticsTrackerWrapper).track(AnalyticsEvent.LOGIN_MAGIC_LINK_INTERCEPT_RETRY_TAPPED)
        verify(magicLinkInterceptRepository).fetchAccountInfo()
        verify(magicLinkInterceptRepository).updateMagicLinkAuthToken(AUTH_TOKEN)
        assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.OpenSitePicker)
    }

    @Test
    fun `given jetpack connection, when token is stored and fetch jetpack status succeeds, then continue setup`() =
        testBlocking {
            val jetpackStatus = JetpackStatus(
                isJetpackInstalled = true,
                jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                    siteRegistrationStatus = JetpackSiteRegistrationStatus.REGISTERED,
                    blogId = null
                )
            )
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackStatusFetchResult(
                    Result.success(FetchJetpackStatus.JetpackStatusFetchResponse.Success(jetpackStatus))
                )
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.ContinueJetpackActivation(jetpackStatus, site.url)
            )
            verify(loginAnalyticsListener).trackAnalyticsSignIn(true)
        }

    @Test
    fun `given jetpack connection, when fetch jetpack status fails, then show retry with token stored`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackStatusFetchResult(Result.failure(Exception()))
            }

            viewModel.handleMagicLink(AUTH_TOKEN, MagicLinkFlow.JetpackConnection, wasLinkAdmittedBeforeRestart = false)

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = true))
        }

    @Test
    fun `given jetpack setup post-store retry, when closing, then clear wpcom token and cancel`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackStatusFetchResult(Result.failure(Exception()))
            }
            viewModel.handleMagicLink(AUTH_TOKEN, MagicLinkFlow.JetpackConnection, wasLinkAdmittedBeforeRestart = false)
            assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = true))

            val events = viewModel.event.runAndCaptureValues {
                viewModel.onCancelClick()
            }

            assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.CancelMagicLink)
            verify(magicLinkInterceptRepository).clearWpComToken()
        }

    @Test
    fun `given logged-out post-store retry, when closing, then keep stored token and cancel`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.RETRY)
            }
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

            val events = viewModel.event.runAndCaptureValues {
                viewModel.onCancelClick()
            }

            assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.CancelMagicLink)
            verify(magicLinkInterceptRepository, never()).clearWpComToken()
        }

    @Test
    fun `given jetpack setup token store fails, when handling link, then clear token and ignore link`() =
        testBlocking {
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.ERROR)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_update_error)
            )
            verify(magicLinkInterceptRepository).clearWpComToken()
        }

    @Test
    fun `given jetpack connection, when fetching jetpack status is forbidden, then use default jetpack status`() =
        testBlocking {
            val defaultStatus = JetpackStatus(
                isJetpackInstalled = false,
                jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                    siteRegistrationStatus = JetpackSiteRegistrationStatus.NOT_REGISTERED,
                    blogId = null
                )
            )
            setup {
                givenSiteCredentialsSession()
                givenJetpackRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackStatusFetchResult(
                    Result.success(FetchJetpackStatus.JetpackStatusFetchResponse.ConnectionForbidden)
                )
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(
                    AUTH_TOKEN,
                    MagicLinkFlow.JetpackConnection,
                    wasLinkAdmittedBeforeRestart = false,
                )
            }

            assertThat(events.last()).isEqualTo(
                MagicLinkInterceptViewModel.ContinueJetpackActivation(defaultStatus, site.url)
            )
        }

    @Test
    fun `given wpcom login, when token is stored and account is fetched, then open site picker and track sign in`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            }

            assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.OpenSitePicker)
            verify(loginAnalyticsListener).trackAnalyticsSignIn(true)
        }

    @Test
    fun `given token store fails, when handling link, then open login with update error message`() = testBlocking {
        setup {
            givenLoggedOut()
            givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
            givenAuthTokenUpdateResult(RequestResult.ERROR)
        }

        val events = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
        }

        assertThat(events.last()).isEqualTo(MagicLinkInterceptViewModel.OpenLogin(R.string.magic_link_update_error))
    }

    @Test
    fun `given token stored and account fetch needs retry, when handling link, then show post-store retry`() =
        testBlocking {
            setup {
                givenLoggedOut()
                givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
                givenAuthTokenUpdateResult(RequestResult.RETRY)
            }

            val events = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
            }

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = true))
            assertThat(events).isEmpty()
        }

    @Test
    fun `given restored screen and stored token matches, when handling link, then show post-store retry`() =
        testBlocking {
            setup {
                givenWpComToken()
                given(magicLinkInterceptRepository.isStoredWpComToken(AUTH_TOKEN)).willReturn(true)
            }

            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = true)

            assertThat(viewModel.viewState.value).isEqualTo(ViewState.Retry(isTokenStored = true))
            assertThat(viewModel.isLinkAdmitted).isTrue()
            verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(AUTH_TOKEN)
        }

    @Test
    fun `given restored screen and stored token differs, when handling link, then run normal checks`() = testBlocking {
        setup {
            givenWpComToken()
            given(magicLinkInterceptRepository.isStoredWpComToken(AUTH_TOKEN)).willReturn(false)
        }

        val events = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = true)
        }

        assertThat(events.last()).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
        )
        verify(magicLinkInterceptRepository, never()).fetchPreFlightAccountInfo(AUTH_TOKEN)
    }

    @Test
    fun `when link is handled twice by the same view model, then store token once`() = testBlocking {
        setup {
            givenLoggedOut()
            givenLoginRequest(requestedAt = recentTimestamp(), account = ACCOUNT.email)
            givenAuthTokenUpdateResult(RequestResult.ERROR)
        }

        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)
        viewModel.handleMagicLink(AUTH_TOKEN, flow = null, wasLinkAdmittedBeforeRestart = false)

        verify(magicLinkInterceptRepository).updateMagicLinkAuthToken(AUTH_TOKEN)
    }

    private fun givenSiteCredentialsSession() {
        whenever(selectedSite.connectionType).thenReturn(SiteConnectionType.ApplicationPasswords)
    }

    private fun givenLoggedOut() {
        whenever(selectedSite.connectionType).thenReturn(null)
        whenever(magicLinkInterceptRepository.hasWpComToken()).thenReturn(false)
    }

    private fun givenWpComToken() {
        whenever(magicLinkInterceptRepository.hasWpComToken()).thenReturn(true)
    }

    private fun givenJetpackRequest(requestedAt: Long, account: String) {
        whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt).thenReturn(requestedAt)
        whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAccount).thenReturn(account)
    }

    private fun givenLoginRequest(requestedAt: Long, account: String) {
        whenever(appPrefsWrapper.loginMagicLinkRequestedAt).thenReturn(requestedAt)
        whenever(appPrefsWrapper.loginMagicLinkRequestedAccount).thenReturn(account)
    }

    private suspend fun givenPreFlightResult(result: MagicLinkAccountLookupResult) {
        given(magicLinkInterceptRepository.fetchPreFlightAccountInfo(AUTH_TOKEN)).willReturn(result)
    }

    private suspend fun givenAuthTokenUpdateResult(result: RequestResult) {
        given(magicLinkInterceptRepository.updateMagicLinkAuthToken(AUTH_TOKEN)).willReturn(result)
    }

    private suspend fun givenJetpackStatusFetchResult(result: Result<FetchJetpackStatus.JetpackStatusFetchResponse>) {
        given(fetchJetpackStatus.invoke(site, useApplicationPasswords = true)).willReturn(result)
    }

    private fun recentTimestamp() = System.currentTimeMillis() - ONE_MINUTE_MS

    private companion object {
        const val AUTH_TOKEN = "authToken"
        const val ONE_MINUTE_MS = 60 * 1000L
        const val FIFTEEN_MINUTES_MS = 15 * 60 * 1000L
        val ACCOUNT = MagicLinkAccountInfo(
            displayName = "Jane Doe",
            userName = "janedoe",
            email = "jane@example.com",
            avatarUrl = "",
        )
    }
}
