package com.woocommerce.android.ui.woopos.roles.forgotpin

import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private val reminder: WooPosPINResetReminder = mock {
        on { markShown(any()) } doReturn true
    }

    @Test
    fun `given a due reminder, when POS can present it, then it is shown`() = runTest {
        // GIVEN
        whenever(reminder.findPending()).thenReturn(PENDING)
        val viewModel = WooPosPINResetReminderViewModel(reminder)

        // WHEN
        viewModel.onEligibilityChanged(true)

        // THEN
        assertThat(viewModel.state.value).isEqualTo(PENDING)
        verify(reminder, never()).markShown(any())
    }

    @Test
    fun `given no due reminder, when POS can present it, then nothing is shown`() = runTest {
        // GIVEN
        val viewModel = WooPosPINResetReminderViewModel(reminder)

        // WHEN
        viewModel.onEligibilityChanged(true)

        // THEN
        assertThat(viewModel.state.value).isNull()
    }

    @Test
    fun `given a check in flight, when POS can no longer present it, then the result is not shown`() = runTest {
        // GIVEN
        val result = CompletableDeferred<WooPosPINResetReminder.Pending?>()
        whenever(reminder.findPending()).doSuspendableAnswer { result.await() }
        val viewModel = WooPosPINResetReminderViewModel(reminder)
        viewModel.onEligibilityChanged(true)

        // WHEN
        viewModel.onEligibilityChanged(false)
        result.complete(PENDING)

        // THEN
        assertThat(viewModel.state.value).isNull()
        verify(reminder, never()).markShown(any())
    }

    @Test
    fun `given a check in flight, when eligibility repeats, then the reminder is checked once`() = runTest {
        // GIVEN
        val result = CompletableDeferred<WooPosPINResetReminder.Pending?>()
        whenever(reminder.findPending()).doSuspendableAnswer { result.await() }
        val viewModel = WooPosPINResetReminderViewModel(reminder)

        // WHEN
        viewModel.onEligibilityChanged(true)
        viewModel.onEligibilityChanged(true)
        result.complete(PENDING)
        viewModel.onEligibilityChanged(true)

        // THEN
        verify(reminder, times(1)).findPending()
        assertThat(viewModel.state.value).isEqualTo(PENDING)
    }

    @Test
    fun `given the reminder is shown, when it appears, then the store marks it as seen and it stays visible`() =
        runTest {
            // GIVEN
            val viewModel = shownViewModel()

            // WHEN
            viewModel.onShown()

            // THEN
            verify(reminder).markShown(PENDING)
            assertThat(viewModel.state.value).isEqualTo(PENDING)
        }

    @Test
    fun `given the account or store changed, when the reminder appears, then it is hidden`() = runTest {
        // GIVEN
        whenever(reminder.markShown(PENDING)).thenReturn(false)
        val viewModel = shownViewModel()

        // WHEN
        viewModel.onShown()

        // THEN
        assertThat(viewModel.state.value).isNull()
    }

    @Test
    fun `given POS can no longer present the reminder, when it is hidden before it appears, then it is not seen`() =
        runTest {
            // GIVEN
            val viewModel = shownViewModel()

            // WHEN
            viewModel.onEligibilityChanged(false)
            viewModel.onShown()

            // THEN
            assertThat(viewModel.state.value).isNull()
            verify(reminder, never()).markShown(any())
        }

    @Test
    fun `given the reminder, when Set up PINs is confirmed twice, then only the first confirmation opens Security`() =
        runTest {
            // GIVEN
            val viewModel = shownViewModel()

            // WHEN
            val first = viewModel.confirm()
            val second = viewModel.confirm()

            // THEN
            assertThat(first).isTrue()
            assertThat(second).isFalse()
            assertThat(viewModel.state.value).isNull()
        }

    @Test
    fun `given the reminder, when dismissed, then it closes without opening Security`() = runTest {
        // GIVEN
        val viewModel = shownViewModel()
        viewModel.onShown()

        // WHEN
        viewModel.dismiss()

        // THEN
        assertThat(viewModel.state.value).isNull()
        assertThat(viewModel.confirm()).isFalse()
    }

    private suspend fun shownViewModel(): WooPosPINResetReminderViewModel {
        whenever(reminder.findPending()).thenReturn(PENDING)
        return WooPosPINResetReminderViewModel(reminder).apply { onEligibilityChanged(true) }
    }

    private companion object {
        val PENDING = WooPosPINResetReminder.Pending("reminder-key")
    }
}
