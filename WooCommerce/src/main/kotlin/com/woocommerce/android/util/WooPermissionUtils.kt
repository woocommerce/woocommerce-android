package com.woocommerce.android.util

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build.VERSION_CODES
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

object WooPermissionUtils {
    /*
     * open the device's settings page for this app so the user can edit permissions
     */
    fun showAppSettings(context: Context, openInNewStack: Boolean = true) {
        val intent = Intent()
        intent.action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        val uri = Uri.fromParts("package", context.packageName, null)
        intent.data = uri
        if (openInNewStack) {
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun showAppNotificationSettings(context: Context, openInNewStack: Boolean = true) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (openInNewStack) {
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    fun showNotificationChannelSettings(context: Context, channelId: String) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showAppNotificationSettings(context)
        }
    }

    fun hasFineLocationPermission(context: Context) = context.checkIfPermissionGiven(ACCESS_FINE_LOCATION)

    /**
     * The location permission required for card reader discovery. Stripe Terminal 5.8.0 only needs coarse
     * location for its reporting, and on Android 12+ Bluetooth LE scanning relies on BLUETOOTH_SCAN
     * (neverForLocation), so coarse is sufficient. On Android 11 and below a BLE scan still requires fine
     * location at the OS level, so we keep requesting it there.
     */
    fun cardReaderLocationPermission(): String =
        if (SystemVersionUtils.isAtLeastS()) ACCESS_COARSE_LOCATION else ACCESS_FINE_LOCATION

    fun hasCardReaderLocationPermission(context: Context) =
        context.checkIfPermissionGiven(cardReaderLocationPermission())

    fun shouldShowCardReaderLocationPermissionRationale(activity: Activity): Boolean {
        if (hasCardReaderLocationPermission(activity)) return false

        return ActivityCompat.shouldShowRequestPermissionRationale(activity, cardReaderLocationPermission())
    }

    fun requestCardReaderLocationPermission(launcher: ActivityResultLauncher<String>) {
        launcher.launch(cardReaderLocationPermission())
    }

    @SuppressLint("InlinedApi")
    fun hasLocalNetworkPermission(context: Context) =
        !SystemVersionUtils.isAtLeastCinnamonBun() || context.checkIfPermissionGiven(ACCESS_LOCAL_NETWORK)

    @SuppressLint("InlinedApi")
    fun shouldShowLocalNetworkPermissionRationale(activity: Activity): Boolean {
        if (hasLocalNetworkPermission(activity)) return false

        return ActivityCompat.shouldShowRequestPermissionRationale(activity, ACCESS_LOCAL_NETWORK)
    }

    @SuppressLint("InlinedApi")
    fun requestLocalNetworkPermission(launcher: ActivityResultLauncher<String>) {
        launcher.launch(ACCESS_LOCAL_NETWORK)
    }

    fun hasBluetoothScanPermission(context: Context) =
        SystemVersionUtils.isAtMostR() || context.checkIfPermissionGiven(BLUETOOTH_SCAN)

    fun hasBluetoothConnectPermission(context: Context) =
        SystemVersionUtils.isAtMostR() || context.checkIfPermissionGiven(BLUETOOTH_CONNECT)

    fun requestScanAndConnectBluetoothPermission(launcher: ActivityResultLauncher<Array<String>>) {
        launcher.launch(arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT))
    }

    @RequiresApi(VERSION_CODES.TIRAMISU)
    fun hasNotificationsPermission(context: Context) = context.checkIfPermissionGiven(POST_NOTIFICATIONS)

    @RequiresApi(VERSION_CODES.TIRAMISU)
    fun requestNotificationsPermission(launcher: ActivityResultLauncher<String>) {
        launcher.launch(POST_NOTIFICATIONS)
    }

    @RequiresApi(VERSION_CODES.TIRAMISU)
    fun shouldShowNotificationsRationale(activity: Activity): Boolean {
        if (hasFineLocationPermission(activity)) return false

        return ActivityCompat.shouldShowRequestPermissionRationale(activity, POST_NOTIFICATIONS)
    }

    private fun Context.checkIfPermissionGiven(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
