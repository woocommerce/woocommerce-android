package org.wordpress.android.fluxc.network.rest.wpcom.plugin

import com.android.volley.NetworkResponse
import com.android.volley.RequestQueue
import com.android.volley.Response
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.wordpress.android.fluxc.Dispatcher
import org.wordpress.android.fluxc.annotations.action.Action
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.GsonRequest
import org.wordpress.android.fluxc.network.rest.ResponseWithHeaders
import org.wordpress.android.fluxc.network.rest.wpcom.WPComGsonRequest
import org.wordpress.android.fluxc.store.PluginStore.FetchSitePluginErrorType
import org.wordpress.android.fluxc.store.PluginStore.FetchedSitePluginPayload

@RunWith(RobolectricTestRunner::class)
class PluginJetpackTunnelRestClientTest {
    private val dispatcher: Dispatcher = mock()
    private val requestQueue: RequestQueue = mock()
    private val client = PluginJetpackTunnelRestClient(dispatcher, null, requestQueue, mock(), mock())
    private val site = SiteModel().apply { siteId = SITE_ID }

    @Test
    fun `given the plugin folder was renamed, when fetching the plugin, then dispatch the renamed copy`() {
        client.fetchPlugin(site, DEFAULT_PATH)

        deliverResponse(
            """{"data":[{"plugin":"other-plugin/other-plugin","status":"active"},""" +
                """{"plugin":"renamed-folder/test-plugin","status":"inactive"}]}"""
        )

        val payload = fetchedPayload()
        assertThat(payload.plugin?.name).isEqualTo("renamed-folder/test-plugin")
        assertThat(payload.error).isNull()
    }

    @Test
    fun `given the plugin is not listed, when fetching the plugin, then dispatch no plugin without an error`() {
        client.fetchPlugin(site, DEFAULT_PATH)

        deliverResponse("""{"data":[{"plugin":"other-plugin/other-plugin","status":"active"}]}""")

        val payload = fetchedPayload()
        assertThat(payload.plugin).isNull()
        assertThat(payload.error).isNull()
    }

    @Test
    fun `given an empty response body, when fetching the plugin, then dispatch an error`() {
        client.fetchPlugin(site, DEFAULT_PATH)

        deliverResponse("""{"data":null}""")

        val payload = fetchedPayload()
        assertThat(payload.plugin).isNull()
        assertThat(payload.error.type).isEqualTo(FetchSitePluginErrorType.EMPTY_RESPONSE)
    }

    private fun deliverResponse(body: String) {
        val requestCaptor = argumentCaptor<WPComGsonRequest<*>>()
        verify(requestQueue).add(requestCaptor.capture())
        val request = requestCaptor.firstValue
        assertThat(request.mUri.getQueryParameter("path")).startsWith("/wp/v2/plugins/&")

        val parse = GsonRequest::class.java.getDeclaredMethod("parseNetworkResponse", NetworkResponse::class.java)
        parse.isAccessible = true
        val parsed = parse.invoke(request, NetworkResponse(200, body.toByteArray(), emptyMap(), false)) as Response<*>

        val deliver = GsonRequest::class.java.getDeclaredMethod("deliverResponse", ResponseWithHeaders::class.java)
        deliver.isAccessible = true
        deliver.invoke(request, parsed.result)
    }

    private fun fetchedPayload(): FetchedSitePluginPayload {
        val actionCaptor = argumentCaptor<Action<*>>()
        verify(dispatcher).dispatch(actionCaptor.capture())
        return actionCaptor.firstValue.payload as FetchedSitePluginPayload
    }

    private companion object {
        const val DEFAULT_PATH = "test-plugin/test-plugin"
        const val SITE_ID = 1337L
    }
}
