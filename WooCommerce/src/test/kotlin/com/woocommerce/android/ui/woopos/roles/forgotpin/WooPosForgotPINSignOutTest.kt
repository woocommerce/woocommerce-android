package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.notifications.push.NotificationMessageHandler
import com.woocommerce.android.ui.appwidgets.WidgetUpdater
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.payments.cardreader.ClearCardReaderDataAction
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class WooPosForgotPINSignOutTest {
    private val reminder: WooPosPINResetReminder = mock {
        on { record() } doReturn KEY
    }
    private val accountRepository: AccountRepository = mock()
    private val clearCardReaderData: ClearCardReaderDataAction = mock()
    private val notificationMessageHandler: NotificationMessageHandler = mock()
    private val statsWidgetUpdaters: WidgetUpdater.StatsWidgetUpdaters = mock()
    private val signOut = WooPosForgotPINSignOut(
        reminder,
        accountRepository,
        clearCardReaderData,
        notificationMessageHandler,
        statsWidgetUpdaters,
    )

    @Test
    fun `given logout succeeds, when signing out, then the reminder is recorded before the existing logout`() =
        runTest {
            // GIVEN
            whenever(accountRepository.logout()).thenReturn(true)

            // WHEN
            val result = signOut()

            // THEN
            assertThat(result).isTrue()
            inOrder(reminder, accountRepository, clearCardReaderData) {
                verify(reminder).record()
                verify(accountRepository).logout()
                verify(clearCardReaderData).invoke()
            }
            verify(reminder, never()).withdraw(any())
            verify(notificationMessageHandler).removeAllNotificationsFromSystemsBar()
            verify(statsWidgetUpdaters).updateTodayWidget()
        }

    @Test
    fun `given logout fails, when signing out, then the reminder is withdrawn and POS data stays`() = runTest {
        // GIVEN
        whenever(accountRepository.logout()).thenReturn(false)

        // WHEN
        val result = signOut()

        // THEN
        assertThat(result).isFalse()
        verify(reminder).withdraw(KEY)
        verify(clearCardReaderData, never()).invoke()
    }

    @Test
    fun `given logout throws, when signing out, then the reminder is withdrawn`() = runTest {
        // GIVEN
        whenever(accountRepository.logout()).thenThrow(IllegalStateException())

        // WHEN
        val result = signOut()

        // THEN
        assertThat(result).isFalse()
        verify(reminder).withdraw(KEY)
    }

    private companion object {
        const val KEY = "reminder-key"
    }
}
