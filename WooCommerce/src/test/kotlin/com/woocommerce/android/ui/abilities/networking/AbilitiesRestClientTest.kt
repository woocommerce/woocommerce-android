package com.woocommerce.android.ui.abilities.networking

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.woocommerce.android.ui.abilities.domain.Ability
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.BaseNetworkError
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPINetworkError
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class AbilitiesRestClientTest : BaseUnitTest() {
    private val site = SiteModel().apply { id = 1 }
    private val wooNetwork: WooNetwork = mock()
    private val restClient = AbilitiesRestClient(wooNetwork)

    @Test
    fun `when fetchCategories, then gets up to 100 categories`() = testBlocking {
        // GIVEN
        val json = JsonArray()
        givenResponse(
            path = "/wp-abilities/v1/categories",
            params = mapOf("per_page" to "100"),
            clazz = JsonArray::class.java,
            response = WPAPIResponse.Success(json, emptyList()),
        )

        // WHEN
        val payload = restClient.fetchCategories(site)

        // THEN
        assertThat(payload.result).isSameAs(json)
    }

    @Test
    fun `when queryOrder, then runs the WooCommerce ability for that order`() = testBlocking {
        // GIVEN
        val json = JsonObject()
        givenResponse(RUN_PATH, RUN_PARAMS, JsonObject::class.java, WPAPIResponse.Success(json, emptyList()))

        // WHEN
        val payload = restClient.queryOrder(site, orderId = 11L)

        // THEN
        assertThat(payload.result).isSameAs(json)
    }

    @Test
    fun `given an error response, when queryOrder, then returns a payload with the error`() = testBlocking {
        // GIVEN
        val networkError = WPAPINetworkError(
            baseError = BaseNetworkError(GenericErrorType.SERVER_ERROR, "The \"invoice\" extension failed."),
            errorCode = "woocommerce_ability_extension_failed",
        )
        givenResponse(RUN_PATH, RUN_PARAMS, JsonObject::class.java, WPAPIResponse.Error(networkError))

        // WHEN
        val payload = restClient.queryOrder(site, orderId = 11L)

        // THEN
        assertThat(payload.result).isNull()
        assertThat(payload.error.apiErrorCode).isEqualTo("woocommerce_ability_extension_failed")
    }

    @Test
    fun `when fetchAbility, then gets that ability`() = testBlocking {
        // GIVEN
        val json = JsonObject()
        givenResponse(
            path = "/wp-abilities/v1/abilities/gift/wrap",
            params = emptyMap(),
            clazz = JsonObject::class.java,
            response = WPAPIResponse.Success(json, emptyList()),
        )

        // THEN
        assertThat(restClient.fetchAbility(site, "gift/wrap").result).isSameAs(json)
    }

    @Test
    fun `given POST, when runAbility, then sends the input in the body`() = testBlocking {
        // GIVEN
        val json: JsonElement = JsonObject()
        whenever(
            wooNetwork.executePostGsonRequest(
                site = eq(site),
                path = eq(GIFT_PATH),
                clazz = eq(JsonElement::class.java),
                body = eq(mapOf("input" to INPUT)),
            )
        ).thenReturn(WPAPIResponse.Success(json, emptyList()))

        // THEN
        assertThat(restClient.runAbility(site, "gift/wrap", Ability.RunMethod.POST, INPUT).result).isSameAs(json)
    }

    @Test
    fun `given DELETE, when runAbility, then sends the input in the query`() = testBlocking {
        // GIVEN
        val json: JsonElement = JsonObject()
        whenever(
            wooNetwork.executeDeleteGsonRequest(
                site = eq(site),
                path = eq(GIFT_PATH),
                clazz = eq(JsonElement::class.java),
                params = eq(INPUT_PARAMS),
            )
        ).thenReturn(WPAPIResponse.Success(json, emptyList()))

        // THEN
        assertThat(restClient.runAbility(site, "gift/wrap", Ability.RunMethod.DELETE, INPUT).result).isSameAs(json)
    }

    @Test
    fun `given GET, when runAbility, then sends the input in the query`() = testBlocking {
        // GIVEN
        val json: JsonElement = JsonObject()
        givenResponse(GIFT_PATH, INPUT_PARAMS, JsonElement::class.java, WPAPIResponse.Success(json, emptyList()))

        // THEN
        assertThat(restClient.runAbility(site, "gift/wrap", Ability.RunMethod.GET, INPUT).result).isSameAs(json)
    }

    private suspend fun <T : Any> givenResponse(
        path: String,
        params: Map<String, String>,
        clazz: Class<T>,
        response: WPAPIResponse<T>,
    ) {
        whenever(
            wooNetwork.executeGetGsonRequest(
                site = eq(site),
                path = eq(path),
                clazz = eq(clazz),
                params = eq(params),
                enableCaching = any(),
                cacheTimeToLive = any(),
                forced = any(),
                requestTimeout = any(),
                retries = any(),
                readableBodyCheck = anyOrNull(),
            )
        ).thenReturn(response)
    }

    private companion object {
        const val RUN_PATH = "/wp-abilities/v1/abilities/woocommerce/orders-query/run"
        val RUN_PARAMS = mapOf("input[id]" to "11")
        const val GIFT_PATH = "/wp-abilities/v1/abilities/gift/wrap/run"
        val INPUT = mapOf("id" to 11L, "note" to "Hi")
        val INPUT_PARAMS = mapOf("input[id]" to "11", "input[note]" to "Hi")
    }
}
