package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.ui.appwidgets.WidgetUpdater
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.payments.cardreader.ClearCardReaderDataAction
import javax.inject.Inject

/** Signs out with the same steps as Settings → Log out, and records a PIN reset reminder for this account and store. */
class WooPosForgotPINSignOut @Inject constructor(
    private val reminder: WooPosPINResetReminder,
    private val accountRepository: AccountRepository,
    private val clearCardReaderData: ClearCardReaderDataAction,
    private val notificationMessageHandler: NotificationMessageHandler,
    private val statsWidgetUpdaters: WidgetUpdater.StatsWidgetUpdaters,
) {
    suspend operator fun invoke(): Boolean {
        // Recorded first: logout clears the account and store that identify the reminder.
        val reminderKey = reminder.record()
        val isSignedOut = runCatching { accountRepository.logout() }.getOrDefault(false)
        if (!isSignedOut) {
            reminderKey?.let { reminder.withdraw(it) }
            return false
        }
        runCatching { clearCardReaderData() }
        notificationMessageHandler.removeAllNotificationsFromSystemsBar()
        statsWidgetUpdaters.updateTodayWidget()
        return true
    }
}
