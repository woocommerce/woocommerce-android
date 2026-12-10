package com.woocommerce.android.notifications.push

import com.woocommerce.android.config.RemoteConfigKeys
import com.woocommerce.android.config.WPComRemoteConfigRepository
import com.woocommerce.android.extensions.isVersionAtLeast
import com.woocommerce.android.util.FetchActiveWCPluginVersion
import com.woocommerce.android.util.GetWooCorePluginCachedVersion
import org.wordpress.android.fluxc.model.SiteModel
import javax.inject.Inject

class CheckWooPluginPushNotificationsSupport @Inject constructor(
    private val fetchActiveWCPluginVersion: FetchActiveWCPluginVersion,
    private val getWooCorePluginCachedVersion: GetWooCorePluginCachedVersion,
    private val remoteConfigRepository: WPComRemoteConfigRepository
) {
    suspend operator fun invoke(site: SiteModel, forceRefresh: Boolean): Result {
        val wcVersion = if (forceRefresh) {
            fetchActiveWCPluginVersion(site)
        } else {
            getWooCorePluginCachedVersion(site)
        } ?: return Result.Error

        val minimumVersion = remoteConfigRepository.value(RemoteConfigKeys.PushNotificationsMinWooVersion)
        return if (wcVersion.isVersionAtLeast(minimumVersion)) {
            Result.Compatible
        } else {
            Result.UpdateRequired(currentVersion = wcVersion)
        }
    }

    sealed interface Result {
        data object Compatible : Result
        data class UpdateRequired(val currentVersion: String) : Result
        data object Error : Result
    }
}
