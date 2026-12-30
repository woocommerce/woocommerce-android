package com.woocommerce.android.ui.login

import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.VolleyError
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.given
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.model.AccountModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.account.AccountRestClient.AccountRestPayload
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import org.wordpress.android.fluxc.store.AccountStore
import org.wordpress.android.fluxc.store.WooCommerceStore
import org.wordpress.android.login.LoginAnalyticsListener
import java.util.function.Consumer

class MagicLinkInterceptRepositoryTest {
    private val dispatcher: Dispatcher = mock()
    private val accountStore: AccountStore = mock()
    private val accessToken: AccessToken = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val loginAnalyticsListener: LoginAnalyticsListener = mock()
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()

    private val repository = MagicLinkInterceptRepository(
        dispatcher = dispatcher,
        accountStore = accountStore,
        accessToken = accessToken,
        wooCommerceStore = wooCommerceStore,
        loginAnalyticsListener = loginAnalyticsListener,
        analyticsTrackerWrapper = analyticsTrackerWrapper,
    )

    @Test
    fun `given no stored token, when checking link token, then return false`() {
        given(accountStore.hasAccessToken()).willReturn(false)

        val result = repository.isStoredWpComToken("")

        assertThat(result).isFalse()
        verify(accountStore, never()).accessToken
    }

    @Test
    fun `given stored token matches link token, when checking, then return true`() {
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.accessToken).willReturn("token")

        val result = repository.isStoredWpComToken("token")

        assertThat(result).isTrue()
    }

    @Test
    fun `given stored token differs from link token, when checking, then return false`() {
        given(accountStore.hasAccessToken()).willReturn(true)
        given(accountStore.accessToken).willReturn("stored-token")

        val result = repository.isStoredWpComToken("link-token")

        assertThat(result).isFalse()
    }

    @Test
    fun `given account with email, when fetching pre-flight info, then return trimmed account info`() = runBlocking<Unit> {
        givenFetchAccountReturns(accountPayload())

        val result = repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

        assertThat(result).isEqualTo(
            MagicLinkAccountLookupResult.Success(
                MagicLinkAccountInfo(
                    displayName = "Jane & Doe",
                    userName = "janedoe",
                    email = "jane@example.com",
                    avatarUrl = "https://example.com/a.png",
                )
            )
        )
        verify(dispatcher, never()).dispatch(any())
    }

    @Test
    fun `given account without email or username, when fetching pre-flight info, then transient error`() =
        runBlocking<Unit> {
            givenFetchAccountReturns(accountPayload(userName = " ", email = ""))

            val result = repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

            assertThat(result).isEqualTo(MagicLinkAccountLookupResult.TransientError)
        }

    @Test
    fun `given HTTP 401, when fetching pre-flight info, then invalid token`() = runBlocking<Unit> {
        givenFetchAccountReturns(errorPayload(statusCode = 401))

        val result = repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

        assertThat(result).isEqualTo(MagicLinkAccountLookupResult.InvalidToken)
    }

    @Test
    fun `given invalid_token api error on HTTP 400, when fetching pre-flight info, then invalid token`() =
        runBlocking<Unit> {
            givenFetchAccountReturns(errorPayload(statusCode = 400, apiError = "invalid_token"))

            val result = repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

            assertThat(result).isEqualTo(MagicLinkAccountLookupResult.InvalidToken)
        }

    @Test
    fun `given HTTP 500, when fetching pre-flight info, then transient error`() = runBlocking<Unit> {
        givenFetchAccountReturns(errorPayload(statusCode = 500))

        val result = repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

        assertThat(result).isEqualTo(MagicLinkAccountLookupResult.TransientError)
    }

    @Test
    fun `given invalid token error, when fetching pre-flight info, then track the failure with the api error`() =
        runBlocking<Unit> {
            givenFetchAccountReturns(errorPayload(statusCode = 400, apiError = "invalid_token"))

            repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

            verify(analyticsTrackerWrapper).track(
                stat = AnalyticsEvent.LOGIN_MAGIC_LINK_FETCH_ACCOUNT_FAILED,
                errorContext = "MagicLinkInterceptRepository",
                errorType = "invalid_token",
                errorDescription = "message"
            )
        }

    @Test
    fun `given connection error, when fetching pre-flight info, then track the failure with the network error type`() =
        runBlocking<Unit> {
            givenFetchAccountReturns(errorPayload())

            repository.fetchPreFlightAccountInfo(AUTH_TOKEN)

            verify(analyticsTrackerWrapper).track(
                stat = AnalyticsEvent.LOGIN_MAGIC_LINK_FETCH_ACCOUNT_FAILED,
                errorContext = "MagicLinkInterceptRepository",
                errorType = "NETWORK_ERROR",
                errorDescription = "message"
            )
        }

    @Test
    fun `given blank or invalid-header token, when fetching pre-flight info, then invalid token without account lookup`() =
        runBlocking<Unit> {
            listOf("", "bad\ntoken").forEach { token ->
                val result = repository.fetchPreFlightAccountInfo(token)

                assertThat(result).isEqualTo(MagicLinkAccountLookupResult.InvalidToken)
            }
            verify(accountStore, never()).fetchAccount(any(), any())
        }

    @Test
    fun `given pending lookup, when the caller is cancelled, then the volley request is cancelled`() {
        val request: Request<*> = mock()
        whenever(accountStore.fetchAccount(any(), any())).thenReturn(request)

        runBlocking<Unit> {
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                repository.fetchPreFlightAccountInfo(AUTH_TOKEN)
            }
            job.cancel()
            job.join()
        }

        verify(request).cancel()
    }

    private fun givenFetchAccountReturns(payload: AccountRestPayload) {
        whenever(accountStore.fetchAccount(any(), any())).doAnswer { invocation ->
            @Suppress("UNCHECKED_CAST")
            (invocation.arguments[1] as Consumer<AccountRestPayload>).accept(payload)
            mock<Request<*>>()
        }
    }

    private fun accountPayload(
        userName: String = " janedoe ",
        email: String = " jane@example.com ",
    ) = AccountRestPayload(
        AccountModel().apply {
            displayName = " Jane & Doe "
            this.userName = userName
            this.email = email
            avatarUrl = " https://example.com/a.png "
        },
        null,
    )

    private fun errorPayload(statusCode: Int? = null, apiError: String = ""): AccountRestPayload {
        val volleyError = statusCode?.let { VolleyError(NetworkResponse(it, ByteArray(0), false, 0L, emptyList())) }
            ?: VolleyError("network")
        val error = WPComGsonNetworkError(BaseNetworkError(GenericErrorType.NETWORK_ERROR, "message", volleyError))
        error.apiError = apiError
        return AccountRestPayload(null, error)
    }

    private companion object {
        const val AUTH_TOKEN = "auth-token"
    }
}
