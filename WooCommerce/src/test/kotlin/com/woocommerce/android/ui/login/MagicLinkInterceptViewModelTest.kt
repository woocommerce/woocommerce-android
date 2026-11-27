package com.woocommerce.android.ui.login

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.R
import com.woocommerce.android.model.JetpackConnectionStatus
import com.woocommerce.android.model.JetpackSiteRegistrationStatus
import com.woocommerce.android.model.JetpackStatus
import com.woocommerce.android.model.RequestResult
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.tools.SiteConnectionType
import com.woocommerce.android.ui.jetpack.FetchJetpackStatus
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.given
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
    private val magicLinkInterceptRepository: MagicLinkInterceptRepository = mock()
    private val appPrefsWrapper: AppPrefsWrapper = mock()
    private val selectedSite: SelectedSite = mock {
        on { get() } doReturn site
    }
    private val fetchJetpackStatus: FetchJetpackStatus = mock()
    private val loginAnalyticsListener: LoginAnalyticsListener = mock()

    private lateinit var viewModel: MagicLinkInterceptViewModel

    suspend fun setup(prepareMocks: suspend () -> Unit = {}) {
        prepareMocks()

        viewModel = MagicLinkInterceptViewModel(
            savedState = SavedStateHandle(),
            magicLinkInterceptRepository = magicLinkInterceptRepository,
            appPrefsWrapper = appPrefsWrapper,
            selectedSite = selectedSite,
            fetchJetpackStatus = fetchJetpackStatus,
            loginAnalyticsListener = loginAnalyticsListener
        )
    }

    @Test
    fun `given jetpack connection, when account info is fetched, then fetch jetpack status`() = testBlocking {
        setup {
            givenAuthTokenUpdateResult(RequestResult.SUCCESS)
            givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            givenJetpackStatusFetchResult(
                Result.success(
                    FetchJetpackStatus.JetpackStatusFetchResponse.Success(
                        JetpackStatus(
                            isJetpackInstalled = true,
                            jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                                siteRegistrationStatus = JetpackSiteRegistrationStatus.UNKNOWN,
                                blogId = null
                            )
                        )
                    )
                )
            )
        }

        viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)

        verify(fetchJetpackStatus).invoke(site, useApplicationPasswords = true)
        verify(appPrefsWrapper).removeJetpackSetupMagicLinkRequestedAt()
    }

    @Test
    fun `given jetpack connection, when fetching jetpack status succeeds, then continue jetpack setup`() =
        testBlocking {
            val jetpackStatus = JetpackStatus(
                isJetpackInstalled = true,
                jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                    siteRegistrationStatus = JetpackSiteRegistrationStatus.REGISTERED,
                    blogId = null
                )
            )
            setup {
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackStatusFetchResult(
                    Result.success(FetchJetpackStatus.JetpackStatusFetchResponse.Success(jetpackStatus))
                )
            }

            val event = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)
            }.last()

            assertThat(event).isEqualTo(MagicLinkInterceptViewModel.ContinueJetpackActivation(jetpackStatus, site.url))
            verify(appPrefsWrapper).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `given jetpack connection, when fetching jetpack status fails, then show error message`() =
        testBlocking {
            setup {
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackStatusFetchResult(Result.failure(Exception()))
            }

            val event = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)
            }.last()

            assertThat(event).isEqualTo(MultiLiveEvent.Event.ShowSnackbar(R.string.magic_link_fetch_account_error))
            verify(appPrefsWrapper).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `given jetpack connection, when fetching jetpack status is forbidden, then use default value for jetpack setup`() =
        testBlocking {
            setup {
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackStatusFetchResult(
                    Result.success(FetchJetpackStatus.JetpackStatusFetchResponse.ConnectionForbidden)
                )
            }

            val event = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)
            }.last()

            assertThat(event).isEqualTo(
                MagicLinkInterceptViewModel.ContinueJetpackActivation(
                    JetpackStatus(
                        isJetpackInstalled = false,
                        jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                            siteRegistrationStatus = JetpackSiteRegistrationStatus.NOT_REGISTERED,
                            blogId = null
                        )
                    ),
                    site.url
                )
            )
            verify(appPrefsWrapper).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `given magic link succeeds, when handling magic link, then track signed in as wpcom`() = testBlocking {
        setup {
            givenAuthTokenUpdateResult(RequestResult.SUCCESS)
        }

        viewModel.handleMagicLink("authToken", flow = null)

        verify(loginAnalyticsListener).trackAnalyticsSignIn(true)
    }

    @Test
    fun `given magic link fails, when handling magic link, then do not track signed in`() = testBlocking {
        setup {
            givenAuthTokenUpdateResult(RequestResult.ERROR)
        }

        viewModel.handleMagicLink("authToken", flow = null)

        verifyNoInteractions(loginAnalyticsListener)
    }

    @Test
    fun `given wpcom token, when handling link, then ignore even with recent jetpack request`() = testBlocking {
        setup {
            given(magicLinkInterceptRepository.hasWpComToken()).willReturn(true)
            givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
        }

        val event = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)
        }.last()

        assertThat(event).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
        )
        verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
        verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()
    }

    @Test
    fun `given wpcom token, when regular link is handled, then ignore with logged in message`() = testBlocking {
        setup {
            given(magicLinkInterceptRepository.hasWpComToken()).willReturn(true)
        }

        val event = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink("authToken", flow = null)
        }.last()

        assertThat(event).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
        )
        verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
    }

    @Test
    fun `given site credentials and no request, when handling jetpack setup link, then ignore with expired message`() =
        testBlocking {
        setup {
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
        }

        val event = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)
        }.last()

        assertThat(event).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
        )
        verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
    }

    @Test
    fun `given site credentials and expired request, when handling jetpack setup link, then ignore with expired message`() =
        testBlocking {
        setup {
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            givenJetpackSetupRequestAt(System.currentTimeMillis() - 16 * ONE_MINUTE_MS)
        }

        val event = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)
        }.last()

        assertThat(event).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
        )
        verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
    }

    @Test
    fun `given site credentials and future request, when handling jetpack setup link, then ignore with expired message`() =
        testBlocking {
        setup {
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            givenJetpackSetupRequestAt(System.currentTimeMillis() + ONE_MINUTE_MS)
        }

        val event = viewModel.event.runAndCaptureValues {
            viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)
        }.last()

        assertThat(event).isEqualTo(
            MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
        )
        verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
    }

    @Test
    fun `given logged out, when handling link, then update token and leave request timestamp untouched`() = testBlocking {
        setup {
            givenAuthTokenUpdateResult(RequestResult.SUCCESS)
        }

        viewModel.handleMagicLink("authToken", flow = null)

        verify(magicLinkInterceptRepository).updateMagicLinkAuthToken("authToken")
        verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()
    }

    @Test
    fun `given logged out, when handling jetpack setup link without a request, then update token and leave request timestamp untouched`() =
        testBlocking {
            setup {
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
            }

            viewModel.handleMagicLink("authToken", MagicLinkFlow.JetpackConnection)

            verify(magicLinkInterceptRepository).updateMagicLinkAuthToken("authToken")
            verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `given wpcom token and site credentials with recent jetpack request, when handling link, then update token`() =
        testBlocking {
            setup {
                lenient().doReturn(true).whenever(magicLinkInterceptRepository).hasWpComToken()
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
                givenAuthTokenUpdateResult(RequestResult.SUCCESS)
            }

            viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)

            verify(magicLinkInterceptRepository).updateMagicLinkAuthToken("authToken")
        }

    @Test
    fun `given wpcom token and site credentials, when regular link is handled, then ignore and keep request`() =
        testBlocking {
            setup {
                lenient().doReturn(true).whenever(magicLinkInterceptRepository).hasWpComToken()
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - ONE_MINUTE_MS)
            }

            val event = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", flow = null)
            }.last()

            assertThat(event).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
            verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `given wpcom token and site credentials, when expired jetpack link is handled, then show expired message`() =
        testBlocking {
            setup {
                lenient().doReturn(true).whenever(magicLinkInterceptRepository).hasWpComToken()
                given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
                givenJetpackSetupRequestAt(System.currentTimeMillis() - 16 * ONE_MINUTE_MS)
            }

            val event = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)
            }.last()

            assertThat(event).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_expired)
            )
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
            verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()
        }

    @Test
    fun `when link is handled twice by the same view model, then update token once`() = testBlocking {
        setup {
            givenAuthTokenUpdateResult(RequestResult.SUCCESS)
        }

        viewModel.handleMagicLink("authToken", flow = null)
        viewModel.handleMagicLink("authToken", flow = null)

        verify(magicLinkInterceptRepository, times(1)).updateMagicLinkAuthToken("authToken")
    }

    @Test
    fun `given site credentials, when regular link then jetpack setup link are handled, then only setup link is admitted`() =
        testBlocking {
            val initialTimestamp = System.currentTimeMillis() - ONE_MINUTE_MS
            var timestamp = initialTimestamp
            whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt).thenAnswer { timestamp }
            doAnswer { timestamp = 0L }
                .whenever(appPrefsWrapper).removeJetpackSetupMagicLinkRequestedAt()
            given(selectedSite.connectionType).willReturn(SiteConnectionType.ApplicationPasswords)
            givenAuthTokenUpdateResult(RequestResult.SUCCESS)
            givenJetpackStatusFetchResult(
                Result.success(
                    FetchJetpackStatus.JetpackStatusFetchResponse.Success(
                        JetpackStatus(
                            isJetpackInstalled = true,
                            jetpackConnectionStatus = JetpackConnectionStatus.AccountNotConnected(
                                siteRegistrationStatus = JetpackSiteRegistrationStatus.UNKNOWN,
                                blogId = null
                            )
                        )
                    )
                )
            )
            setup()

            val regularEvent = viewModel.event.runAndCaptureValues {
                viewModel.handleMagicLink("authToken", flow = null)
            }.last()

            assertThat(regularEvent).isEqualTo(
                MagicLinkInterceptViewModel.IgnoreMagicLink(R.string.magic_link_ignored_logged_in)
            )
            verify(magicLinkInterceptRepository, never()).updateMagicLinkAuthToken(any())
            assertThat(timestamp).isEqualTo(initialTimestamp)
            verify(appPrefsWrapper, never()).removeJetpackSetupMagicLinkRequestedAt()

            setup()

            viewModel.handleMagicLink("authToken", flow = MagicLinkFlow.JetpackConnection)

            verify(magicLinkInterceptRepository).updateMagicLinkAuthToken("authToken")
            assertThat(timestamp).isEqualTo(0L)
        }

    private suspend fun givenAuthTokenUpdateResult(result: RequestResult) {
        given(magicLinkInterceptRepository.updateMagicLinkAuthToken("authToken")).willReturn(result)
    }

    private suspend fun givenJetpackStatusFetchResult(result: Result<FetchJetpackStatus.JetpackStatusFetchResponse>) {
        given(fetchJetpackStatus.invoke(site, useApplicationPasswords = true)).willReturn(result)
    }

    private fun givenJetpackSetupRequestAt(timestamp: Long) {
        whenever(appPrefsWrapper.jetpackSetupMagicLinkRequestedAt).thenReturn(timestamp)
    }

    private companion object {
        const val ONE_MINUTE_MS = 60 * 1000L
    }
}
