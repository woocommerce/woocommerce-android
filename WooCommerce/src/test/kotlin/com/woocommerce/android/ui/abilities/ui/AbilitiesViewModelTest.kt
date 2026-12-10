package com.woocommerce.android.ui.abilities.ui

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.R
import com.woocommerce.android.model.UiString.UiStringRes
import com.woocommerce.android.model.UiString.UiStringText
import com.woocommerce.android.ui.abilities.domain.AbilitiesFixtures
import com.woocommerce.android.ui.abilities.domain.AbilitiesRepository
import com.woocommerce.android.ui.abilities.domain.AbilityFile
import com.woocommerce.android.ui.abilities.domain.AbilityResult
import com.woocommerce.android.ui.abilities.domain.OrderCard
import com.woocommerce.android.ui.abilities.domain.SaveAbilityFile
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.LaunchUrlInChromeTab
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.ShowUiStringSnackbar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AbilitiesViewModelTest : BaseUnitTest() {
    private val repository: AbilitiesRepository = mock()
    private val saveAbilityFile: SaveAbilityFile = mock()
    private val viewModel = AbilitiesViewModel(
        savedState = SavedStateHandle(),
        repository = repository,
        saveAbilityFile = saveAbilityFile,
    )

    @Before
    fun setUp() = testBlocking {
        whenever(repository.getOrderCards(any(), any())).thenReturn(CARDS)
    }

    @Test
    fun `given an order with cards, when start, then shows them`() = testBlocking {
        // WHEN
        viewModel.start(ORDER_ID)

        // THEN
        assertThat(viewModel.state.value.cards).isEqualTo(CARDS)
    }

    @Test
    fun `given no order is selected, when start, then requests nothing`() = testBlocking {
        // WHEN
        viewModel.start(orderId = 0L)

        // THEN
        verifyNoInteractions(repository)
    }

    @Test
    fun `given already started, when start again, then does not reload`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)

        // WHEN
        viewModel.start(ORDER_ID)

        // THEN
        verify(repository, times(1)).getOrderCards(ORDER_ID)
    }

    @Test
    fun `given not started, when refresh, then requests nothing`() = testBlocking {
        // WHEN
        viewModel.refresh()

        // THEN
        verifyNoInteractions(repository)
    }

    @Test
    fun `given the cards stop loading, when refresh, then hides the cards`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)
        whenever(repository.getOrderCards(ORDER_ID)).thenReturn(emptyList())

        // WHEN
        viewModel.refresh()

        // THEN
        assertThat(viewModel.state.value.cards).isEmpty()
    }

    @Test
    fun `given started, when refresh with forceRefresh, then passes it on`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)

        // WHEN
        viewModel.refresh(forceRefresh = true)

        // THEN
        verify(repository).getOrderCards(ORDER_ID, forceRefresh = true)
    }

    @Test
    fun `when onLinkClicked, then opens the url`() = testBlocking {
        // WHEN
        viewModel.onLinkClicked(URL)

        // THEN
        assertThat(viewModel.event.value).isEqualTo(LaunchUrlInChromeTab(URL))
    }

    @Test
    fun `given an action with inputs, when tapped, then opens a form with the defaults and runs nothing`() =
        testBlocking {
            // WHEN
            givenOpenForm(ADD_TRACKING, "add-tracking")

            // THEN
            val form = viewModel.state.value.form
            assertThat(form?.title).isEqualTo("Add tracking")
            assertThat(form?.fields?.map { it.key }).containsExactly("provider", "tracking_number", "date_shipped")
            assertThat(form?.values).isEqualTo(mapOf("date_shipped" to "2026-12-08"))
            assertThat(viewModel.state.value.isBusy).isFalse
            verify(repository, never()).run(any(), any(), any())
        }

    @Test
    fun `given the ability can't be loaded, when an action is tapped, then shows an error`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)

        // WHEN
        val events = viewModel.event.runAndCaptureValues { viewModel.onActionClicked(ADD_TRACKING) }

        // THEN
        assertThat(events).containsExactly(ShowUiStringSnackbar(UiStringRes(R.string.error_generic)))
        assertThat(viewModel.state.value.isBusy).isFalse
    }

    @Test
    fun `given an unsupported input, when an action is tapped, then says it isn't available and opens no form`() =
        testBlocking {
            // GIVEN
            viewModel.start(ORDER_ID)
            val schema = AbilitiesFixtures.json("""{ "properties": { "items": { "type": "array" } } }""")
            whenever(repository.getAbility(ADD_TRACKING.ability))
                .thenReturn(AbilitiesFixtures.ability("add-tracking").copy(inputSchema = schema))

            // WHEN
            val events = viewModel.event.runAndCaptureValues { viewModel.onActionClicked(ADD_TRACKING) }

            // THEN
            assertThat(events)
                .containsExactly(ShowUiStringSnackbar(UiStringRes(R.string.abilities_action_unavailable)))
            assertThat(viewModel.state.value.form).isNull()
        }

    @Test
    fun `given required fields are blank, when the form is submitted, then marks them and runs nothing`() =
        testBlocking {
            // GIVEN
            givenOpenForm(ADD_TRACKING, "add-tracking")
            viewModel.onFormValueChanged("tracking_number", "  ")

            // WHEN
            viewModel.onFormSubmitted()

            // THEN
            assertThat(viewModel.state.value.form?.missing).containsExactlyInAnyOrder("provider", "tracking_number")
            verify(repository, never()).run(any(), any(), any())
        }

    @Test
    fun `given a complete form, when submitted, then runs once, shows the message and reloads the cards`() =
        testBlocking {
            // GIVEN
            givenOpenForm(ADD_TRACKING, "add-tracking")
            givenRunResult(AbilityResult.Success(message = "Added."))
            viewModel.onFormValueChanged("provider", "UPS")
            viewModel.onFormValueChanged("tracking_number", " 1Z ")

            // WHEN
            val events = viewModel.event.runAndCaptureValues { viewModel.onFormSubmitted() }

            // THEN
            verify(repository, times(1)).run(
                ability = AbilitiesFixtures.ability("add-tracking"),
                orderId = ORDER_ID,
                input = mapOf("provider" to "UPS", "tracking_number" to "1Z", "date_shipped" to "2026-12-08"),
            )
            verify(repository, times(2)).getOrderCards(ORDER_ID)
            assertThat(events).containsExactly(ShowUiStringSnackbar(UiStringText("Added.")))
            assertThat(viewModel.state.value).isEqualTo(AbilitiesUiState(cards = CARDS))
        }

    @Test
    fun `given an action is running, when tapping again, then runs and loads nothing more`() = testBlocking {
        // GIVEN
        givenOpenForm(ISSUE_INVOICE, "issue-invoice")
        val result = CompletableDeferred<AbilityResult>()
        whenever(repository.run(any(), any(), any())).doSuspendableAnswer { result.await() }
        viewModel.onFormSubmitted()

        // WHEN
        viewModel.onFormSubmitted()
        viewModel.onFormDismissed()
        viewModel.onActionClicked(ADD_TRACKING)

        // THEN
        assertThat(viewModel.state.value.running).isEqualTo(ISSUE_INVOICE)
        assertThat(viewModel.state.value.form).isNotNull
        verify(repository, times(1)).run(any(), any(), any())
        verify(repository, never()).getAbility(ADD_TRACKING.ability)

        result.complete(AbilityResult.Success())
        assertThat(viewModel.state.value.isBusy).isFalse
    }

    @Test
    fun `given the store refuses, when the form is submitted, then shows its message and keeps the values`() =
        testBlocking {
            // GIVEN
            givenOpenForm(ISSUE_INVOICE, "issue-invoice")
            givenRunResult(AbilityResult.Failure("Already issued."))
            viewModel.onFormValueChanged("note", "Thanks")

            // WHEN
            viewModel.onFormSubmitted()

            // THEN
            val form = viewModel.state.value.form
            assertThat(form?.error).isEqualTo(UiStringText("Already issued."))
            assertThat(form?.values).isEqualTo(mapOf("document_type" to "invoice", "note" to "Thanks"))
            assertThat(viewModel.state.value.isBusy).isFalse
        }

    @Test
    fun `given a destructive action on an item, when tapped, then runs only after the confirmation`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)
        givenAbility(DELETE_TRACKING, "delete-tracking")
        givenRunResult(AbilityResult.Success(message = "Deleted."))

        // WHEN
        viewModel.onActionClicked(DELETE_TRACKING)

        // THEN
        assertThat(viewModel.state.value.confirmation).isEqualTo(
            AbilityConfirmation(
                title = "Delete tracking",
                itemTitle = "1Z999AA10123456784",
                description = "The tracking number will be removed from the order.",
            )
        )
        verify(repository, never()).run(any(), any(), any())

        // WHEN
        viewModel.onConfirmed()
        viewModel.onConfirmed()

        // THEN
        verify(repository, times(1))
            .run(AbilitiesFixtures.ability("delete-tracking"), ORDER_ID, DELETE_TRACKING.input)
    }

    @Test
    fun `given a confirmation after a form, when dismissed, then returns to the form and runs nothing`() =
        testBlocking {
            // GIVEN
            givenOpenForm(CANCEL_INVOICE, "cancel-invoice")
            viewModel.onFormValueChanged("reason", "Wrong address")
            viewModel.onFormSubmitted()

            // WHEN
            viewModel.onConfirmationDismissed()

            // THEN
            assertThat(viewModel.state.value.confirmation).isNull()
            assertThat(viewModel.state.value.form?.values).isEqualTo(mapOf("reason" to "Wrong address"))
            verify(repository, never()).run(any(), any(), any())
        }

    @Test
    fun `given no form, when the store refuses, then shows its message in a snackbar`() = testBlocking {
        // GIVEN
        viewModel.start(ORDER_ID)
        givenAbility(DELETE_TRACKING, "delete-tracking")
        givenRunResult(AbilityResult.Failure("Already deleted."))
        viewModel.onActionClicked(DELETE_TRACKING)

        // WHEN
        val events = viewModel.event.runAndCaptureValues { viewModel.onConfirmed() }

        // THEN
        assertThat(events).containsExactly(ShowUiStringSnackbar(UiStringText("Already deleted.")))
    }

    @Test
    fun `given the result has a PDF, when the action succeeds, then shows the message and opens it`() = testBlocking {
        // GIVEN
        givenOpenForm(ISSUE_INVOICE, "issue-invoice")
        givenRunResult(AbilityResult.Success(message = "Issued.", file = PDF))
        val file = File("invoice.pdf")
        whenever(saveAbilityFile(PDF)).thenReturn(file)

        // WHEN
        val events = viewModel.event.runAndCaptureValues { viewModel.onFormSubmitted() }

        // THEN
        assertThat(events).containsExactly(
            ShowUiStringSnackbar(UiStringText("Issued.")),
            AbilitiesViewModel.OpenFile(file),
        )
    }

    private suspend fun givenOpenForm(action: OrderCard.Action, fixture: String) {
        viewModel.start(ORDER_ID)
        givenAbility(action, fixture)
        viewModel.onActionClicked(action)
    }

    private suspend fun givenAbility(action: OrderCard.Action, fixture: String) {
        whenever(repository.getAbility(action.ability)).thenReturn(AbilitiesFixtures.ability(fixture))
    }

    private suspend fun givenRunResult(result: AbilityResult) {
        whenever(repository.run(any(), any(), any())).thenReturn(result)
    }

    private companion object {
        const val ORDER_ID = 11L
        val CARDS = listOf(AbilitiesFixtures.INVOICE_CARD, AbilitiesFixtures.TRACKING_CARD)
        val ADD_TRACKING = AbilitiesFixtures.ADD_TRACKING
        val DELETE_TRACKING = AbilitiesFixtures.DELETE_FIRST_TRACKING
        val ISSUE_INVOICE = AbilitiesFixtures.ISSUE_INVOICE
        val CANCEL_INVOICE = AbilitiesFixtures.CANCEL_INVOICE
        val PDF = AbilityFile(filename = "invoice.pdf", mimeType = "application/pdf", contentBase64 = "JVBERg==")
        const val URL = "https://example.com/view-order/11/"
    }
}
