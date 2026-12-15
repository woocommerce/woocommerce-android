package com.woocommerce.android.ui.login.sessionreplace

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Click
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Flow
import com.woocommerce.android.ui.login.UnifiedLoginTracker.Step
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceViewModel.Event
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceViewModel.UiState
import com.woocommerce.android.util.captureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SessionReplaceViewModelTest : BaseUnitTest() {
    private val accountRepository: AccountRepository = mock {
        on { getCurrentSessionLabel() } doReturn "@owner"
    }
    private val unifiedLoginTracker: UnifiedLoginTracker = mock()

    private fun createViewModel(incomingTarget: String? = "me@example.com") = SessionReplaceViewModel(
        savedState = SavedStateHandle(mapOf(SessionReplaceViewModel.ARG_INCOMING_TARGET to incomingTarget)),
        accountRepository = accountRepository,
        unifiedLoginTracker = unifiedLoginTracker,
    )

    @Test
    fun `given session replace opens, when view model is created, then warning step is tracked with both details`() {
        // GIVEN
        val viewModel = createViewModel()

        // THEN
        verify(unifiedLoginTracker).track(Flow.LOGIN_QR, Step.QR_SESSION_REPLACE_WARNING)
        assertThat(viewModel.uiState.value).isEqualTo(
            UiState.Confirming(
                SessionReplaceAccountDetails(currentSession = "@owner", incomingTarget = "me@example.com")
            )
        )
    }

    @Test
    fun `given confirm, when logout succeeds, then session replaced event is emitted`() = testBlocking {
        // GIVEN
        val viewModel = createViewModel()
        val events = viewModel.event.captureValues()
        whenever(accountRepository.logout()).thenReturn(true)

        // WHEN
        viewModel.onConfirm()
        advanceUntilIdle()

        // THEN
        verify(unifiedLoginTracker).trackClick(Click.SUBMIT)
        assertThat(events.last()).isEqualTo(Event.SessionReplaced)
    }

    @Test
    fun `given confirm, when logout fails, then logout failed state is shown and failure is tracked`() = testBlocking {
        // GIVEN
        val viewModel = createViewModel()
        whenever(accountRepository.logout()).thenReturn(false)

        // WHEN
        viewModel.onConfirm()
        advanceUntilIdle()

        // THEN
        assertThat(viewModel.uiState.value).isEqualTo(UiState.LogoutFailed)
        verify(unifiedLoginTracker).track(Flow.LOGIN_QR, Step.QR_ERROR)
        verify(unifiedLoginTracker).trackFailure("Network:session_replace_logout_failed")
    }

    @Test
    fun `given logout failed, when retry succeeds, then session replaced event is emitted and retry is tracked`() =
        testBlocking {
            // GIVEN
            val viewModel = createViewModel()
            val events = viewModel.event.captureValues()
            whenever(accountRepository.logout()).thenReturn(false, true)
            viewModel.onConfirm()
            advanceUntilIdle()

            // WHEN
            viewModel.onConfirm()
            advanceUntilIdle()

            // THEN
            verify(unifiedLoginTracker).trackClick(Click.QR_RETRY)
            assertThat(events.last()).isEqualTo(Event.SessionReplaced)
        }

    @Test
    fun `given warning shown, when user cancels, then dismissed event is emitted and dismiss is tracked`() {
        // GIVEN
        val viewModel = createViewModel()
        val events = viewModel.event.captureValues()

        // WHEN
        viewModel.onCancel()

        // THEN
        verify(unifiedLoginTracker).trackClick(Click.DISMISS)
        assertThat(events.last()).isEqualTo(Event.Dismissed)
    }

    @Test
    fun `given logout in flight, when user cancels, then cancel is ignored`() = testBlocking {
        // GIVEN
        val viewModel = createViewModel()
        val events = viewModel.event.captureValues()
        val logoutGate = CompletableDeferred<Boolean>()
        whenever(accountRepository.logout()).doSuspendableAnswer { logoutGate.await() }
        viewModel.onConfirm()
        advanceUntilIdle()

        // WHEN
        viewModel.onCancel()

        // THEN
        assertThat(viewModel.uiState.value).isEqualTo(UiState.SigningOut)
        assertThat(events).isEmpty()
        verify(unifiedLoginTracker, never()).trackClick(Click.DISMISS)
    }

    @Test
    fun `given help is tapped, when handled, then show help click is tracked and event is emitted`() {
        // GIVEN
        val viewModel = createViewModel()
        val events = viewModel.event.captureValues()

        // WHEN
        viewModel.onHelpClicked()

        // THEN
        verify(unifiedLoginTracker).trackClick(Click.SHOW_HELP)
        assertThat(events.last()).isEqualTo(Event.ShowHelp)
    }

    @Test
    fun `given logout failed, when user cancels, then dismissed event is emitted and analytics step was error`() =
        testBlocking {
            // GIVEN
            val viewModel = createViewModel()
            val events = viewModel.event.captureValues()
            whenever(accountRepository.logout()).thenReturn(false)
            assertThat(viewModel.currentAnalyticsStep()).isEqualTo(Step.QR_SESSION_REPLACE_WARNING)
            viewModel.onConfirm()
            advanceUntilIdle()
            assertThat(viewModel.currentAnalyticsStep()).isEqualTo(Step.QR_ERROR)

            // WHEN
            viewModel.onCancel()

            // THEN
            verify(unifiedLoginTracker).trackClick(Click.DISMISS)
            assertThat(events.last()).isEqualTo(Event.Dismissed)
        }
}
