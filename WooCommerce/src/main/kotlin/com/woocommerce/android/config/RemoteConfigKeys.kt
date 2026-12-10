package com.woocommerce.android.config

/** Add a key here and to [all]. Every default must be safe on its own. Never rename a wire name. */
object RemoteConfigKeys {
    val PushNotificationsMinWooVersion = RemoteConfigKey.string("push_notifications_min_woo_version", "10.9.2")

    /** Every key, for the debug screen. */
    val all: List<RemoteConfigKey<*>> = listOf(PushNotificationsMinWooVersion)
}
