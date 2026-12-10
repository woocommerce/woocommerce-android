package com.woocommerce.android.ui.abilities.networking

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.woocommerce.android.ui.abilities.domain.Ability
import com.woocommerce.android.util.WooLog
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpapi.WPAPIResponse
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooNetwork
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooPayload
import org.wordpress.android.fluxc.utils.toWooPayload
import javax.inject.Inject
import kotlin.time.measureTimedValue

class AbilitiesRestClient @Inject constructor(
    private val wooNetwork: WooNetwork
) {
    suspend fun fetchCategories(site: SiteModel): WooPayload<JsonArray> =
        get(site, "$BASE_PATH/categories", mapOf("per_page" to "100"), JsonArray::class.java).toWooPayload()

    suspend fun queryOrder(site: SiteModel, orderId: Long): WooPayload<JsonObject> = get(
        site = site,
        path = "$BASE_PATH/abilities/woocommerce/orders-query/run",
        params = mapOf("input[id]" to orderId.toString()),
        clazz = JsonObject::class.java,
    ).toWooPayload()

    suspend fun fetchAbility(site: SiteModel, name: String): WooPayload<JsonObject> =
        get(site, "$BASE_PATH/abilities/$name", emptyMap(), JsonObject::class.java).toWooPayload()

    suspend fun runAbility(
        site: SiteModel,
        name: String,
        method: Ability.RunMethod,
        input: Map<String, Any>,
    ): WooPayload<JsonElement> {
        val path = "$BASE_PATH/abilities/$name/run"
        val params = input.entries.associate { (key, value) -> "input[$key]" to value.toString() }
        val clazz = JsonElement::class.java
        return when (method) {
            Ability.RunMethod.GET -> get(site, path, params, clazz)
            Ability.RunMethod.DELETE -> logged("DELETE", path) {
                wooNetwork.executeDeleteGsonRequest(site = site, path = path, params = params, clazz = clazz)
            }
            Ability.RunMethod.POST -> logged("POST", path) {
                wooNetwork.executePostGsonRequest(
                    site = site,
                    path = path,
                    body = mapOf("input" to input),
                    clazz = clazz,
                )
            }
        }.toWooPayload()
    }

    private suspend fun <T : Any> get(
        site: SiteModel,
        path: String,
        params: Map<String, String>,
        clazz: Class<T>,
    ): WPAPIResponse<T> = logged("GET", path) {
        wooNetwork.executeGetGsonRequest(site = site, path = path, params = params, clazz = clazz)
    }

    private suspend fun <T : Any> logged(
        method: String,
        path: String,
        request: suspend () -> WPAPIResponse<T>,
    ): WPAPIResponse<T> {
        val (response, duration) = measureTimedValue { request() }
        val (outcome, mode) = when (response) {
            is WPAPIResponse.Success -> "ok" to response.networkingMode
            is WPAPIResponse.Error -> "failed: ${response.error.errorCode}" to response.networkingMode
        }
        WooLog.d(
            WooLog.T.UTILS,
            "Abilities PoC: $method $path took ${duration.inWholeMilliseconds} ms, $outcome, " +
                "${mode?.javaClass?.simpleName}"
        )
        return response
    }

    private companion object {
        const val BASE_PATH = "/wp-abilities/v1"
    }
}
