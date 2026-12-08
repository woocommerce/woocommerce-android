package com.woocommerce.android.ui.woopos.root

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.woocommerce.android.model.Notification
import com.woocommerce.android.notifications.NotificationChannelType
import com.woocommerce.android.notifications.NotificationSource
import com.woocommerce.android.notifications.WooNotificationBuilder
import com.woocommerce.android.notifications.WooNotificationType
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.appwidgets.WidgetUtils
import com.woocommerce.android.ui.appwidgets.stats.today.TodayStatsWidgetProvider
import com.woocommerce.android.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Debug-only harness: posts push-style and local notifications through the production notification builder. */
@AndroidEntryPoint
class WooPosEntryTestNotificationReceiver : BroadcastReceiver() {
    @Inject lateinit var builder: WooNotificationBuilder

    @Inject lateinit var selectedSite: SelectedSite

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val siteId = selectedSite.getOrNull()?.siteId ?: return
        val notification = Notification(
            uniqueId = System.currentTimeMillis(),
            remoteNoteId = 1L,
            remoteSiteId = siteId,
            icon = null,
            noteTitle = "Spike ${intent.getStringExtra(EXTRA_KIND)}",
            noteMessage = "Entry harness",
            noteType = WooNotificationType.NewOrder,
            channelType = NotificationChannelType.NEW_ORDER,
        )
        when (intent.getStringExtra(EXTRA_KIND)) {
            "push" -> builder.buildAndDisplayWooNotification(
                PUSH_ID,
                notification,
                NotificationSource.WOO_DRIVEN,
                null,
                false,
            )
            "local" -> builder.buildAndDisplayLocalNotification(
                LOCAL_ID,
                notification.copy(noteType = WooNotificationType.LocalReminder, tag = "spike"),
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.FIELD_LOCAL_NOTIFICATION, notification)
                },
            )
            "widget" -> WidgetUtils.getWidgetTapPendingIntent(context, TodayStatsWidgetProvider.WIDGET_NAME).send()
        }
    }

    private companion object {
        const val EXTRA_KIND = "kind"
        const val PUSH_ID = 46081
        const val LOCAL_ID = 46082
    }
}
