package com.woocommerce.android.ui.woopos.splash

import com.woocommerce.android.analytics.IAnalyticsEvent
import com.woocommerce.android.ui.woopos.common.data.WooPosPopularProductsProvider
import com.woocommerce.android.ui.woopos.featureflags.WooPosReceiptPrintingEnabled
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource
import com.woocommerce.android.ui.woopos.home.items.products.WooPosProductsDataSource.WooPosPrepopulatingDataStatus
import com.woocommerce.android.ui.woopos.localcatalog.DateTimeProvider
import com.woocommerce.android.ui.woopos.localcatalog.WooPosIsWooBelowCatalogFixVersion
import com.woocommerce.android.ui.woopos.onboarding.WooPosShouldShowOnboardingGuide
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersDataSource
import com.woocommerce.android.ui.woopos.orders.WooPosOrdersInMemoryCache
import com.woocommerce.android.ui.woopos.settings.details.store.WooPosSettingsReceiptRepository
import com.woocommerce.android.ui.woopos.tab.WooPosCanBeLaunchedInTab
import com.woocommerce.android.ui.woopos.tab.WooPosLaunchability
import com.woocommerce.android.ui.woopos.tab.WooPosLaunchabilityRefreshPolicy.UseCacheAndRefresh
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Rule
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.Test

@ExperimentalCoroutinesApi
class WooPosSplashViewModelTest {
    private val productsDataSource: WooPosProductsDataSource = mock()
    private val ordersCache: WooPosOrdersInMemoryCache = mock()
    private val ordersDataSource: WooPosOrdersDataSource = mock()
    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val rolesAnalytics: WooPosRolesAnalyticsTracker = mock {
        on { loadedProperties() }.thenReturn(emptyMap())
    }
    private val popularProductsProvider: WooPosPopularProductsProvider = mock()
    private val posCanBeLaunchedInTab: WooPosCanBeLaunchedInTab = mock()
    private val preferencesRepository: com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository =
        mock()
    private val getWooCoreVersion: GetWooCorePluginCachedVersion = mock()
    private val isWooBelowCatalogFixVersion: WooPosIsWooBelowCatalogFixVersion = mock()
    private val receiptPrintingEnabled: WooPosReceiptPrintingEnabled = mock()
    private val receiptRepository: WooPosSettingsReceiptRepository = mock()
    private val shouldShowOnboardingGuide: WooPosShouldShowOnboardingGuide = mock()
    private val time: DateTimeProvider = mock()

    @Rule
    @JvmField
    val coroutinesTestRule = WooPosCoroutineTestRule()

    @Before
    fun setup() = runTest {
        whenever(posCanBeLaunchedInTab(UseCacheAndRefresh)).thenReturn(WooPosLaunchability.Launchable)
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )
        whenever(productsDataSource.fallBackToRemoteDueToCatalogBlock()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )
        whenever(productsDataSource.getCurrentSyncStrategy())
            .thenReturn(WooPosProductsDataSource.SyncStrategy.LOCAL_CATALOG_FILE)
        whenever(isWooBelowCatalogFixVersion()).thenReturn(false)
        whenever(ordersDataSource.loadOrders()).thenReturn(emptyFlow())
        whenever(shouldShowOnboardingGuide()).thenReturn(false)
    }

    @Test
    fun `given eligible site and sync in progress, when vm created, then state is Syncing`() = runTest {
        // GIVEN
        whenever(posCanBeLaunchedInTab(UseCacheAndRefresh)).thenReturn(WooPosLaunchability.Launchable)
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Syncing)
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Syncing)
    }

    @Test
    fun `given receipt printing is enabled, when vm created, then the receipt settings are refreshed`() = runTest {
        // GIVEN
        whenever(receiptPrintingEnabled()).thenReturn(true)

        // WHEN
        createSut()

        // THEN
        verify(receiptRepository).getReceiptInfo()
    }

    @Test
    fun `given receipt printing is disabled, when vm created, then the receipt settings are not fetched`() = runTest {
        // WHEN
        createSut()

        // THEN
        verify(receiptRepository, never()).getReceiptInfo()
    }

    @Test
    fun `given site not eligible, when vm created, then the receipt settings are not fetched`() = runTest {
        // GIVEN
        whenever(receiptPrintingEnabled()).thenReturn(true)
        whenever(posCanBeLaunchedInTab(UseCacheAndRefresh)).thenReturn(
            WooPosLaunchability.NotLaunchable(WooPosLaunchability.NonLaunchabilityReason.UnsupportedWooCommerceVersion)
        )

        // WHEN
        createSut()

        // THEN
        verify(receiptRepository, never()).getReceiptInfo()
    }

    @Test
    fun `given site not eligible, when vm created, then state is NotEligible`() = runTest {
        // GIVEN
        whenever(posCanBeLaunchedInTab(UseCacheAndRefresh)).thenReturn(
            WooPosLaunchability.NotLaunchable(WooPosLaunchability.NonLaunchabilityReason.UnsupportedWooCommerceVersion)
        )
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(
            WooPosSplashState.NotEligible(WooPosLaunchability.NonLaunchabilityReason.UnsupportedWooCommerceVersion)
        )
    }

    @Test
    fun `given sync completes, when vm created, then state is Loaded`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Syncing, WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
    }

    @Test
    fun `given products prepopulation completes, when vm created, then state is Loaded`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
    }

    @Test
    fun `given products prepopulation completes, when vm created, then tracks event`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        createSut()

        // THEN
        verify(analyticsTracker).track(any())
    }

    @Test
    fun `when vm created, then calls both product sources`() = runTest {
        // WHEN
        createSut()

        // THEN
        verify(productsDataSource).prepopulateCache()
        verify(popularProductsProvider).fetchAndCachePopularProducts()
    }

    @Test
    fun `when vm created, then clears orders cache`() = runTest {
        // WHEN
        createSut()

        // THEN
        verify(ordersCache).clear()
    }

    @Test
    fun `given product prepopulation fails, when vm created, then state is SyncFailed`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed("Test error"))
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.SyncFailed("Test error"))
    }

    @Test
    fun `given catalog blocked and woo at or above fix version, when vm created, then shows host issue screen`() =
        runTest {
            // GIVEN
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(
                    WooPosPrepopulatingDataStatus.Failed(
                        "Download failed with code: 403",
                        isServerPermissionsError = true
                    )
                )
            )
            whenever(isWooBelowCatalogFixVersion()).thenReturn(false)

            // WHEN
            val sut = createSut()

            // THEN — POS falls back to remote, then surfaces the host issue for the user to acknowledge
            assertThat(sut.state.value).isEqualTo(
                WooPosSplashState.SyncFailed("Download failed with code: 403", isServerPermissionsError = true)
            )
        }

    @Test
    fun `given catalog blocked and woo below fix version, when vm created, then silently loads via remote`() =
        runTest {
            // GIVEN
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(
                    WooPosPrepopulatingDataStatus.Failed(
                        "Download failed with code: 403",
                        isServerPermissionsError = true
                    )
                )
            )
            whenever(isWooBelowCatalogFixVersion()).thenReturn(true)

            // WHEN
            val sut = createSut()

            // THEN
            assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
        }

    @Test
    fun `given catalog blocked and remote fallback also fails, when vm created, then state is SyncFailed`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(
                WooPosPrepopulatingDataStatus.Failed(
                    "Download failed with code: 403",
                    isServerPermissionsError = true
                )
            )
        )
        whenever(productsDataSource.fallBackToRemoteDueToCatalogBlock()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed("Network error"))
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.SyncFailed("Network error"))
    }

    @Test
    fun `given prepopulation fails without server permissions error, when vm created, then SyncFailed is not server permissions error`() =
        runTest {
            // GIVEN
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(WooPosPrepopulatingDataStatus.Failed("Test error"))
            )

            // WHEN
            val sut = createSut()

            // THEN
            assertThat((sut.state.value as WooPosSplashState.SyncFailed).isServerPermissionsError).isFalse()
        }

    @Test
    fun `given popular products fetch fails, when vm created, then state is Loaded`() = runTest {
        // GIVEN
        whenever(popularProductsProvider.fetchAndCachePopularProducts()).thenReturn(
            Result.failure(
                Exception("Test exception")
            )
        )

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
    }

    @Test
    fun `when retry sync succeeds, then state is Loaded`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed(""))
        )
        val sut = createSut()

        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        sut.onRetrySync()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
    }

    @Test
    fun `when retry sync fails, then state is SyncFailed`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed(""))
        )
        val sut = createSut()

        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed("Network error"))
        )

        // WHEN
        sut.onRetrySync()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.SyncFailed("Network error"))
    }

    @Test
    fun `given local catalog enabled and sync required, when sync starts, then tracks LocalCatalogDownloadingScreenShown`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Syncing)
        )

        // WHEN
        createSut()

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.LocalCatalogDownloadingScreenShown)
    }

    @Test
    fun `given local catalog sync fails, when vm created, then tracks SplashScreenErrorShown`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Syncing, WooPosPrepopulatingDataStatus.Failed("Sync error"))
        )

        // WHEN
        createSut()

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.SplashScreenErrorShown)
    }

    @Test
    fun `when retry sync is clicked, then tracks SplashScreenRetryTapped`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed(""))
        )
        val sut = createSut()

        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Completed)
        )

        // WHEN
        sut.onRetrySync()

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.SplashScreenRetryTapped)
    }

    @Test
    fun `given state is Syncing, when exit POS is clicked, then tracks LocalCatalogDownloadingScreenExitPosTapped`() = runTest {
        // GIVEN
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Syncing)
        )
        val sut = createSut()
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Syncing)

        // WHEN
        sut.onExitPosClicked()

        // THEN
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.LocalCatalogDownloadingScreenExitPosTapped)
    }

    @Test
    fun `given host issue screen is shown, when got it is clicked, then enters POS`() = runTest {
        // GIVEN — Woo >= 11 blocked: POS already fell back to remote and is showing the host-issue screen
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(
                WooPosPrepopulatingDataStatus.Failed(
                    "Download failed with code: 403",
                    isServerPermissionsError = true
                )
            )
        )
        whenever(isWooBelowCatalogFixVersion()).thenReturn(false)
        val sut = createSut()
        assertThat(sut.state.value).isInstanceOf(WooPosSplashState.SyncFailed::class.java)

        // WHEN
        sut.onContinueWithBasicSyncClicked()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
        verify(analyticsTracker).track(WooPosAnalyticsEvent.Event.CatalogBlockedContinueWithBasicSyncTapped)
    }

    @Test
    fun `given catalog blocked, when vm created, then tracks LocalCatalogBlockedFellBackToRemote with version`() =
        runTest {
            // GIVEN
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(
                    WooPosPrepopulatingDataStatus.Failed(
                        "Download failed with code: 403",
                        isServerPermissionsError = true
                    )
                )
            )
            whenever(isWooBelowCatalogFixVersion()).thenReturn(true)
            whenever(getWooCoreVersion()).thenReturn("10.9.0")

            // WHEN
            createSut()

            // THEN
            verify(analyticsTracker).track(
                WooPosAnalyticsEvent.Event.LocalCatalogBlockedFellBackToRemote("10.9.0")
            )
        }

    @Test
    fun `given the onboarding guide should show, when vm created, then the guide shows and the catalog is not synced`() =
        runTest {
            // GIVEN
            whenever(shouldShowOnboardingGuide()).thenReturn(true)

            // WHEN
            val sut = createSut()

            // THEN
            assertThat(sut.state.value).isEqualTo(WooPosSplashState.OnboardingGuide)
            verify(productsDataSource, never()).prepopulateCache()
            verify(popularProductsProvider, never()).fetchAndCachePopularProducts()
        }

    @Test
    fun `given site not eligible, when vm created, then the onboarding guide is not checked`() = runTest {
        // GIVEN
        whenever(posCanBeLaunchedInTab(UseCacheAndRefresh)).thenReturn(
            WooPosLaunchability.NotLaunchable(WooPosLaunchability.NonLaunchabilityReason.UnsupportedWooCommerceVersion)
        )
        whenever(shouldShowOnboardingGuide()).thenReturn(true)

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isInstanceOf(WooPosSplashState.NotEligible::class.java)
        verify(shouldShowOnboardingGuide, never()).invoke()
    }

    @Test
    fun `given the onboarding guide shows, when it is completed, then the catalog syncs and POS loads`() = runTest {
        // GIVEN
        whenever(shouldShowOnboardingGuide()).thenReturn(true)
        val sut = createSut()

        // WHEN
        sut.onOnboardingGuideCompleted()

        // THEN
        verify(productsDataSource).prepopulateCache()
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
    }

    @Test
    fun `given the onboarding guide was completed, when POS loads, then loaded is tracked as after the guide`() =
        runTest {
            // GIVEN
            whenever(shouldShowOnboardingGuide()).thenReturn(true)
            val sut = createSut()

            // WHEN
            sut.onOnboardingGuideCompleted()

            // THEN
            assertThat(trackedLoadedEvent().properties).containsEntry("after_onboarding_guide", "true")
        }

    @Test
    fun `given the onboarding guide was completed, when POS loads, then waiting time starts at Start selling`() =
        runTest {
            // GIVEN
            whenever(time.now()).thenReturn(0L, 60_000L, 65_000L)
            whenever(shouldShowOnboardingGuide()).thenReturn(true)
            val sut = createSut()

            // WHEN
            sut.onOnboardingGuideCompleted()

            // THEN
            assertThat(trackedLoadedEvent().properties).containsEntry("waiting_time", "5.0")
        }

    @Test
    fun `given no onboarding guide, when POS loads, then loaded is tracked as not after the guide`() = runTest {
        // GIVEN
        whenever(time.now()).thenReturn(0L, 3_000L)

        // WHEN
        createSut()

        // THEN
        assertThat(trackedLoadedEvent().properties)
            .containsEntry("after_onboarding_guide", "false")
            .containsEntry("waiting_time", "3.0")
    }

    @Test
    fun `given the sync after the guide failed, when retry succeeds, then loaded is tracked as not after the guide`() =
        runTest {
            // GIVEN
            whenever(shouldShowOnboardingGuide()).thenReturn(true)
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(WooPosPrepopulatingDataStatus.Failed(""))
            )
            val sut = createSut()
            sut.onOnboardingGuideCompleted()
            whenever(productsDataSource.prepopulateCache()).thenReturn(
                flowOf(WooPosPrepopulatingDataStatus.Completed)
            )

            // WHEN
            sut.onRetrySync()

            // THEN
            assertThat(trackedLoadedEvent().properties).containsEntry("after_onboarding_guide", "false")
        }

    @Test
    fun `given the guide is not showing, when it is completed, then POS doesn't load again`() = runTest {
        // GIVEN
        val sut = createSut()

        // WHEN
        sut.onOnboardingGuideCompleted()

        // THEN
        verify(productsDataSource).prepopulateCache()
    }

    @Test
    fun `given catalog fallback with a pending PIN snapshot, when sync completes, then POS is already loaded`() = runTest {
        // GIVEN
        val snapshotReady = CompletableDeferred<Unit>()
        whenever(rolesAnalytics.loadedProperties()).doSuspendableAnswer {
            snapshotReady.await()
            mapOf("access_control_mode" to "local")
        }
        whenever(productsDataSource.prepopulateCache()).thenReturn(
            flowOf(WooPosPrepopulatingDataStatus.Failed("blocked", isServerPermissionsError = true))
        )
        whenever(isWooBelowCatalogFixVersion()).thenReturn(true)

        // WHEN
        val sut = createSut()

        // THEN
        assertThat(sut.state.value).isEqualTo(WooPosSplashState.Loaded)
        verify(ordersDataSource).loadOrders()
        verify(analyticsTracker, never()).track(any<WooPosAnalyticsEvent.Event.Loaded>())
        snapshotReady.complete(Unit)
        runCurrent()
        assertThat(trackedLoadedEvent().properties).containsEntry("access_control_mode", "local")
    }

    private fun createSut(): WooPosSplashViewModel {
        return WooPosSplashViewModel(
            productsDataSource,
            popularProductsProvider,
            analyticsTracker,
            rolesAnalytics,
            posCanBeLaunchedInTab,
            ordersCache,
            ordersDataSource,
            preferencesRepository,
            getWooCoreVersion,
            isWooBelowCatalogFixVersion,
            receiptPrintingEnabled,
            receiptRepository,
            shouldShowOnboardingGuide,
            CoroutineScope(coroutinesTestRule.testDispatcher),
            time,
        )
    }

    private suspend fun trackedLoadedEvent(): WooPosAnalyticsEvent.Event.Loaded {
        val captor = argumentCaptor<IAnalyticsEvent>()
        verify(analyticsTracker, atLeastOnce()).track(captor.capture())
        return captor.allValues.filterIsInstance<WooPosAnalyticsEvent.Event.Loaded>().single()
    }
}
