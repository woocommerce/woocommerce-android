package org.wordpress.android.fluxc.network.rest.wpcom.mobile

import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.MobileConfigRestClient.RemoteConfigResponse
import org.wordpress.android.fluxc.test

class MobileConfigRestClientTest {
    private val wpComGsonRequestBuilder: WPComGsonRequestBuilder = mock()
    private val sut = MobileConfigRestClient(wpComGsonRequestBuilder, mock(), null, mock(), mock(), mock())

    @Test
    fun `when fetching config, then it sends the contract params without a token so it works logged out`() = test {
        givenResponse(Response.Success(RemoteConfigResponse(null), emptyList()))

        sut.fetchConfig(identifier = "com.woocommerce.android", marketingVersion = "26.2-rc-1")

        verify(wpComGsonRequestBuilder).syncGetRequest(
            restClient = eq(sut),
            url = eq("https://public-api.wordpress.com/wpcom/v2/mobile/config/"),
            params = eq(
                mapOf(
                    "identifier" to "com.woocommerce.android",
                    "platform" to "android",
                    "marketing_version" to "26.2-rc-1",
                )
            ),
            clazz = eq(RemoteConfigResponse::class.java),
            enableCaching = any(),
            cacheTimeToLive = any(),
            forced = any(),
            customGsonBuilder = anyOrNull(),
            authenticatedRequest = eq(false)
        )
    }

    @Test
    fun `given a config with nulls, arrays and objects, when fetching, then only primitives are returned`() = test {
        val config = JsonParser.parseString(
            """{"string": "a", "number": 5.5, "bool": true, "null": null, "array": [1], "object": {"a": 1}}"""
        ).asJsonObject
        givenResponse(Response.Success(RemoteConfigResponse(config), emptyList()))

        val response = sut.fetchConfig(identifier = "id", marketingVersion = "1.0")

        assertThat((response as Response.Success).data).isEqualTo(
            mapOf("string" to JsonPrimitive("a"), "number" to JsonPrimitive(5.5), "bool" to JsonPrimitive(true))
        )
    }

    @Test
    fun `given a success without a config object, when fetching, then it is a parse error so last values stay`() =
        test {
            givenResponse(Response.Success(RemoteConfigResponse(null), emptyList()))

            val response = sut.fetchConfig(identifier = "id", marketingVersion = "1.0")

            assertThat((response as Response.Error).error.type).isEqualTo(GenericErrorType.PARSE_ERROR)
        }

    @Test
    fun `given a success with an empty body, when fetching, then it is a parse error instead of a crash`() = test {
        givenResponse(Response.Success<RemoteConfigResponse?>(null, emptyList()))

        val response = sut.fetchConfig(identifier = "id", marketingVersion = "1.0")

        assertThat((response as Response.Error).error.type).isEqualTo(GenericErrorType.PARSE_ERROR)
    }

    private suspend fun givenResponse(response: Response<out RemoteConfigResponse?>) {
        whenever(
            wpComGsonRequestBuilder.syncGetRequest(
                restClient = any(),
                url = any(),
                params = any(),
                clazz = eq(RemoteConfigResponse::class.java),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                customGsonBuilder = anyOrNull(),
                authenticatedRequest = any()
            )
        ).thenAnswer { response }
    }
}
