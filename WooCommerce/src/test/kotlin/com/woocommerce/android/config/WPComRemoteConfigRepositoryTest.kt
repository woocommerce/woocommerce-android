package com.woocommerce.android.config

import com.android.volley.NetworkResponse
import com.android.volley.NoConnectionError
import com.android.volley.ParseError
import com.android.volley.VolleyError
import com.google.gson.Gson
import com.google.gson.JsonPrimitive
import com.google.gson.reflect.TypeToken
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.util.BuildConfigWrapper
import com.woocommerce.android.util.UnitTestUtils.jsonFileToString
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.Mockito.lenient
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.MobileConfigRestClient
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.MobileConfigRestClient.RemoteConfigResponse
import org.wordpress.android.fluxc.utils.CurrentTimeProvider
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class WPComRemoteConfigRepositoryTest : BaseUnitTest() {
    private val restClient: MobileConfigRestClient = mock()
    private var savedConfig = ""
    private var versionName = VERSION_NAME
    private val appPrefsWrapper: AppPrefsWrapper = mock {
        lenient().doAnswer { savedConfig }.whenever(it).remoteConfigSavedConfig
        lenient().doAnswer { invocation -> savedConfig = invocation.getArgument(0) }
            .whenever(it).remoteConfigSavedConfig = any()
        lenient().doAnswer { overrides }.whenever(it).remoteConfigOverrides
        lenient().doAnswer { invocation -> overrides = invocation.getArgument(0) }
            .whenever(it).remoteConfigOverrides = any()
    }
    private var overrides = ""
    private var isDebug = true
    private val buildConfigWrapper: BuildConfigWrapper = mock {
        lenient().doReturn(IDENTIFIER).whenever(it).applicationId
        lenient().doAnswer { versionName }.whenever(it).versionName
        lenient().doAnswer { isDebug }.whenever(it).debug
    }
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper = mock()
    private var now = NOW
    private val currentTimeProvider: CurrentTimeProvider = mock {
        lenient().doAnswer { Date(now) }.whenever(it).currentDate()
    }

    // Values

    @Test
    fun `given nothing fetched or saved, when reading a key, then its default is used without waiting for network`() =
        testBlocking {
            val sut = createSut()

            assertThat(sut.value(KEY)).isEqualTo(KEY.defaultValue)
            verify(restClient, never()).fetchConfig(any(), any())
        }

    @Test
    fun `given the shared test response, when fetched through the rest client, then only values fitting the contract are used`() =
        testBlocking {
            val requestBuilder: WPComGsonRequestBuilder = mock()
            val response = Gson().fromJson(
                "remote-config/shared-test-response.json".jsonFileToString(),
                RemoteConfigResponse::class.java
            )
            whenever(
                requestBuilder.syncGetRequest(
                    any(), any(), any(), eq(RemoteConfigResponse::class.java), any(), any(), any(), anyOrNull(), any()
                )
            ).thenReturn(Response.Success(response, emptyList()))
            val sut = WPComRemoteConfigRepository(
                MobileConfigRestClient(requestBuilder, mock(), null, mock(), mock(), mock()),
                appPrefsWrapper,
                buildConfigWrapper,
                analyticsTrackerWrapper,
                currentTimeProvider
            )

            sut.refresh()

            assertThat(sut.value(ContractKeys.knownString)).isEqualTo("11.0")
            assertThat(sut.value(ContractKeys.knownInt)).isEqualTo(5)
            assertThat(sut.value(ContractKeys.knownDouble)).isEqualTo(1.0)
            assertThat(sut.value(ContractKeys.knownBool)).isTrue()
            assertThat(sut.value(ContractKeys.intGivenWholeFloat)).isEqualTo(5)
            ContractKeys.fallingBack.forEach { assertThat(sut.value(it)).isEqualTo(it.defaultValue) }
        }

    // Layers

    @Test
    fun `given override, fetched and default, when reading, then override beats fetched beats default`() =
        testBlocking {
            overrides = """{"known_string": "override"}"""
            givenFetchReturns(successResponse("""{"known_string": "fetched", "known_int": 5}"""))
            val sut = createSut()

            sut.refresh()

            assertThat(sut.value(ContractKeys.knownString)).isEqualTo("override")
            assertThat(sut.value(ContractKeys.knownInt)).isEqualTo(5)
            assertThat(sut.value(ContractKeys.knownBool)).isEqualTo(ContractKeys.knownBool.defaultValue)
        }

    @Test
    fun `given an override of the wrong type, when reading, then it is skipped and the fetched value is used`() =
        testBlocking {
            overrides = """{"known_int": "7"}"""
            givenFetchReturns(successResponse("""{"known_int": 5}"""))
            val sut = createSut()

            sut.refresh()

            assertThat(sut.value(ContractKeys.knownInt)).isEqualTo(5)
        }

    @Test
    fun `given a fetched value of the wrong type, when reading, then the default is used`() = testBlocking {
        givenFetchReturns(successResponse("""{"known_int": "5"}"""))
        val sut = createSut()

        sut.refresh()

        assertThat(sut.value(ContractKeys.knownInt)).isEqualTo(ContractKeys.knownInt.defaultValue)
    }

    // Refresh

    @Test
    fun `when refreshing, then the real app identifier and version are sent so the server picks the right app`() =
        testBlocking {
            givenFetchReturns(successResponse("{}"))

            createSut().refresh()

            verify(restClient).fetchConfig(IDENTIFIER, VERSION_NAME)
        }

    @Test
    fun `given fetch succeeds, when refreshing, then values use the fetched config immediately`() = testBlocking {
        val sut = createSut()
        givenFetchSucceeds()

        val failure = sut.refresh()

        assertThat(failure).isNull()
        assertThat(sut.value(KEY)).isEqualTo("11.0")
    }

    @Test
    fun `given fetch fails, when refreshing, then last values are kept so a bad network never resets config`() =
        testBlocking {
            val sut = createSut()
            givenFetchSucceeds()
            sut.refresh()
            givenFetchReturns(Response.Error(networkError(GenericErrorType.SERVER_ERROR, statusCode = 500)))

            sut.refresh(force = true)

            assertThat(sut.value(KEY)).isEqualTo("11.0")
        }

    @Test
    fun `given a success omits a key, when refreshing, then that key goes back to its default so the server can retract it`() =
        testBlocking {
            val sut = createSut()
            givenFetchSucceeds()
            sut.refresh()
            givenFetchReturns(successResponse("{}"))

            sut.refresh(force = true)

            assertThat(sut.value(KEY)).isEqualTo(KEY.defaultValue)
        }

    @Test
    fun `given a fetch is running, when refreshing again, then it is ignored so only one request runs`() = testBlocking {
        val sut = createSut()
        val pending = CompletableDeferred<Response<Map<String, JsonPrimitive>>>()
        whenever(restClient.fetchConfig(any(), any())).doSuspendableAnswer { pending.await() }
        val first = launch { sut.refresh() }

        val second = sut.refresh()
        pending.complete(successResponse())
        first.join()

        assertThat(second).isNull()
        verify(restClient, times(1)).fetchConfig(any(), any())
        assertThat(sut.value(KEY)).isEqualTo("11.0")
    }

    // Throttle

    @Test
    fun `given a success under five minutes ago, when refreshing, then the network is skipped`() = testBlocking {
        val sut = createSut()
        givenFetchSucceeds()
        sut.refresh()
        now += FIVE_MINUTES - 1

        val failure = sut.refresh()

        assertThat(failure).isNull()
        verify(restClient, times(1)).fetchConfig(any(), any())
    }

    @Test
    fun `given a success five minutes ago, when refreshing, then it fetches again`() = testBlocking {
        val sut = createSut()
        givenFetchSucceeds()
        sut.refresh()
        now += FIVE_MINUTES

        sut.refresh()

        verify(restClient, times(2)).fetchConfig(any(), any())
    }

    @Test
    fun `given the last fetch failed, when refreshing right after, then it fetches so a failure never delays a retry`() =
        testBlocking {
            val sut = createSut()
            givenFetchReturns(Response.Error(networkError(GenericErrorType.SERVER_ERROR, statusCode = 500)))
            sut.refresh()

            sut.refresh()

            verify(restClient, times(2)).fetchConfig(any(), any())
        }

    @Test
    fun `given a success under five minutes ago, when refreshing with force, then it fetches for Fetch now`() =
        testBlocking {
            val sut = createSut()
            givenFetchSucceeds()
            sut.refresh()

            sut.refresh(force = true)

            verify(restClient, times(2)).fetchConfig(any(), any())
        }

    @Test
    fun `given the clock was set back since the last success, when refreshing, then it fetches`() = testBlocking {
        val sut = createSut()
        givenFetchSucceeds()
        sut.refresh()
        now -= 1

        sut.refresh()

        verify(restClient, times(2)).fetchConfig(any(), any())
    }

    @Test
    fun `given each failure kind, when refreshing, then the reason is returned so failures can be tracked`() =
        testBlocking {
            val cases = listOf(
                networkError(apiError = "unknown_identifier", statusCode = 400) to
                    RemoteConfigFetchFailure.UnknownIdentifier,
                networkError(apiError = "rest_no_route", statusCode = 404) to
                    RemoteConfigFetchFailure.ApiError("rest_no_route"),
                networkError(GenericErrorType.SERVER_ERROR, statusCode = 500) to
                    RemoteConfigFetchFailure.HttpStatus(500),
                WPComGsonNetworkError(BaseNetworkError(GenericErrorType.PARSE_ERROR, ParseError())) to
                    RemoteConfigFetchFailure.Decoding,
                WPComGsonNetworkError(BaseNetworkError(GenericErrorType.NO_CONNECTION, NoConnectionError())) to
                    RemoteConfigFetchFailure.Other,
            )
            cases.forEach { (error, expected) ->
                givenFetchReturns(Response.Error(error))
                val sut = createSut()

                val failure = sut.refresh()

                assertThat(failure).isEqualTo(expected)
                assertThat(sut.value(KEY)).isEqualTo(KEY.defaultValue)
            }
        }

    @Test
    fun `given each trackable failure, when refreshing, then it is tracked with the same shape as iOS`() = testBlocking {
        val cases = listOf(
            networkError(apiError = "unknown_identifier", statusCode = 400) to
                mapOf("reason" to "unknown_identifier"),
            networkError(apiError = "rest_no_route", statusCode = 404) to
                mapOf("reason" to "api_error", "code" to "rest_no_route"),
            networkError(GenericErrorType.SERVER_ERROR, statusCode = 500) to
                mapOf("reason" to "http_status", "status_code" to 500),
            WPComGsonNetworkError(BaseNetworkError(GenericErrorType.PARSE_ERROR, ParseError())) to
                mapOf("reason" to "decoding"),
        )
        cases.forEach { (error, properties) ->
            givenFetchReturns(Response.Error(error))

            createSut().refresh()

            verify(analyticsTrackerWrapper).track(AnalyticsEvent.REMOTE_CONFIG_FETCH_FAILED, properties)
        }
    }

    @Test
    fun `given a connectivity failure, when refreshing, then nothing is tracked as it is not actionable`() =
        testBlocking {
            givenFetchReturns(
                Response.Error(
                    WPComGsonNetworkError(BaseNetworkError(GenericErrorType.NO_CONNECTION, NoConnectionError()))
                )
            )

            createSut().refresh()

            verify(analyticsTrackerWrapper, never()).track(any(), any<Map<String, *>>())
        }

    @Test
    fun `given fetch succeeds, when refreshing, then nothing is tracked`() = testBlocking {
        givenFetchSucceeds()

        createSut().refresh()

        verify(analyticsTrackerWrapper, never()).track(any(), any<Map<String, *>>())
    }

    // Overrides

    @Test
    fun `given an override in a debug build, when created, then values use it so Developer Options take effect`() {
        overrides = """{"push_notifications_min_woo_version": "12.0"}"""

        val sut = createSut()

        assertThat(sut.value(KEY)).isEqualTo("12.0")
    }

    @Test
    fun `given an override in a release build, when created, then it is ignored so users always get server values`() {
        overrides = """{"push_notifications_min_woo_version": "12.0"}"""
        isDebug = false

        val sut = createSut()

        assertThat(sut.value(KEY)).isEqualTo(KEY.defaultValue)
    }

    @Test
    fun `given an override in a debug build, when a fetch succeeds, then the override still wins`() = testBlocking {
        overrides = """{"push_notifications_min_woo_version": "12.0"}"""
        val sut = createSut()
        givenFetchSucceeds()

        sut.refresh()

        assertThat(sut.value(KEY)).isEqualTo("12.0")
    }

    @Test
    fun `when setting an override, then values use it without a fetch and it survives a relaunch`() = testBlocking {
        val sut = createSut()

        sut.setOverride(WIRE_NAME, JsonPrimitive("12.0"))

        assertThat(sut.value(KEY)).isEqualTo("12.0")
        assertThat(createSut().value(KEY)).isEqualTo("12.0")
        verify(restClient, never()).fetchConfig(any(), any())
    }

    @Test
    fun `given an override over a fetched value, when removing all overrides, then the fetched value is back after a relaunch too`() =
        testBlocking {
            givenFetchSucceeds()
            val sut = createSut()
            sut.refresh()
            sut.setOverride(WIRE_NAME, JsonPrimitive("12.0"))

            sut.removeAllOverrides()

            assertThat(sut.value(KEY)).isEqualTo("11.0")
            assertThat(createSut().value(KEY)).isEqualTo("11.0")
        }

    // Saved copy

    @Test
    fun `given a saved copy from the same version, when created, then it is restored so launch reads last fetched values`() =
        testBlocking {
            givenFetchSucceeds()
            createSut().refresh()

            val sut = createSut()

            assertThat(sut.value(KEY)).isEqualTo("11.0")
        }

    @Test
    fun `given a saved copy from another version, when created, then it is discarded so values never leak across versions`() =
        testBlocking {
            givenFetchSucceeds()
            createSut().refresh()
            versionName = "99.9"

            val sut = createSut()

            assertThat(sut.value(KEY)).isEqualTo(KEY.defaultValue)
        }

    private fun createSut() =
        WPComRemoteConfigRepository(
            restClient,
            appPrefsWrapper,
            buildConfigWrapper,
            analyticsTrackerWrapper,
            currentTimeProvider
        )

    private suspend fun givenFetchSucceeds() = givenFetchReturns(successResponse())

    private suspend fun givenFetchReturns(response: Response<Map<String, JsonPrimitive>>) {
        whenever(restClient.fetchConfig(any(), any())).thenReturn(response)
    }

    private fun successResponse(config: String = """{"$WIRE_NAME": "11.0"}"""): Response<Map<String, JsonPrimitive>> =
        Response.Success(Gson().fromJson(config, object : TypeToken<Map<String, JsonPrimitive>>() {}.type), emptyList())

    private fun networkError(
        type: GenericErrorType = GenericErrorType.UNKNOWN,
        apiError: String = "",
        statusCode: Int
    ) = WPComGsonNetworkError(
        BaseNetworkError(type, VolleyError(NetworkResponse(statusCode, byteArrayOf(), false, 0, emptyList())))
    ).apply { this.apiError = apiError }

    /** One key per row of the shared test response, typed as its name says. */
    private object ContractKeys {
        val knownString = RemoteConfigKey.string("known_string", "default")
        val knownInt = RemoteConfigKey.int("known_int", -1)
        val knownDouble = RemoteConfigKey.double("known_double", -1.0)
        val knownBool = RemoteConfigKey.boolean("known_bool", false)
        val intGivenWholeFloat = RemoteConfigKey.int("int_given_whole_float", -1)
        val fallingBack = listOf(
            RemoteConfigKey.int("int_given_fraction", -1),
            RemoteConfigKey.string("string_given_number", "default"),
            RemoteConfigKey.string("string_given_bool", "default"),
            RemoteConfigKey.boolean("bool_given_string", false),
            RemoteConfigKey.boolean("bool_given_number", false),
            RemoteConfigKey.int("int_given_bool", -1),
            RemoteConfigKey.int("int_given_string", -1),
            RemoteConfigKey.int("int_out_of_range", -1),
            RemoteConfigKey.double("double_given_string", -1.0),
            RemoteConfigKey.string("null_value", "default"),
            RemoteConfigKey.string("future_array", "default"),
            RemoteConfigKey.string("future_object", "default"),
        )
    }

    private companion object {
        const val IDENTIFIER = "com.woocommerce.android.dev"
        const val VERSION_NAME = "26.2-rc-1"
        const val NOW = 1_700_000_000_000L
        const val FIVE_MINUTES = 5 * 60 * 1000L
        val KEY = RemoteConfigKeys.PushNotificationsMinWooVersion
        val WIRE_NAME = KEY.wireName
    }
}
