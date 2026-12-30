package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.WooException
import com.woocommerce.android.tools.SelectedSite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.settings.WCAnalyticsOrderDateType
import org.wordpress.android.fluxc.network.BaseRequest.GenericErrorType
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooErrorType

class AnalyticsOrderDateTypeRepositoryTest {
    private val site = SiteModel().apply { id = SITE_ID }
    private val otherSite = SiteModel().apply { id = OTHER_SITE_ID }
    private val siteFlow = MutableStateFlow<SiteModel?>(site)
    private val selectedSite: SelectedSite = mock {
        on { observe() } doAnswer { siteFlow }
        on { getIfExists() } doAnswer { siteFlow.value }
    }
    private val statsRepository: StatsRepository = mock()
    private val error = WooException(WooError(WooErrorType.GENERIC_ERROR, GenericErrorType.UNKNOWN))

    private lateinit var repository: AnalyticsOrderDateTypeRepository

    @Before
    fun setUp() = runTest {
        whenever(statsRepository.fetchAnalyticsOrderDateType())
            .thenReturn(Result.success(WCAnalyticsOrderDateType.COMPLETED))
        whenever(statsRepository.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.CREATED))
            .thenReturn(Result.success(WCAnalyticsOrderDateType.CREATED))
        repository = AnalyticsOrderDateTypeRepository(statsRepository, selectedSite)
    }

    @Test
    fun `given nothing fetched, when observe, then emits null`() = runTest {
        // WHEN
        val result = repository.observe().first()

        // THEN
        assertThat(result).isNull()
    }

    @Test
    fun `given happy path, when fetch, then returns the fetched type`() = runTest {
        // WHEN
        val result = repository.fetch()

        // THEN
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given happy path, when fetch, then observe emits the fetched type`() = runTest {
        // WHEN
        repository.fetch()

        // THEN
        assertThat(repository.observe().first()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given happy path, when update, then returns the updated type`() = runTest {
        // WHEN
        val result = repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.CREATED)
    }

    @Test
    fun `given a fetched type, when update, then observe emits the updated type`() = runTest {
        // GIVEN
        repository.fetch()

        // WHEN
        repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        assertThat(repository.observe().first()).isEqualTo(WCAnalyticsOrderDateType.CREATED)
    }

    @Test
    fun `given a fetched type and fetch fails, when fetch, then observe keeps the last type`() = runTest {
        // GIVEN
        repository.fetch()
        whenever(statsRepository.fetchAnalyticsOrderDateType()).thenReturn(Result.failure(error))

        // WHEN
        val result = repository.fetch()

        // THEN
        assertThat(result.isFailure).isTrue
        assertThat(repository.observe().first()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given a fetched type and update fails, when update, then observe keeps the last type`() = runTest {
        // GIVEN
        repository.fetch()
        whenever(statsRepository.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.CREATED))
            .thenReturn(Result.failure(error))

        // WHEN
        val result = repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        assertThat(result.isFailure).isTrue
        assertThat(repository.observe().first()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given a type fetched for one site, when the site changes, then observe emits null`() = runTest {
        // GIVEN
        repository.fetch()

        // WHEN
        siteFlow.value = otherSite

        // THEN
        assertThat(repository.observe().first()).isNull()
    }

    @Test
    fun `given a type fetched for one site, when the site changes back, then observe emits the cached type`() = runTest {
        // GIVEN
        repository.fetch()
        siteFlow.value = otherSite

        // WHEN
        siteFlow.value = site

        // THEN
        assertThat(repository.observe().first()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given no selected site, when fetch, then the type is not cached`() = runTest {
        // GIVEN
        siteFlow.value = null

        // WHEN
        val result = repository.fetch()

        // THEN
        siteFlow.value = site
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
        assertThat(repository.observe().first()).isNull()
    }

    companion object {
        private const val SITE_ID = 1
        private const val OTHER_SITE_ID = 2
    }
}
