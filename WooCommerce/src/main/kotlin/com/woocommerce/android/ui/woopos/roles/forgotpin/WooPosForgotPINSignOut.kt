package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.ui.appwidgets.WidgetUpdater
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.payments.cardreader.ClearCardReaderDataAction
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import com.woocommerce.android.util.WooLog
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class WooPosForgotPINSignOut @Inject constructor(
    private val reminder: WooPosPINResetReminder,
    private val accountRepository: AccountRepository,
    private val clearCardReaderData: ClearCardReaderDataAction,
    private val statsWidgetUpdaters: WidgetUpdater.StatsWidgetUpdaters,
    private val analytics: WooPosRolesAnalyticsTracker,
) {
    suspend operator fun invoke(): Boolean {
        analytics.track(Event.ForgotPINSignOutTapped)
        val pendingReminder = reminder.savePending()
        val isSignedOut = try {
            accountRepository.logout()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            WooLog.e(WooLog.T.POS, "Forgot PIN sign-out failed: ${e.javaClass.simpleName}")
            false
        }
        if (!isSignedOut) {
            pendingReminder?.let { reminder.removePending(it) }
            return false
        }
        runCatching { clearCardReaderData() }
        runCatching { statsWidgetUpdaters.updateTodayWidget() }
        return true
    }
}
