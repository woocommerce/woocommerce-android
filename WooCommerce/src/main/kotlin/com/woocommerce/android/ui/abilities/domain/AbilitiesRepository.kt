package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonObject
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.abilities.networking.AbilitiesRestClient
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AbilitiesRepository @Inject constructor(
    private val selectedSite: SelectedSite,
    private val restClient: AbilitiesRestClient,
    private val featureFlagRepository: FeatureFlagRepository,
) {
    private val descriptionsCache = ConcurrentHashMap<Int, List<CardDescription>>()

    /**
     * Returns the cards plugins describe for the order, or nothing when they can't be loaded. The descriptions are
     * cached per site. [forceRefresh] skips that cache, e.g. on pull-to-refresh.
     */
    suspend fun getOrderCards(orderId: Long, forceRefresh: Boolean = false): List<OrderCard> {
        val site = selectedSite.getOrNull()
            ?.takeIf { featureFlagRepository.isEnabled(FeatureFlag.PLUGIN_ABILITIES_POC) }
            ?: return emptyList()
        val cached = descriptionsCache[site.id].takeUnless { forceRefresh }
        if (cached?.isEmpty() == true) return emptyList()

        return coroutineScope {
            val order = async { fetchOrder(site, orderId) }
            val descriptions = cached ?: fetchDescriptions(site)
            if (descriptions.isEmpty()) {
                order.cancel()
                emptyList()
            } else {
                order.await()?.let { values -> descriptions.mapNotNull { it.toCard(values) } }.orEmpty()
            }
        }
    }

    /** Returns null when the ability can't be loaded. Not cached, so the form always matches the store. */
    suspend fun getAbility(name: String): Ability? {
        val site = selectedSite.getOrNull() ?: return null
        return restClient.fetchAbility(site, name).takeUnless { it.isError }?.result?.let { Ability.parse(it) }
    }

    suspend fun run(ability: Ability, orderId: Long, input: Map<String, String>): AbilityResult {
        val site = selectedSite.getOrNull() ?: return AbilityResult.Failure(message = null)
        val response = restClient.runAbility(site, ability.name, ability.runMethod, input + (INPUT_ORDER_ID to orderId))
        val error = response.error
        return when {
            error == null -> AbilityResult.Success.parse(response.result)
            error.type == WooErrorType.EMPTY_RESPONSE -> AbilityResult.Success()
            else -> AbilityResult.Failure(message = error.message.takeUnless { error.apiErrorCode.isNullOrBlank() })
        }
    }

    private suspend fun fetchDescriptions(site: SiteModel): List<CardDescription> {
        val response = restClient.fetchCategories(site)
        val descriptions = when {
            !response.isError -> response.result?.let { CardDescription.parse(it) }
            response.error.type == WooErrorType.API_NOT_FOUND -> emptyList()
            else -> null
        }
        if (descriptions == null) descriptionsCache.remove(site.id) else descriptionsCache[site.id] = descriptions
        return descriptions.orEmpty()
    }

    private suspend fun fetchOrder(site: SiteModel, orderId: Long): JsonObject? =
        restClient.queryOrder(site, orderId)
            .takeUnless { it.isError }
            ?.result
            ?.arrayOrNull("orders")
            ?.firstOrNull() as? JsonObject

    companion object {
        const val INPUT_ORDER_ID = "id"
    }
}
