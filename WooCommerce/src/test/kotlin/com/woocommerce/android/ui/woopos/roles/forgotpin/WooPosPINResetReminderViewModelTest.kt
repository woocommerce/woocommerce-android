package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminderViewModel.Host
import com.woocommerce.android.ui.woopos.roles.forgotpin.WooPosPINResetReminderViewModel.Presentation
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSession
import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent.Event
import com.woocommerce.android.ui.woopos.util.analytics.WooPosRolesAnalyticsTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosPINResetReminderViewModelTest {
    @get:Rule
    val coroutineRule = WooPosCoroutineTestRule()

    private val analytics: WooPosRolesAnalyticsTracker = mock()
    private val reminder: WooPosPINResetReminder = mock {
        on { isCurrent(PENDING) } doReturn true
        on { consume(PENDING) } doReturn true
    }
    private val scopeChanges = MutableStateFlow(0)
    private val accessSession: WooPosAccessSession = mock {
        on { approvalScopeChanges } doReturn scopeChanges.map { Unit }
        on { canSetUpPINs() } doReturn true
    }

    @Test
    fun `given a pending reminder, when the host is blocked, then the check waits until it can present`() = runTest {
        // GIVEN
        whenever(reminder.findPending()).thenReturn(PENDING)
        val viewModel = WooPosPINResetReminderViewModel(reminder, accessSession, analytics)
        val blockedHosts = listOf(
            HOST.copy(isWindowFocused = false),
            HOST.copy(isHomeResumed = false),
            HOST.copy(isShowingProducts = false),
            HOST.copy(hasOpenDialog = true),
        )

        // WHEN
        blockedHosts.forEach { host ->
            viewModel.onHostChanged(host)
            runCurrent()
        }

        // THEN
        assertThat(viewModel.state.value.isVisible).isFalse()
        verify(reminder, never()).findPending()

        // WHEN
        viewModel.onHostChanged(HOST)
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Ready(PENDING))
        verify(reminder, never()).consume(any())
    }

    @Test
    fun `given a check in flight, when focus is lost, then a late result cannot appear`() = runTest {
        // GIVEN
        val result = CompletableDeferred<WooPosPINResetReminder.Pending?>()
        whenever(reminder.findPending()).doSuspendableAnswer { result.await() }
        val viewModel = WooPosPINResetReminderViewModel(reminder, accessSession, analytics)
        viewModel.onHostChanged(HOST)
        runCurrent()

        // WHEN
        viewModel.onHostChanged(HOST.copy(isWindowFocused = false))
        runCurrent()
        result.complete(PENDING)
        runCurrent()

        // THEN
        assertThat(viewModel.state.value.isVisible).isFalse()
        verify(reminder, never()).consume(any())
    }

    @Test
    fun `given a shown reminder, when focus is lost and regained, then the same reminder returns`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()
        viewModel.onShown()

        // WHEN
        viewModel.onHostChanged(HOST.copy(isWindowFocused = false))
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Presented(PENDING, isVisible = false))
        assertThat(viewModel.acknowledge()).isFalse()

        // WHEN
        viewModel.onHostChanged(HOST)
        runCurrent()
        viewModel.onShown()
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Presented(PENDING, isVisible = true))
        verify(reminder, never()).consume(any())
        verify(analytics).track(Event.PINRecoveryReminderShown)
        verify(reminder, times(1)).findPending()
    }

    @Test
    fun `given a pending reminder, when it is shown, then it stays pending until a choice is made`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()

        // WHEN
        viewModel.onShown()
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Presented(PENDING, isVisible = true))
        verify(analytics).track(Event.PINRecoveryReminderShown)
        verify(reminder, never()).consume(any())
    }

    @Test
    fun `given a shown reminder, when access changes, then it hides and returns only for the same identity`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()
        viewModel.onShown()

        // WHEN
        whenever(accessSession.canSetUpPINs()).thenReturn(false)
        scopeChanges.value++
        runCurrent()

        // THEN
        assertThat(viewModel.state.value.isVisible).isFalse()

        // WHEN
        whenever(accessSession.canSetUpPINs()).thenReturn(true)
        whenever(reminder.isCurrent(PENDING)).thenReturn(false)
        scopeChanges.value++
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Dismissed)
    }

    @Test
    fun `given a shown reminder, when POS locks before access updates, then the lock dismissal does not acknowledge`() =
        runTest {
            // GIVEN
            val viewModel = readyViewModel()
            runCurrent()
            viewModel.onShown()

            // WHEN
            whenever(accessSession.canSetUpPINs()).thenReturn(false)
            val acknowledged = viewModel.acknowledge()
            runCurrent()

            // THEN
            assertThat(acknowledged).isFalse()
            assertThat(viewModel.state.value).isEqualTo(Presentation.Presented(PENDING, isVisible = true))
            verify(reminder, never()).consume(any())
        }

    @Test
    fun `given an unopened reminder, when the host becomes blocked, then it is not acknowledged`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()

        // WHEN
        viewModel.onHostChanged(HOST.copy(hasOpenDialog = true))
        viewModel.onShown()
        runCurrent()

        // THEN
        assertThat(viewModel.state.value.isVisible).isFalse()
        verify(reminder, never()).consume(any())
    }

    @Test
    fun `given a shown reminder, when dismissed, then it is acknowledged and does not return on a focus change`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()
        viewModel.onShown()
        viewModel.acknowledge()

        // WHEN
        viewModel.onHostChanged(HOST.copy(isWindowFocused = false))
        runCurrent()
        viewModel.onHostChanged(HOST)
        runCurrent()

        // THEN
        assertThat(viewModel.state.value).isEqualTo(Presentation.Dismissed)
        verify(reminder).consume(PENDING)
        verify(reminder, times(1)).findPending()
    }

    @Test
    fun `given a shown reminder, when Set up PINs is pressed twice, then only the first press opens Security and acknowledges`() = runTest {
        // GIVEN
        val viewModel = readyViewModel()
        runCurrent()
        viewModel.onShown()

        // WHEN
        val first = viewModel.acknowledge()
        val second = viewModel.acknowledge()
        runCurrent()

        // THEN
        assertThat(first).isTrue()
        assertThat(second).isFalse()
        assertThat(viewModel.state.value).isEqualTo(Presentation.Dismissed)
        verify(reminder, times(1)).consume(PENDING)
    }

    private suspend fun readyViewModel(): WooPosPINResetReminderViewModel {
        whenever(reminder.findPending()).thenReturn(PENDING)
        return WooPosPINResetReminderViewModel(reminder, accessSession, analytics).apply { onHostChanged(HOST) }
    }

    private companion object {
        val PENDING = WooPosPINResetReminder.Pending("reminder-key")
        val HOST = Host(isWindowFocused = true, isHomeResumed = true, isShowingProducts = true, hasOpenDialog = false)
    }
}
