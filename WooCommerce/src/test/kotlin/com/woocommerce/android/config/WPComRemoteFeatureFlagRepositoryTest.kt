package com.woocommerce.android.config

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.FeatureFlagsError
import org.wordpress.android.fluxc.network.rest.wpcom.mobile.FeatureFlagsErrorType
import org.wordpress.android.fluxc.store.mobile.FeatureFlagsStore

@OptIn(ExperimentalCoroutinesApi::class)
class WPComRemoteFeatureFlagRepositoryTest : BaseUnitTest() {
    private val featureFlagStore: FeatureFlagsStore = mock()
    private val appPrefsWrapper: AppPrefsWrapper = mock {
        on { remoteFeatureFlagsDeviceId } doReturn DEVICE_ID
    }
    private lateinit var sut: WPComRemoteFeatureFlagRepository

    @Before
    fun setup() {
        sut = WPComRemoteFeatureFlagRepository(
            featureFlagStore,
            appPrefsWrapper
        )
    }

    @Test
    fun `given fetching success, when fetchAndCacheFeatureFlags is called, then get success Result`() =
        testBlocking {
            val fetchResult = mapOf("key" to true)
            whenever(featureFlagStore.fetchFeatureFlags(any(), any(), any(), any(), any()))
                .thenReturn(FeatureFlagsStore.FeatureFlagsResult(fetchResult))

            val result = sut.fetchAndCacheFeatureFlags()
            assertThat(result.isSuccess).isTrue()
        }

    @Test
    fun `given fetching failure, when fetchAndCacheFeatureFlags is called, then get failure Result`() =
        testBlocking {
            whenever(featureFlagStore.fetchFeatureFlags(any(), any(), any(), any(), any()))
                .thenReturn(
                    FeatureFlagsStore.FeatureFlagsResult(FeatureFlagsError(FeatureFlagsErrorType.GENERIC_ERROR))
                )

            val result = sut.fetchAndCacheFeatureFlags()
            assertThat(result.isFailure).isTrue()
        }

    @Test
    fun `given a stored device id, when fetchAndCacheFeatureFlags is called, then it is sent as the device id`() =
        testBlocking {
            whenever(featureFlagStore.fetchFeatureFlags(any(), any(), any(), any(), any()))
                .thenReturn(FeatureFlagsStore.FeatureFlagsResult(emptyMap()))

            sut.fetchAndCacheFeatureFlags()

            verify(featureFlagStore).fetchFeatureFlags(
                buildNumber = any(),
                deviceId = eq(DEVICE_ID),
                identifier = any(),
                marketingVersion = any(),
                platform = any()
            )
        }

    @Test
    fun `given no stored device id, when fetchAndCacheFeatureFlags is called, then one is generated and stored`() =
        testBlocking {
            whenever(appPrefsWrapper.remoteFeatureFlagsDeviceId).thenReturn("")
            whenever(featureFlagStore.fetchFeatureFlags(any(), any(), any(), any(), any()))
                .thenReturn(FeatureFlagsStore.FeatureFlagsResult(emptyMap()))

            sut.fetchAndCacheFeatureFlags()

            val deviceIdCaptor = argumentCaptor<String>()
            verify(appPrefsWrapper).remoteFeatureFlagsDeviceId = deviceIdCaptor.capture()
            assertThat(deviceIdCaptor.firstValue).isNotEmpty()
            verify(featureFlagStore).fetchFeatureFlags(
                buildNumber = any(),
                deviceId = eq(deviceIdCaptor.firstValue),
                identifier = any(),
                marketingVersion = any(),
                platform = any()
            )
        }

    @Test
    fun `when clearCachedFeatureFlags is called, then the store clears the cached flags`() = testBlocking {
        sut.clearCachedFeatureFlags()

        verify(featureFlagStore).clearFeatureFlags()
    }

    @Test
    fun `given a fetch is in progress, when clearCachedFeatureFlags is called, then it clears after the fetch ends`() =
        testBlocking {
            val fetchDone = CompletableDeferred<Unit>()
            featureFlagStore.stub {
                on { fetchFeatureFlags(any(), any(), any(), any(), any()) } doSuspendableAnswer {
                    fetchDone.await()
                    FeatureFlagsStore.FeatureFlagsResult(emptyMap())
                }
            }
            launch { sut.fetchAndCacheFeatureFlags() }

            val clearJob = launch { sut.clearCachedFeatureFlags() }
            verify(featureFlagStore, never()).clearFeatureFlags()

            fetchDone.complete(Unit)
            clearJob.join()
            verify(featureFlagStore).clearFeatureFlags()
        }

    private companion object {
        const val DEVICE_ID = "device-id"
    }
}
