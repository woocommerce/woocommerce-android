package com.woocommerce.android.config

import com.woocommerce.android.di.AppCoroutineScope
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.util.GetAppVersionName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LoggedOutFeatureFlagsFetcher @Inject constructor(
    private val remoteFeatureFlagRepository: WPComRemoteFeatureFlagRepository,
    private val selectedSite: SelectedSite,
    private val appVersionName: GetAppVersionName,
    @AppCoroutineScope private val appCoroutineScope: CoroutineScope,
) {
    private var job: Job? = null

    fun fetchInBackground() {
        replaceJob {
            if (selectedSite.getOrNull() == null) {
                remoteFeatureFlagRepository.fetchAndCacheFeatureFlags(appVersionName())
            }
        }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
    }

    @Synchronized
    private fun replaceJob(block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        job = appCoroutineScope.launch(block = block)
    }
}
