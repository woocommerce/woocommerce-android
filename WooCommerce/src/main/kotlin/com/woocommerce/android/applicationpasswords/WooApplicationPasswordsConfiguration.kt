package com.woocommerce.android.applicationpasswords

import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.BuildConfig
import com.woocommerce.android.util.BuildConfigWrapper
import com.woocommerce.android.util.DeviceInfo
import jakarta.inject.Inject
import org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords.ApplicationPasswordsConfiguration

class WooApplicationPasswordsConfiguration @Inject constructor(
    private val appPrefs: AppPrefsWrapper,
    private val buildConfigWrapper: BuildConfigWrapper,
) : ApplicationPasswordsConfiguration {
    override val applicationName: String =
        "${BuildConfig.APPLICATION_ID}.app-client.${DeviceInfo.name.toApplicationPasswordSafeDeviceName()}"

    override suspend fun isEnabledForJetpackAccess(): Boolean =
        !buildConfigWrapper.isSupportSession && appPrefs.jetpackAppPasswordsEnabled
}

internal fun String.toApplicationPasswordSafeDeviceName(): String =
    replace(' ', '-')
        .replace('/', '-')
        .replace('\\', '-')
