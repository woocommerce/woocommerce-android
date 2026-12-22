package com.woocommerce.android.support.requests

import androidx.lifecycle.SavedStateHandle
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.support.help.HelpOrigin
import com.woocommerce.android.support.requests.SupportRequestFormViewModel.RequestCreationFailed
import com.woocommerce.android.support.requests.SupportRequestFormViewModel.RequestCreationSucceeded
import com.woocommerce.android.support.requests.SupportRequestFormViewModel.ShowSupportIdentityInputDialog
import com.woocommerce.android.support.requests.SupportRequestFormViewModel.SupportIdentityPrompt
import com.woocommerce.android.support.zendesk.AiChatHandoff
import com.woocommerce.android.support.zendesk.TicketType
import com.woocommerce.android.support.zendesk.ZendeskException.IdentityNotSetException
import com.woocommerce.android.support.zendesk.ZendeskSettings
import com.woocommerce.android.support.zendesk.ZendeskTicketRepository
import com.woocommerce.android.tools.SelectedSite
import com.woocommerce.android.ui.aisupportchat.AiSupportChatAnalyticsTracker
import com.woocommerce.android.ui.aisupportchat.AiSupportChatTicketAnalyticsContext
import com.woocommerce.android.ui.aisupportchat.AiSupportChatTicketRoute
import com.woocommerce.android.util.runAndCaptureValues
import com.woocommerce.android.viewmodel.BaseUnitTest
import com.woocommerce.android.viewmodel.MultiLiveEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.wordpress.android.fluxc.model.SiteModel
import zendesk.support.Request

@ExperimentalCoroutinesApi
internal class SupportRequestFormViewModelTest : BaseUnitTest() {
    private lateinit var sut: SupportRequestFormViewModel
    private lateinit var zendeskTicketRepository: ZendeskTicketRepository
    private lateinit var zendeskSettings: ZendeskSettings
    private lateinit var selectedSite: SelectedSite
    private lateinit var tracks: AnalyticsTrackerWrapper
    private lateinit var aiSupportChatAnalyticsTracker: AiSupportChatAnalyticsTracker
    private val savedState = SavedStateHandle()

    @Before
    fun setUp() {
        configureMocks(requestResult = Result.success(Request()))
    }

    @Test
    fun `when all fields are filled, then submit button is enabled`() = testBlocking {
        // Given
        val isSubmitButtonEnabled = mutableListOf<Boolean>()
        sut.isSubmitButtonEnabled.observeForever {
            isSubmitButtonEnabled.add(it)
        }

        // When
        sut.onSubjectChanged("subject")
        sut.onMessageChanged("message")
        sut.onSiteAddressChanged("siteAddress")
        sut.onHelpOptionSelected(TicketType.MobileApp)

        // Then
        assertThat(isSubmitButtonEnabled).hasSize(2)
        assertThat(isSubmitButtonEnabled[0]).isFalse
        assertThat(isSubmitButtonEnabled[1]).isTrue
    }

    @Test
    fun `when text fields are empty, then submit button is disabled`() = testBlocking {
        // Given
        val isSubmitButtonEnabled = mutableListOf<Boolean>()
        sut.isSubmitButtonEnabled.observeForever {
            isSubmitButtonEnabled.add(it)
        }

        // When
        sut.onSubjectChanged("")
        sut.onMessageChanged("")
        sut.onSiteAddressChanged("")
        sut.onHelpOptionSelected(TicketType.MobileApp)

        // Then
        assertThat(isSubmitButtonEnabled).hasSize(1)
        assertThat(isSubmitButtonEnabled[0]).isFalse
    }

    @Test
    fun `when view is loading, then submit button is disabled`() = testBlocking {
        // Given
        val isSubmitButtonEnabled = mutableListOf<Boolean>()
        sut.isSubmitButtonEnabled.observeForever {
            isSubmitButtonEnabled.add(it)
        }

        // When
        sut.onSubjectChanged("subject")
        sut.onMessageChanged("message")
        sut.onSiteAddressChanged("site Address")
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(isSubmitButtonEnabled).hasSize(4)
        assertThat(isSubmitButtonEnabled[0]).isFalse
        assertThat(isSubmitButtonEnabled[1]).isTrue
        assertThat(isSubmitButtonEnabled[2]).isFalse
        assertThat(isSubmitButtonEnabled[3]).isTrue
    }

    @Test
    fun `when view is loading, then request is triggered and isRequestLoading is updated`() = testBlocking {
        // Given
        val isRequestLoading = mutableListOf<Boolean>()
        sut.isRequestLoading.observeForever {
            isRequestLoading.add(it)
        }

        // When
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(isRequestLoading).hasSize(3)
        assertThat(isRequestLoading[0]).isFalse
        assertThat(isRequestLoading[1]).isTrue
        assertThat(isRequestLoading[2]).isFalse
        verify(
            zendeskTicketRepository,
            times(1)
        ).createRequest(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `when submit request is triggered without a help option selected, then ignore the request`() = testBlocking {
        // Given
        val isRequestLoading = mutableListOf<Boolean>()
        sut.isRequestLoading.observeForever {
            isRequestLoading.add(it)
        }

        // When
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(isRequestLoading).hasSize(1)
        assertThat(isRequestLoading[0]).isFalse
        verify(
            zendeskTicketRepository,
            never()
        ).createRequest(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `when submit request succeed, then trigger the expected event`() = testBlocking {
        // Given
        val event = mutableListOf<MultiLiveEvent.Event>()
        sut.event.observeForever {
            event.add(it)
        }

        // When
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(event).hasSize(1)
        assertThat(event[0]).isEqualTo(RequestCreationSucceeded)
        verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_NEW_REQUEST_CREATED)
    }

    @Test
    fun `when submit request fails, then trigger the expected event`() = testBlocking {
        // Given
        configureMocks(requestResult = Result.failure(Exception()))
        val event = mutableListOf<MultiLiveEvent.Event>()
        sut.event.observeForever {
            event.add(it)
        }

        // When
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(event).hasSize(1)
        assertThat(event[0]).isEqualTo(RequestCreationFailed)
        verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_NEW_REQUEST_FAILED)
    }

    @Test
    fun `when submit request fails with identity error, then trigger the expected event`() = testBlocking {
        // Given
        configureMocks(requestResult = Result.failure(IdentityNotSetException))
        val event = mutableListOf<MultiLiveEvent.Event>()
        sut.event.observeForever {
            event.add(it)
        }

        // When
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

        // Then
        assertThat(event).hasSize(1)
        assertThat(event[0]).isInstanceOf(ShowSupportIdentityInputDialog::class.java)
        verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_NEW_REQUEST_FAILED)
    }

    @Test
    fun `when onViewCreated is called, then trigger the expected track event`() {
        // When
        sut.onViewCreated()

        // Then
        verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_NEW_REQUEST_VIEWED)
    }

    @Test
    fun `given prefill data, when submit request is triggered, then prefilled values are submitted`() = testBlocking {
        // Given
        val context = mock<android.content.Context>()
        val handoff = AiChatHandoff.create(AI_CHAT_ID, "12345678-1234-4567-89ab-123456789abc")
        sut.onPrefillReceived(
            SupportRequestFormViewModel.Prefill(
                ticketType = TicketType.Payments,
                subject = "WooPayments Support Request",
                siteAddress = "https://example.com",
                message = "Additional details",
                aiChatHandoff = handoff,
                aiSupportChatTranscript = TRANSCRIPT
            )
        )

        // When
        sut.submitSupportRequest(context, HelpOrigin.AI_TROUBLESHOOTING, listOf("in_app_support_escalate"))

        // Then
        verify(zendeskTicketRepository).createRequest(
            context = eq(context),
            origin = eq(HelpOrigin.AI_TROUBLESHOOTING),
            ticketType = eq(TicketType.Payments),
            selectedSite = any(),
            subject = eq("WooPayments Support Request"),
            description = eq("Additional details\n\n$TRANSCRIPT"),
            extraTags = eq(listOf("in_app_support_escalate")),
            siteAddress = eq("https://example.com"),
            diagnosticLog = anyOrNull(),
            aiChatHandoff = eq(handoff)
        )
    }

    @Test
    fun `given no AI chat transcript, when submit request is triggered, then only message is submitted`() =
        testBlocking {
            // Given
            val context = mock<android.content.Context>()
            sut.onPrefillReceived(
                SupportRequestFormViewModel.Prefill(
                    ticketType = TicketType.MobileApp,
                    subject = "Mobile App Support Request",
                    siteAddress = "https://example.com",
                    message = "Additional details"
                )
            )

            // When
            sut.submitSupportRequest(context, HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

            // Then
            verify(zendeskTicketRepository).createRequest(
                context = eq(context),
                origin = eq(HelpOrigin.LOGIN_HELP_NOTIFICATION),
                ticketType = eq(TicketType.MobileApp),
                selectedSite = any(),
                subject = eq("Mobile App Support Request"),
                description = eq("Additional details"),
                extraTags = eq(emptyList()),
                siteAddress = eq("https://example.com"),
                diagnosticLog = anyOrNull(),
                aiChatHandoff = anyOrNull()
            )
        }

    @Test
    fun `given existing form data, when prefill data is received, then existing values are not overwritten`() =
        testBlocking {
            // Given
            val context = mock<android.content.Context>()
            sut.onHelpOptionSelected(TicketType.MobileApp)
            sut.onSubjectChanged("Edited subject")
            sut.onSiteAddressChanged("https://edited.example.com")
            sut.onMessageChanged("Edited message")

            // When
            sut.onPrefillReceived(
                SupportRequestFormViewModel.Prefill(
                    ticketType = TicketType.Payments,
                    subject = "WooPayments Support Request",
                    siteAddress = "https://example.com",
                    message = "Prefilled message",
                    aiSupportChatTranscript = TRANSCRIPT
                )
            )
            sut.submitSupportRequest(context, HelpOrigin.AI_TROUBLESHOOTING, listOf("in_app_support_escalate"))

            // Then
            verify(zendeskTicketRepository).createRequest(
                context = eq(context),
                origin = eq(HelpOrigin.AI_TROUBLESHOOTING),
                ticketType = eq(TicketType.MobileApp),
                selectedSite = any(),
                subject = eq("Edited subject"),
                description = eq("Edited message\n\n$TRANSCRIPT"),
                extraTags = eq(listOf("in_app_support_escalate")),
                siteAddress = eq("https://edited.example.com"),
                diagnosticLog = anyOrNull(),
                aiChatHandoff = anyOrNull()
            )
        }

    @Test
    fun `given an AI chat transcript, when prefill is received, then transcript disclosure is shown`() = testBlocking {
        // Given
        val shouldShowDisclosure = mutableListOf<Boolean>()
        sut.shouldShowTranscriptDisclosure.observeForever { shouldShowDisclosure.add(it) }

        // When
        sut.onPrefillReceived(SupportRequestFormViewModel.Prefill(aiSupportChatTranscript = TRANSCRIPT))

        // Then
        assertThat(shouldShowDisclosure).containsExactly(false, true)
    }

    @Test
    fun `given no AI chat transcript, when prefill is received, then transcript disclosure is hidden`() = testBlocking {
        // Given
        val shouldShowDisclosure = mutableListOf<Boolean>()
        sut.shouldShowTranscriptDisclosure.observeForever { shouldShowDisclosure.add(it) }

        // When
        sut.onPrefillReceived(SupportRequestFormViewModel.Prefill())

        // Then
        assertThat(shouldShowDisclosure).containsExactly(false)
    }

    @Test
    fun `given identity is not set, when the form is opened, then ask for the support identity`() {
        // Given
        whenever(zendeskSettings.isIdentitySet).thenReturn(false)
        whenever(zendeskSettings.supportEmail).thenReturn("email@test.com")
        whenever(zendeskSettings.supportName).thenReturn("test name")

        // When
        val prompts = sut.supportIdentityPrompt.runAndCaptureValues { sut.onFormOpened() }

        // Then
        assertThat(prompts.last())
            .isEqualTo(SupportIdentityPrompt(emailSuggestion = "email@test.com", nameSuggestion = "test name"))
        verify(tracks).track(AnalyticsEvent.SUPPORT_IDENTITY_FORM_VIEWED)
    }

    @Test
    fun `given identity is set, when the form is opened, then do not ask for the support identity`() {
        // Given
        whenever(zendeskSettings.isIdentitySet).thenReturn(true)

        // When
        val prompts = sut.supportIdentityPrompt.runAndCaptureValues { sut.onFormOpened() }

        // Then
        assertThat(prompts.last()).isNull()
    }

    @Test
    fun `given the support identity prompt is shown, when it is cancelled, then the prompt is closed`() {
        // Given
        whenever(zendeskSettings.isIdentitySet).thenReturn(false)
        sut.onFormOpened()

        // When
        val prompts = sut.supportIdentityPrompt.runAndCaptureValues { sut.onSupportIdentityPromptCancelled() }

        // Then
        assertThat(prompts.last()).isNull()
    }

    @Test
    fun `when onSupportIdentityEntered is called, then save the identity and close the prompt without submitting a request`() =
        testBlocking {
            // Given
            val email = "email@test.com"
            val name = "test name"
            whenever(zendeskSettings.isIdentitySet).thenReturn(false)
            sut.onFormOpened()

            // When
            sut.onHelpOptionSelected(TicketType.MobileApp)
            val prompts = sut.supportIdentityPrompt.runAndCaptureValues {
                sut.onSupportIdentityEntered(selectedEmail = email, selectedName = name)
            }

            // Then
            assertThat(prompts.last()).isNull()
            verify(zendeskSettings).supportEmail = email
            verify(zendeskSettings).supportName = name
            verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_IDENTITY_SET)
            verify(zendeskTicketRepository, never())
                .createRequest(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
        }

    @Test
    fun `given ai support chat context, when submit request fails with identity error, then ticket failed analytics are not tracked`() =
        testBlocking {
            // Given
            configureMocks(requestResult = Result.failure(IdentityNotSetException))

            // When
            sut.onHelpOptionSelected(TicketType.MobileApp)
            sut.submitSupportRequest(
                context = mock(),
                helpOrigin = HelpOrigin.AI_TROUBLESHOOTING,
                extraTags = listOf("in_app_support_escalate"),
                aiSupportChatTicketAnalyticsContext = AI_SUPPORT_CHAT_ANALYTICS_CONTEXT
            )

            // Then
            verify(aiSupportChatAnalyticsTracker, never()).trackTicketCreationFailed(any(), any(), any())
        }

    @Test
    fun `when onUserIdentitySet is called, then run the expected actions`() = testBlocking {
        // Given
        val email = "email@test.com"
        val name = "test name"

        // When
        sut.onHelpOptionSelected(TicketType.MobileApp)
        sut.onUserIdentitySet(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList(), null, email, name)

        // Then
        verify(zendeskSettings).supportEmail = email
        verify(zendeskSettings).supportName = name
        verify(tracks, times(1)).track(AnalyticsEvent.SUPPORT_IDENTITY_SET)
        verify(
            zendeskTicketRepository,
            times(1)
        ).createRequest(any(), any(), any(), any(), any(), any(), any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `given ai support chat context, when submit request succeeds, then ticket created analytics are tracked`() =
        testBlocking {
            // When
            sut.onHelpOptionSelected(TicketType.MobileApp)
            sut.submitSupportRequest(
                context = mock(),
                helpOrigin = HelpOrigin.AI_TROUBLESHOOTING,
                extraTags = listOf("in_app_support_escalate"),
                aiSupportChatTicketAnalyticsContext = AI_SUPPORT_CHAT_ANALYTICS_CONTEXT
            )

            // Then
            verify(aiSupportChatAnalyticsTracker).trackTicketCreated(
                route = AiSupportChatTicketRoute.SUPPORT_FORM,
                context = AI_SUPPORT_CHAT_ANALYTICS_CONTEXT
            )
        }

    @Test
    fun `given ai support chat context, when submit request fails, then ticket failed analytics are tracked`() =
        testBlocking {
            // Given
            val error = Exception("Zendesk failed")
            configureMocks(requestResult = Result.failure(error))

            // When
            sut.onHelpOptionSelected(TicketType.MobileApp)
            sut.submitSupportRequest(
                context = mock(),
                helpOrigin = HelpOrigin.AI_TROUBLESHOOTING,
                extraTags = listOf("in_app_support_escalate"),
                aiSupportChatTicketAnalyticsContext = AI_SUPPORT_CHAT_ANALYTICS_CONTEXT
            )

            // Then
            verify(aiSupportChatAnalyticsTracker).trackTicketCreationFailed(
                route = AiSupportChatTicketRoute.SUPPORT_FORM,
                context = AI_SUPPORT_CHAT_ANALYTICS_CONTEXT,
                error = error
            )
        }

    @Test
    fun `given regular support form, when submit request succeeds, then ai chat ticket analytics are not tracked`() =
        testBlocking {
            // When
            sut.onHelpOptionSelected(TicketType.MobileApp)
            sut.submitSupportRequest(mock(), HelpOrigin.LOGIN_HELP_NOTIFICATION, emptyList())

            // Then
            verify(aiSupportChatAnalyticsTracker, never()).trackTicketCreated(any(), any())
        }

    private fun configureMocks(requestResult: Result<Request?>) {
        zendeskSettings = mock()
        tracks = mock()
        aiSupportChatAnalyticsTracker = mock()
        val testSite = SiteModel().apply { id = 123 }
        selectedSite = mock {
            on { getIfExists() }.then { testSite }
        }
        zendeskTicketRepository = mock {
            on {
                createRequest(
                    any(),
                    any(),
                    any(),
                    eq(testSite),
                    any(),
                    any(),
                    any(),
                    any(),
                    anyOrNull(),
                    anyOrNull()
                )
            } doReturn flowOf(requestResult)
        }

        sut = SupportRequestFormViewModel(
            zendeskTicketRepository = zendeskTicketRepository,
            zendeskSettings = zendeskSettings,
            selectedSite = selectedSite,
            tracks = tracks,
            aiSupportChatAnalyticsTracker = aiSupportChatAnalyticsTracker,
            savedState = savedState
        )
    }

    private companion object {
        val AI_SUPPORT_CHAT_ANALYTICS_CONTEXT = AiSupportChatTicketAnalyticsContext(
            entryPoint = "help_and_support",
            supportArea = "mobile-app",
            supportAreaConfidence = "high",
            chatTopic = "woo_mobile_issue_mobile_app"
        )
        const val AI_CHAT_ID = 123L
        const val TRANSCRIPT = "AI support chat transcript"
    }
}
