package com.woocommerce.android.config

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.OnChangedException
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.wordpress.android.fluxc.store.mobile.FeatureFlagsStore
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WPComRemoteFeatureFlagRepository @Inject constructor(
    private val featureFlagsStore: FeatureFlagsStore,
    private val appPrefsWrapper: AppPrefsWrapper
) {
    companion object {
        private const val PLATFORM_NAME = "android"
    }

    // Fetches and clears run one at a time, so the last one started is the last one to write to the cache.
    private val cacheMutex = Mutex()

    /**
     * Fetches the latest state of all remote feature flags from backend. Behind-the-scene also automatically
     * saves data to DB.
     * @param appVersion (Optional) In the backend, a remote feature flag can be set with various rules based on
     * app version. This parameter can be used to work with those rules.
     */
    suspend fun fetchAndCacheFeatureFlags(appVersion: String = ""): Result<Unit> = cacheMutex.withLock {
        // Empty string are parameters not used by this app.
        val result = featureFlagsStore.fetchFeatureFlags(
            buildNumber = "",
            deviceId = getOrGenerateDeviceId(),
            identifier = "",
            marketingVersion = appVersion,
            platform = PLATFORM_NAME
        )
        if (result.isError) {
            WooLog.e(WooLog.T.UTILS, "Error fetching WPCom remote feature flags: ${result.error}")

            Result.failure(OnChangedException(result.error, result.error.message))
        } else {
            WooLog.i(WooLog.T.UTILS, "Successfully fetched WPCom remote feature flags")
            Result.success(Unit)
        }
    }

    suspend fun clearCachedFeatureFlags() {
        cacheMutex.withLock { featureFlagsStore.clearFeatureFlags() }
    }

    private fun getOrGenerateDeviceId(): String =
        appPrefsWrapper.remoteFeatureFlagsDeviceId.ifEmpty {
            UUID.randomUUID().toString().also { appPrefsWrapper.remoteFeatureFlagsDeviceId = it }
        }
}
