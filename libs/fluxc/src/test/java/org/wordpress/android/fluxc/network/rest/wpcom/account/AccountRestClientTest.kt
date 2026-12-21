package org.wordpress.android.fluxc.network.rest.wpcom.account

import androidx.test.core.app.ApplicationProvider
import com.android.volley.RequestQueue
import com.android.volley.VolleyError
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.UserAgent
import org.wordpress.android.fluxc.network.rest.GsonRequest.ResponseListener
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComErrorListener
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.account.AccountRestClient.AccountRestPayload
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AppSecrets

@Suppress("UnitTestNamingRule")
@RunWith(RobolectricTestRunner::class)
class AccountRestClientTest {
    private val dispatcher: Dispatcher = mock()
    private val requestQueue: RequestQueue = mock()
    private val accessToken: AccessToken = mock()
    private val appSecrets: AppSecrets = mock()
    private val userAgent: UserAgent = mock()
    private val wpComRequest: WPComGsonRequest<AccountResponse> = mock()

    private val restClient = AccountRestClient(
        ApplicationProvider.getApplicationContext(),
        dispatcher,
        requestQueue,
        appSecrets,
        accessToken,
        userAgent,
    )

    @Test
    fun `given successful me response, when fetching account, then callback gets mapped account and nothing is dispatched`() {
        whenever(requestQueue.add(wpComRequest)).thenReturn(wpComRequest)
        val payloads = mutableListOf<AccountRestPayload>()

        mockStatic(WPComGsonRequest::class.java).use { wpComRequests ->
            val captured = captureBuildGetRequest(wpComRequests)

            val request = restClient.fetchAccount("token") { payloads.add(it) }

            assertThat(request).isSameAs(wpComRequest)
            assertThat(captured.url).isEqualTo("https://public-api.wordpress.com/rest/v1.1/me/")
            requireNotNull(captured.responseListener).onResponse(
                AccountResponse().apply {
                    ID = 42L
                    display_name = "Jane &amp; Doe"
                    username = "janedoe"
                    email = "jane@example.com"
                    avatar_URL = "https://example.com/a.png"
                },
                emptyList(),
            )
        }

        val payload = payloads.single()
        assertThat(payload.isError()).isFalse()
        assertThat(payload.account.userId).isEqualTo(42L)
        assertThat(payload.account.displayName).isEqualTo("Jane & Doe")
        assertThat(payload.account.userName).isEqualTo("janedoe")
        assertThat(payload.account.email).isEqualTo("jane@example.com")
        assertThat(payload.account.avatarUrl).isEqualTo("https://example.com/a.png")
        verify(wpComRequest).disableRetries()
        verify(wpComRequest).setAccessToken("token")
        verifyNoInteractions(dispatcher)
        verifyNoInteractions(accessToken)
    }

    @Test
    fun `given error response, when fetching account, then callback gets the error and nothing is dispatched`() {
        whenever(requestQueue.add(wpComRequest)).thenReturn(wpComRequest)
        val payloads = mutableListOf<AccountRestPayload>()
        val error = WPComGsonNetworkError(
            BaseNetworkError(GenericErrorType.NETWORK_ERROR, "message", VolleyError("network"))
        )

        mockStatic(WPComGsonRequest::class.java).use { wpComRequests ->
            val captured = captureBuildGetRequest(wpComRequests)
            restClient.fetchAccount("token") { payloads.add(it) }

            requireNotNull(captured.errorListener).onErrorResponse(error)
        }

        val payload = payloads.single()
        assertThat(payload.isError()).isTrue()
        assertThat(payload.error).isSameAs(error)
        assertThat(payload.account).isNull()
        verifyNoInteractions(dispatcher)
    }

    private class CapturedRequest {
        var url: String? = null
        var responseListener: ResponseListener<AccountResponse>? = null
        var errorListener: WPComErrorListener? = null
    }

    @Suppress("UNCHECKED_CAST")
    private fun captureBuildGetRequest(wpComRequests: MockedStatic<WPComGsonRequest<*>>): CapturedRequest {
        val captured = CapturedRequest()
        wpComRequests.`when`<WPComGsonRequest<AccountResponse>> {
            WPComGsonRequest.buildGetRequest(any(), anyOrNull(), eq(AccountResponse::class.java), any(), any())
        }.thenAnswer { invocation ->
            captured.url = invocation.arguments[0] as String
            captured.responseListener = invocation.arguments[3] as ResponseListener<AccountResponse>
            captured.errorListener = invocation.arguments[4] as WPComErrorListener
            wpComRequest
        }
        return captured
    }
}
