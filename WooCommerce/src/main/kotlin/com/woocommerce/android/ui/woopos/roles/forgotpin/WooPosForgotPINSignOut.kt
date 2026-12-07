package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.ui.appwidgets.WidgetUpdater
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.payments.cardreader.ClearCardReaderDataAction
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class WooPosForgotPINSignOut @Inject constructor(
    private val reminder: WooPosPINResetReminder,
    private val accountRepository: AccountRepository,
    private val clearCardReaderData: ClearCardReaderDataAction,
    private val notificationMessageHandler: NotificationMessageHandler,
    private val statsWidgetUpdaters: WidgetUpdater.StatsWidgetUpdaters,
) {
    suspend operator fun invoke(): Boolean {
        val pendingReminder = reminder.savePending()
        val isSignedOut = try {
            accountRepository.logout()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // Logout may fail after removing the PINs.
            WooLog.e(WooLog.T.POS, "Forgot PIN sign-out failed: ${e.javaClass.simpleName}")
            return false
        }
        if (!isSignedOut) {
            pendingReminder?.let { reminder.removePending(it) }
            return false
        }
        runCatching { clearCardReaderData() }
        runCatching { notificationMessageHandler.removeAllNotificationsFromSystemsBar() }
        runCatching { statsWidgetUpdaters.updateTodayWidget() }
        return true
    }
}
