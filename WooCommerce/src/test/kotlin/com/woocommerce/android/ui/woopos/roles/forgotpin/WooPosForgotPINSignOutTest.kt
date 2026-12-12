package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.ui.appwidgets.WidgetUpdater
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.payments.cardreader.ClearCardReaderDataAction
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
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
    private val analytics: WooPosRolesAnalyticsTracker = mock()
    private val reminder: WooPosPINResetReminder = mock {
        on { savePending() } doReturn PENDING_REMINDER
    }
    private val accountRepository: AccountRepository = mock()
    private val clearCardReaderData: ClearCardReaderDataAction = mock()
    private val statsWidgetUpdaters: WidgetUpdater.StatsWidgetUpdaters = mock()
    private val signOut = WooPosForgotPINSignOut(
        reminder,
        accountRepository,
        clearCardReaderData,
        statsWidgetUpdaters,
        analytics,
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
            inOrder(analytics, reminder, accountRepository, clearCardReaderData) {
                verify(analytics).track(Event.ForgotPINSignOutTapped)
                verify(reminder).savePending()
                verify(accountRepository).logout()
                verify(clearCardReaderData).invoke()
            }
            verify(reminder, never()).removePending(any())
            verify(statsWidgetUpdaters).updateTodayWidget()
        }

    @Test
    fun `given logout fails, when signing out, then the reminder is removed and POS data stays`() = runTest {
        // GIVEN
        whenever(accountRepository.logout()).thenReturn(false)

        // WHEN
        val result = signOut()

        // THEN
        assertThat(result).isFalse()
        verify(reminder).removePending(PENDING_REMINDER)
        verify(clearCardReaderData, never()).invoke()
    }

    @Test
    fun `given logout throws, when signing out, then the pending reminder is removed`() =
        runTest {
            // GIVEN
            whenever(accountRepository.logout()).thenThrow(IllegalStateException())

            // WHEN
            val result = signOut()

            // THEN
            assertThat(result).isFalse()
            verify(reminder).removePending(PENDING_REMINDER)
            verify(clearCardReaderData, never()).invoke()
        }

    @Test
    fun `given the reminder can't be recorded, when signing out, then sign-out still completes`() = runTest {
        // GIVEN
        whenever(reminder.savePending()).thenReturn(null)
        whenever(accountRepository.logout()).thenReturn(true)

        // WHEN
        val result = signOut()

        // THEN
        assertThat(result).isTrue()
        verify(accountRepository).logout()
    }

    @Test
    fun `given a post sign-out step fails, when signing out, then sign-out still succeeds`() = runTest {
        // GIVEN
        whenever(accountRepository.logout()).thenReturn(true)
        whenever(clearCardReaderData.invoke()).thenThrow(IllegalStateException())

        // WHEN
        val result = signOut()

        // THEN
        assertThat(result).isTrue()
        verify(statsWidgetUpdaters).updateTodayWidget()
    }

    private companion object {
        val PENDING_REMINDER = WooPosPINResetReminder.Pending("reminder-key")
    }
}
