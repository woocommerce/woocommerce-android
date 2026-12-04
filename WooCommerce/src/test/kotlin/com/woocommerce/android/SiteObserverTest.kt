package com.woocommerce.android

import com.woocommerce.android.config.LoggedOutFeatureFlagsFetcher
import com.woocommerce.android.config.WPComRemoteFeatureFlagRepository
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.common.environment.EnvironmentRepository
import com.woocommerce.android.ui.subscriptions.IsEligibleForSubscriptions
import com.woocommerce.android.util.GetAppVersionName
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.wear.WearableConnectionRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import org.wordpress.android.fluxc.model.plugin.SitePluginModel
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooResult
import org.wordpress.android.fluxc.store.SiteStore
import org.wordpress.android.fluxc.store.WooCommerceStore

@OptIn(ExperimentalCoroutinesApi::class)
class SiteObserverTest : BaseUnitTest() {
    private val selectedSite: SelectedSite = mock()
    private val wooCommerceStore: WooCommerceStore = mock()
    private val environmentRepository: EnvironmentRepository = mock {
        on { fetchOrGetStoreID(any()) } doReturn Result.success("storeID")
    }
    private val wearableConnectionRepository: WearableConnectionRepository = mock()
    private val featureFlagRepository: WPComRemoteFeatureFlagRepository = mock()
    private val loggedOutFeatureFlagsFetcher: LoggedOutFeatureFlagsFetcher = mock()
    private val siteStore: SiteStore = mock()
    private val appPrefs: AppPrefsWrapper = mock()
    private val dispatcher: FakeDispatcher = FakeDispatcher()
    private val appVersionName: GetAppVersionName = mock()
    private val isEligibleForSubscriptions: IsEligibleForSubscriptions = mock {
        on { invoke(any()) } doReturn false
    }

    private val siteObserver = SiteObserver(
        selectedSite = selectedSite,
        wooCommerceStore = wooCommerceStore,
        environmentRepository = environmentRepository,
        wearableConnectionRepository = wearableConnectionRepository,
        featureFlagRepository = featureFlagRepository,
        loggedOutFeatureFlagsFetcher = loggedOutFeatureFlagsFetcher,
        siteStore = siteStore,
        appPrefs = appPrefs,
        analyticsTracker = mock(),
        dispatcher = dispatcher,
        appVersionName = appVersionName,
        isEligibleForSubscriptions = isEligibleForSubscriptions
    )

    @Test
    fun `given app password connection, when starting observing, then fetch WPCom connect site info`() = testBlocking {
        val site = SiteModel().apply {
            url = "https://example.com"
            origin = SiteModel.ORIGIN_WPAPI
        }
        whenever(selectedSite.observe()).thenReturn(flowOf(site))
        whenever(siteStore.fetchConnectSiteInfoSync(site.url))
            .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))

        val job = launch {
            siteObserver.observeAndUpdateSelectedSiteData()
        }

        verify(siteStore).fetchConnectSiteInfoSync(site.url)

        // Cancel the observer job
        job.cancel()
    }

    @Test
    fun `given app password connection, when site info is fetched, then update app flag`() =
        testBlocking {
            listOf(false, true).forEach { isSuspended ->
                val site = SiteModel().apply {
                    url = "https://example.com"
                    origin = SiteModel.ORIGIN_WPAPI
                }
                whenever(selectedSite.observe()).thenReturn(flowOf(site))
                val connectSiteInfo = if (isSuspended) {
                    SiteStore.ConnectSiteInfoPayload(
                        error = SiteStore.SiteError(type = SiteStore.SiteErrorType.WPCOM_SITE_SUSPENDED),
                        url = site.url
                    )
                } else {
                    SiteStore.ConnectSiteInfoPayload(url = site.url)
                }
                whenever(siteStore.fetchConnectSiteInfoSync(site.url)).thenReturn(connectSiteInfo)

                val job = launch {
                    siteObserver.observeAndUpdateSelectedSiteData()
                }

                verify(appPrefs).isSiteWPComSuspended = isSuspended

                // Cancel the observer job
                job.cancel()
            }
        }

    @Test
    fun `given site with app password connection, when fetching site info fails, then don't update flag`() =
        testBlocking {
            val site = SiteModel().apply {
                url = "https://example.com"
                origin = SiteModel.ORIGIN_WPAPI
            }
            whenever(selectedSite.observe()).thenReturn(flowOf(site))
            whenever(siteStore.fetchConnectSiteInfoSync(site.url)).thenReturn(
                SiteStore.ConnectSiteInfoPayload(
                    error = SiteStore.SiteError(type = SiteStore.SiteErrorType.INVALID_SITE),
                    url = site.url
                )
            )

            val job = launch {
                siteObserver.observeAndUpdateSelectedSiteData()
            }

            verify(appPrefs, never()).isSiteWPComSuspended

            // Cancel the observer job
            job.cancel()
        }

    @Test
    fun `given subscriptions plugin is active, when observing site data, then creation settings are fetched`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                url = "https://example.com"
                origin = SiteModel.ORIGIN_WPAPI
            }
            whenever(selectedSite.observe()).thenReturn(flowOf(site))
            whenever(siteStore.fetchConnectSiteInfoSync(site.url))
                .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))
            whenever(isEligibleForSubscriptions(site)).thenReturn(true)

            // WHEN
            val job = launch {
                siteObserver.observeAndUpdateSelectedSiteData()
            }
            advanceUntilIdle()

            // THEN
            verify(wooCommerceStore).fetchSubscriptionProductCreationSettings(site)

            job.cancel()
        }

    @Test
    fun `given plugins fetch in flight, when site is reset, then subscriptions eligibility is not checked`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                url = "https://example.com"
                origin = SiteModel.ORIGIN_WPAPI
            }
            val selectedSiteFlow = MutableStateFlow<SiteModel?>(site)
            val pluginsResponse = CompletableDeferred<WooResult<List<SitePluginModel>>>()
            whenever(selectedSite.observe()).thenReturn(selectedSiteFlow)
            whenever(siteStore.fetchConnectSiteInfoSync(site.url))
                .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))
            whenever(wooCommerceStore.fetchSitePlugins(site)).doSuspendableAnswer { pluginsResponse.await() }
            val job = launch {
                siteObserver.observeAndUpdateSelectedSiteData()
            }
            advanceUntilIdle()

            // WHEN
            selectedSiteFlow.value = null
            advanceUntilIdle()
            pluginsResponse.complete(WooResult(emptyList()))
            advanceUntilIdle()

            // THEN
            verify(isEligibleForSubscriptions, never()).invoke(any())

            job.cancel()
        }

    @Test
    fun `given subscriptions plugin is not active, when observing site data, then creation settings are not fetched`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                url = "https://example.com"
                origin = SiteModel.ORIGIN_WPAPI
            }
            whenever(selectedSite.observe()).thenReturn(flowOf(site))
            whenever(siteStore.fetchConnectSiteInfoSync(site.url))
                .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))
            whenever(isEligibleForSubscriptions(site)).thenReturn(false)

            // WHEN
            val job = launch {
                siteObserver.observeAndUpdateSelectedSiteData()
            }
            advanceUntilIdle()

            // THEN
            verify(wooCommerceStore, never()).fetchSubscriptionProductCreationSettings(site)

            job.cancel()
        }

    @Test
    fun `when observeAndUpdateSelectedSiteData is called, fetchRemoteFeatureFlags is called`() = testBlocking {
        // GIVEN
        val site = SiteModel().apply {
            url = "https://example.com"
            origin = SiteModel.ORIGIN_WPAPI
        }
        whenever(selectedSite.observe()).thenReturn(flowOf(site))
        whenever(siteStore.fetchConnectSiteInfoSync(site.url))
            .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))
        whenever(appVersionName()).thenReturn("1.0.0")

        // WHEN
        val job = launch {
            siteObserver.observeAndUpdateSelectedSiteData()
        }
        advanceUntilIdle()

        // THEN
        verify(featureFlagRepository).fetchAndCacheFeatureFlags(appVersionName())

        job.cancel()
    }

    @Test
    fun `given a site is selected, when observing site data, then the logged-out fetch is cancelled before fetching flags`() =
        testBlocking {
            // GIVEN
            val site = SiteModel().apply {
                url = "https://example.com"
                origin = SiteModel.ORIGIN_WPAPI
            }
            whenever(selectedSite.observe()).thenReturn(flowOf(site))
            whenever(siteStore.fetchConnectSiteInfoSync(site.url))
                .thenReturn(SiteStore.ConnectSiteInfoPayload(url = site.url))
            whenever(appVersionName()).thenReturn("1.0.0")

            // WHEN
            val job = launch {
                siteObserver.observeAndUpdateSelectedSiteData()
            }
            advanceUntilIdle()

            // THEN
            inOrder(loggedOutFeatureFlagsFetcher, featureFlagRepository) {
                verify(loggedOutFeatureFlagsFetcher).cancel()
                verify(featureFlagRepository).fetchAndCacheFeatureFlags("1.0.0")
            }

            job.cancel()
        }
}
