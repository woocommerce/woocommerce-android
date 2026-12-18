package com.woocommerce.android.config

import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.GetAppVersionName
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel

@OptIn(ExperimentalCoroutinesApi::class)
class LoggedOutFeatureFlagsFetcherTest : BaseUnitTest() {
    private val remoteFeatureFlagRepository: WPComRemoteFeatureFlagRepository = mock()
    private val selectedSite: SelectedSite = mock()
    private val appVersionName: GetAppVersionName = mock()

    private val sut = LoggedOutFeatureFlagsFetcher(
        remoteFeatureFlagRepository = remoteFeatureFlagRepository,
        selectedSite = selectedSite,
        appVersionName = appVersionName,
        appCoroutineScope = CoroutineScope(coroutinesTestRule.testDispatcher)
    )

    @Before
    fun setup() = testBlocking {
        whenever(selectedSite.getOrNull()).thenReturn(null)
        whenever(appVersionName()).thenReturn(APP_VERSION)
        whenever(remoteFeatureFlagRepository.fetchAndCacheFeatureFlags(any())).thenReturn(Result.success(Unit))
    }

    @Test
    fun `given no site is selected, when fetchInBackground, then flags are fetched with the app version`() =
        testBlocking {
            sut.fetchInBackground()

            verify(remoteFeatureFlagRepository).fetchAndCacheFeatureFlags(APP_VERSION)
        }

    @Test
    fun `given a site is selected, when fetchInBackground, then flags are not fetched`() = testBlocking {
        whenever(selectedSite.getOrNull()).thenReturn(SiteModel())

        sut.fetchInBackground()

        verify(remoteFeatureFlagRepository, never()).fetchAndCacheFeatureFlags(any())
    }

    @Test
    fun `given a site is selected before the job runs, when fetchInBackground, then flags are not fetched`() =
        testBlocking {
            val deferredSut = LoggedOutFeatureFlagsFetcher(
                remoteFeatureFlagRepository = remoteFeatureFlagRepository,
                selectedSite = selectedSite,
                appVersionName = appVersionName,
                appCoroutineScope = CoroutineScope(StandardTestDispatcher(testScheduler))
            )
            deferredSut.fetchInBackground()

            whenever(selectedSite.getOrNull()).thenReturn(SiteModel())
            advanceUntilIdle()

            verify(remoteFeatureFlagRepository, never()).fetchAndCacheFeatureFlags(any())
        }

    @Test
    fun `given a fetch is in progress, when cancel, then the fetch is cancelled`() = testBlocking {
        val fetchCancelled = CompletableDeferred<Unit>()
        remoteFeatureFlagRepository.stub {
            on { fetchAndCacheFeatureFlags(any()) } doSuspendableAnswer {
                try {
                    awaitCancellation()
                } finally {
                    fetchCancelled.complete(Unit)
                }
            }
        }
        sut.fetchInBackground()

        sut.cancel()

        assertThat(fetchCancelled.isCompleted).isTrue()
    }

    @Test
    fun `given a fetch is in progress, when fetchInBackground, then the previous fetch is cancelled`() =
        testBlocking {
            val firstFetchCancelled = CompletableDeferred<Unit>()
            remoteFeatureFlagRepository.stub {
                on { fetchAndCacheFeatureFlags(any()) } doSuspendableAnswer {
                    try {
                        awaitCancellation()
                    } finally {
                        firstFetchCancelled.complete(Unit)
                    }
                } doReturn Result.success(Unit)
            }
            sut.fetchInBackground()

            sut.fetchInBackground()

            assertThat(firstFetchCancelled.isCompleted).isTrue()
            verify(remoteFeatureFlagRepository, times(2)).fetchAndCacheFeatureFlags(APP_VERSION)
        }

    private companion object {
        const val APP_VERSION = "1.0.0"
    }
}
