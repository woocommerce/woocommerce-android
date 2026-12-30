package org.wordpress.android.fluxc.network.rest

import com.android.volley.NetworkResponse
import com.android.volley.ParseError
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonParseException
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest

@RunWith(RobolectricTestRunner::class)
class GsonRequestTest {
    @Test
    fun `given a deserializer throws JsonParseException, when the response is parsed, then it is a parse error`() {
        val exception = JsonParseException("Unreadable")
        val request = WPComGsonRequest.buildGetRequest(
            "https://example.com",
            null,
            String::class.java,
            { _, _ -> },
            { },
            GsonBuilder().registerTypeAdapter(
                String::class.java,
                JsonDeserializer<String> { _, _, _ -> throw exception }
            )
        )

        val result = request.parseNetworkResponse(NetworkResponse("{}".toByteArray()))

        assertThat(result.error).isInstanceOf(ParseError::class.java).hasCause(exception)
    }
}
