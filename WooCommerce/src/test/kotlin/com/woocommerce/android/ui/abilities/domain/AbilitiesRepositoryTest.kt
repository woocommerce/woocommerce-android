package com.woocommerce.android.ui.abilities.domain

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.abilities.networking.AbilitiesRestClient
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooPayload

@OptIn(ExperimentalCoroutinesApi::class)
class AbilitiesRepositoryTest : BaseUnitTest() {
    private val site = SiteModel().apply { id = 1 }
    private val otherSite = SiteModel().apply { id = 2 }
    private val selectedSite: SelectedSite = mock()
    private val restClient: AbilitiesRestClient = mock()
    private val featureFlagRepository: FeatureFlagRepository = mock()
    private val repository = AbilitiesRepository(
        selectedSite = selectedSite,
        restClient = restClient,
        featureFlagRepository = featureFlagRepository,
    )

    @Before
    fun setUp() = testBlocking {
        whenever(featureFlagRepository.isEnabled(FeatureFlag.PLUGIN_ABILITIES_POC)).thenReturn(true)
        whenever(selectedSite.getOrNull()).thenReturn(site)
        whenever(restClient.fetchCategories(any())).thenReturn(WooPayload(AbilitiesFixtures.categories()))
        whenever(restClient.queryOrder(any(), any()))
            .thenReturn(WooPayload(AbilitiesFixtures.orderWithInvoiceAndTracking()))
    }

    @Test
    fun `given descriptions and values, when getOrderCards, then returns the described cards`() = testBlocking {
        // WHEN
        val cards = repository.getOrderCards(ORDER_ID)

        // THEN
        assertThat(cards.map { it.name }).containsExactly("mobile-poc-invoice", "mobile-poc-tracking")
        verify(restClient).queryOrder(site, ORDER_ID)
    }

    @Test
    fun `given the first order, when getOrderCards, then requests values without waiting for descriptions`() =
        testBlocking {
            // GIVEN
            val categories = CompletableDeferred<WooPayload<JsonArray>>()
            whenever(restClient.fetchCategories(site)).doSuspendableAnswer { categories.await() }

            // WHEN
            val cards = async { repository.getOrderCards(ORDER_ID) }

            // THEN
            verify(restClient).queryOrder(site, ORDER_ID)
            categories.complete(WooPayload(AbilitiesFixtures.categories()))
            assertThat(cards.await()).hasSize(2)
        }

    @Test
    fun `given loaded once, when getOrderCards, then reuses the descriptions and queries the order again`() =
        testBlocking {
            // GIVEN
            repository.getOrderCards(ORDER_ID)

            // WHEN
            val cards = repository.getOrderCards(ORDER_ID)

            // THEN
            assertThat(cards).hasSize(2)
            verify(restClient, times(1)).fetchCategories(site)
            verify(restClient, times(2)).queryOrder(site, ORDER_ID)
        }

    @Test
    fun `given loaded once, when getOrderCards with forceRefresh, then fetches the descriptions again`() =
        testBlocking {
            // GIVEN
            repository.getOrderCards(ORDER_ID)
            whenever(restClient.fetchCategories(site)).thenReturn(WooPayload(JsonArray()))

            // WHEN
            val cards = repository.getOrderCards(ORDER_ID, forceRefresh = true)

            // THEN
            assertThat(cards).isEmpty()
            verify(restClient, times(2)).fetchCategories(site)
        }

    @Test
    fun `given another site, when getOrderCards, then does not use the first site's descriptions`() = testBlocking {
        // GIVEN
        repository.getOrderCards(ORDER_ID)
        whenever(selectedSite.getOrNull()).thenReturn(otherSite)

        // WHEN
        repository.getOrderCards(ORDER_ID)

        // THEN
        verify(restClient).fetchCategories(otherSite)
    }

    @Test
    fun `given no plugin describes orders, when getOrderCards twice, then the second time requests nothing`() =
        testBlocking {
            // GIVEN
            whenever(restClient.fetchCategories(site)).thenReturn(WooPayload(JsonArray()))

            // WHEN
            val cards = List(2) { repository.getOrderCards(ORDER_ID) }

            // THEN
            assertThat(cards.flatten()).isEmpty()
            verify(restClient, times(1)).fetchCategories(site)
            verify(restClient, times(1)).queryOrder(site, ORDER_ID)
        }

    @Test
    fun `given no plugin describes orders, when getOrderCards, then does not wait for the values`() = testBlocking {
        // GIVEN
        whenever(restClient.fetchCategories(site)).thenReturn(WooPayload(JsonArray()))
        val neverCompleted = CompletableDeferred<WooPayload<JsonObject>>()
        whenever(restClient.queryOrder(site, ORDER_ID)).doSuspendableAnswer { neverCompleted.await() }

        // WHEN
        val cards = repository.getOrderCards(ORDER_ID)

        // THEN
        assertThat(cards).isEmpty()
    }

    @Test
    fun `given a store without the abilities API, when getOrderCards twice, then requests it only once`() =
        testBlocking {
            // GIVEN
            whenever(restClient.fetchCategories(site)).thenReturn(WooPayload(error(WooErrorType.API_NOT_FOUND)))

            // WHEN
            val cards = List(2) { repository.getOrderCards(ORDER_ID) }

            // THEN
            assertThat(cards.flatten()).isEmpty()
            verify(restClient, times(1)).fetchCategories(site)
        }

    @Test
    fun `given the descriptions fail once, when getOrderCards twice, then returns nothing and retries`() =
        testBlocking {
            // GIVEN
            whenever(restClient.fetchCategories(site))
                .thenReturn(WooPayload(error(WooErrorType.GENERIC_ERROR)))
                .thenReturn(WooPayload(AbilitiesFixtures.categories()))

            // WHEN
            val first = repository.getOrderCards(ORDER_ID)
            val second = repository.getOrderCards(ORDER_ID)

            // THEN
            assertThat(first).isEmpty()
            assertThat(second).hasSize(2)
        }

    @Test
    fun `given the values can't be loaded, when getOrderCards, then returns nothing`() = testBlocking {
        // GIVEN
        val responses = listOf(
            WooPayload(error(WooErrorType.GENERIC_ERROR)),
            WooPayload(JsonObject()),
            WooPayload(AbilitiesFixtures.json("""{ "orders": [] }""")),
            WooPayload(AbilitiesFixtures.json("""{ "orders": [ null ] }""")),
        )

        responses.forEach { response ->
            whenever(restClient.queryOrder(site, ORDER_ID)).thenReturn(response)

            // THEN
            assertThat(repository.getOrderCards(ORDER_ID)).isEmpty()
        }
    }

    @Test
    fun `given flag off, when getOrderCards, then returns nothing without requests`() = testBlocking {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.PLUGIN_ABILITIES_POC)).thenReturn(false)

        // THEN
        assertThat(repository.getOrderCards(ORDER_ID)).isEmpty()
        verifyNoInteractions(restClient)
    }

    @Test
    fun `given no selected site, when getOrderCards, then returns nothing without requests`() = testBlocking {
        // GIVEN
        whenever(selectedSite.getOrNull()).thenReturn(null)

        // THEN
        assertThat(repository.getOrderCards(ORDER_ID)).isEmpty()
        verifyNoInteractions(restClient)
    }

    @Test
    fun `when getOrderCards, then does not load any ability`() = testBlocking {
        // WHEN
        repository.getOrderCards(ORDER_ID)

        // THEN
        verify(restClient, never()).fetchAbility(any(), any())
    }

    @Test
    fun `given the ability can't be loaded, when getAbility, then returns null`() = testBlocking {
        // GIVEN
        whenever(restClient.fetchAbility(site, "gift/wrap")).thenReturn(WooPayload(error(WooErrorType.API_NOT_FOUND)))

        // THEN
        assertThat(repository.getAbility("gift/wrap")).isNull()
    }

    @Test
    fun `when run, then sends the input with the order ID and returns the message and file`() = testBlocking {
        // GIVEN
        val ability = AbilitiesFixtures.ability("issue-invoice")
        givenRunResponse(WooPayload(AbilitiesFixtures.issueInvoiceOutput()))

        // WHEN
        val result = repository.run(ability, ORDER_ID, mapOf("note" to "Hi")) as AbilityResult.Success

        // THEN
        val input = mapOf("note" to "Hi", "id" to ORDER_ID)
        verify(restClient).runAbility(site, "mobile-poc/issue-invoice", Ability.RunMethod.POST, input)
        assertThat(result.message).isEqualTo("Receipt INV/2026/0004 issued.")
        assertThat(result.file?.filename).isEqualTo("INV-2026-0004.pdf")
        assertThat(result.file?.isPdf).isTrue
    }

    @Test
    fun `given an empty response, when run, then it is a success without a message`() = testBlocking {
        // GIVEN
        givenRunResponse(WooPayload(error(WooErrorType.EMPTY_RESPONSE)))

        // THEN
        assertThat(repository.run(AbilitiesFixtures.ability("cancel-invoice"), ORDER_ID, emptyMap()))
            .isEqualTo(AbilityResult.Success())
    }

    @Test
    fun `given the store refuses, when run, then returns its message`() = testBlocking {
        // GIVEN
        val error = error(WooErrorType.GENERIC_ERROR).copy(message = "Already issued.", apiErrorCode = "already_issued")
        givenRunResponse(WooPayload(error))

        // THEN
        assertThat(repository.run(AbilitiesFixtures.ability("issue-invoice"), ORDER_ID, emptyMap()))
            .isEqualTo(AbilityResult.Failure("Already issued."))
    }

    @Test
    fun `given the request fails without an answer from the store, when run, then returns no message`() = testBlocking {
        // GIVEN
        givenRunResponse(WooPayload(error(WooErrorType.TIMEOUT).copy(message = "com.android.volley.TimeoutError")))

        // THEN
        assertThat(repository.run(AbilitiesFixtures.ability("issue-invoice"), ORDER_ID, emptyMap()))
            .isEqualTo(AbilityResult.Failure(message = null))
    }

    private suspend fun givenRunResponse(response: WooPayload<JsonElement>) {
        whenever(restClient.runAbility(any(), any(), any(), any())).thenReturn(response)
    }

    private fun error(type: WooErrorType) = WooError(type = type, original = GenericErrorType.UNKNOWN)

    private companion object {
        const val ORDER_ID = 11L
    }
}
