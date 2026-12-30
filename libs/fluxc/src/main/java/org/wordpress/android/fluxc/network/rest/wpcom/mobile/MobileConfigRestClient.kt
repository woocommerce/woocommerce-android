package org.wordpress.android.fluxc.network.rest.wpcom.mobile

import android.content.Context
import com.android.volley.ParseError
import com.android.volley.RequestQueue
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.generated.endpoint.WPCOMV2
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.UserAgent
import org.wordpress.android.fluxc.network.rest.wpcom.BaseWPComRestClient
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest.WPComGsonNetworkError
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequestBuilder.Response
import org.wordpress.android.fluxc.network.rest.wpcom.auth.AccessToken
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class MobileConfigRestClient @Inject constructor(
    private val wpComGsonRequestBuilder: WPComGsonRequestBuilder,
    dispatcher: Dispatcher,
    appContext: Context?,
    @Named("regular") requestQueue: RequestQueue,
    accessToken: AccessToken,
    userAgent: UserAgent
) : BaseWPComRestClient(appContext, dispatcher, requestQueue, accessToken, userAgent) {
    /** The `config` values by wire name, without nulls, arrays and objects. No `config` is a parse error. */
    suspend fun fetchConfig(identifier: String, marketingVersion: String): Response<Map<String, JsonPrimitive>> {
        val response = wpComGsonRequestBuilder.syncGetRequest(
            restClient = this,
            url = WPCOMV2.mobile.config.url,
            params = mapOf(
                "identifier" to identifier,
                "platform" to "android",
                "marketing_version" to marketingVersion,
            ),
            clazz = RemoteConfigResponse::class.java,
            // Config is the same for every user, so it never needs a token, logged in or not.
            authenticatedRequest = false
        )
        return when (response) {
            is Response.Success -> (response.data as? RemoteConfigResponse)?.config
                ?.let { config -> Response.Success(config.primitives(), response.headers) }
                ?: Response.Error(WPComGsonNetworkError(BaseNetworkError(GenericErrorType.PARSE_ERROR, ParseError())))
            is Response.Error -> Response.Error(response.error)
        }
    }

    private fun JsonObject.primitives() =
        entrySet().mapNotNull { (key, value) -> (value as? JsonPrimitive)?.let { key to it } }.toMap()

    data class RemoteConfigResponse(val config: JsonObject?)
}
