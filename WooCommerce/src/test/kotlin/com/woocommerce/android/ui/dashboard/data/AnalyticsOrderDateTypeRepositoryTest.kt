package com.woocommerce.android.ui.dashboard.data

import com.woocommerce.android.WooException
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.analytics.hub.sync.AnalyticsUpdateDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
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
        on { getIfExists() } doAnswer { siteFlow.value }
    }
    private val statsRepository: StatsRepository = mock()
    private val analyticsUpdateDataStore: AnalyticsUpdateDataStore = mock()
    private val error = WooException(WooError(WooErrorType.GENERIC_ERROR, GenericErrorType.UNKNOWN))

    private lateinit var repository: AnalyticsOrderDateTypeRepository

    @Before
    fun setUp() = runTest {
        whenever(statsRepository.fetchAnalyticsOrderDateType())
            .thenReturn(Result.success(WCAnalyticsOrderDateType.COMPLETED))
        whenever(statsRepository.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.CREATED))
            .thenReturn(Result.success(WCAnalyticsOrderDateType.CREATED))
        repository = AnalyticsOrderDateTypeRepository(
            statsRepository = statsRepository,
            selectedSite = selectedSite,
            analyticsUpdateDataStore = analyticsUpdateDataStore
        )
    }

    @Test
    fun `given happy path, when fetch, then returns the fetched type`() = runTest {
        // WHEN
        val result = repository.fetch()

        // THEN
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given happy path, when update, then returns the updated type`() = runTest {
        // WHEN
        val result = repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.CREATED)
    }

    @Test
    fun `given update fails, when update, then nothing is saved`() = runTest {
        // GIVEN
        whenever(statsRepository.updateAnalyticsOrderDateType(WCAnalyticsOrderDateType.CREATED))
            .thenReturn(Result.failure(error))

        // WHEN
        val result = repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        assertThat(result.isFailure).isTrue
        verify(analyticsUpdateDataStore, never()).saveOrderDateType(any())
    }

    @Test
    fun `given no selected site, when fetch, then the type is not saved`() = runTest {
        // GIVEN
        siteFlow.value = null

        // WHEN
        val result = repository.fetch()

        // THEN
        assertThat(result.getOrNull()).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
        verify(analyticsUpdateDataStore, never()).saveOrderDateType(any())
    }

    @Test
    fun `given happy path, when fetch, then the type is saved`() = runTest {
        // WHEN
        repository.fetch()

        // THEN
        verify(analyticsUpdateDataStore).saveOrderDateType(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given happy path, when update, then the type is saved`() = runTest {
        // WHEN
        repository.update(WCAnalyticsOrderDateType.CREATED)

        // THEN
        verify(analyticsUpdateDataStore).saveOrderDateType(WCAnalyticsOrderDateType.CREATED)
    }

    @Test
    fun `given fetch fails, when fetch, then nothing is saved`() = runTest {
        // GIVEN
        whenever(statsRepository.fetchAnalyticsOrderDateType()).thenReturn(Result.failure(error))

        // WHEN
        repository.fetch()

        // THEN
        verify(analyticsUpdateDataStore, never()).saveOrderDateType(any())
    }

    @Test
    fun `given the site changes during fetch, when fetch, then the type is not saved for the new site`() = runTest {
        // GIVEN
        whenever(statsRepository.fetchAnalyticsOrderDateType()).doSuspendableAnswer {
            siteFlow.value = otherSite
            Result.success(WCAnalyticsOrderDateType.COMPLETED)
        }

        // WHEN
        repository.fetch()

        // THEN
        verify(analyticsUpdateDataStore, never()).saveOrderDateType(any())
    }

    @Test
    fun `given a stored type, when get, then returns the stored type without fetching`() = runTest {
        // GIVEN
        whenever(analyticsUpdateDataStore.getOrderDateType()).thenReturn(WCAnalyticsOrderDateType.CREATED)

        // WHEN
        val result = repository.get()

        // THEN
        assertThat(result).isEqualTo(WCAnalyticsOrderDateType.CREATED)
        verify(statsRepository, never()).fetchAnalyticsOrderDateType()
    }

    @Test
    fun `given nothing stored, when get, then returns the fetched type`() = runTest {
        // WHEN
        val result = repository.get()

        // THEN
        assertThat(result).isEqualTo(WCAnalyticsOrderDateType.COMPLETED)
    }

    @Test
    fun `given nothing stored and fetch fails, when get, then returns null`() = runTest {
        // GIVEN
        whenever(statsRepository.fetchAnalyticsOrderDateType()).thenReturn(Result.failure(error))

        // WHEN
        val result = repository.get()

        // THEN
        assertThat(result).isNull()
    }

    @Test
    fun `given no selected site, when get, then returns null without fetching`() = runTest {
        // GIVEN
        siteFlow.value = null

        // WHEN
        val result = repository.get()

        // THEN
        assertThat(result).isNull()
        verify(statsRepository, never()).fetchAnalyticsOrderDateType()
    }

    @Test
    fun `given a stored type, when getCached, then returns the stored type without fetching`() = runTest {
        // GIVEN
        whenever(analyticsUpdateDataStore.getOrderDateType()).thenReturn(WCAnalyticsOrderDateType.CREATED)

        // WHEN
        val result = repository.getCached()

        // THEN
        assertThat(result).isEqualTo(WCAnalyticsOrderDateType.CREATED)
        verify(statsRepository, never()).fetchAnalyticsOrderDateType()
    }

    @Test
    fun `given nothing stored, when getCached, then returns null without fetching`() = runTest {
        // WHEN
        val result = repository.getCached()

        // THEN
        assertThat(result).isNull()
        verify(statsRepository, never()).fetchAnalyticsOrderDateType()
    }

    @Test
    fun `given no selected site, when getCached, then returns null without reading storage`() = runTest {
        // GIVEN
        siteFlow.value = null

        // WHEN
        val result = repository.getCached()

        // THEN
        assertThat(result).isNull()
        verify(analyticsUpdateDataStore, never()).getOrderDateType()
    }

    companion object {
        private const val SITE_ID = 1
        private const val OTHER_SITE_ID = 2
    }
}
