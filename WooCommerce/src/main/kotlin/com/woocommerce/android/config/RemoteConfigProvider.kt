package com.woocommerce.android.config

interface RemoteConfigProvider {
    fun <T : Any> value(key: RemoteConfigKey<T>): T
}
