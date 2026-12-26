package com.woocommerce.android.ui.aisupportchat

import androidx.lifecycle.SavedStateHandle
import com.google.gson.JsonObject
import com.woocommerce.android.R
import com.woocommerce.android.support.zendesk.AiChatHandoff
import com.woocommerce.android.support.zendesk.TicketType
import com.woocommerce.android.ui.aisupportchat.diagnostics.DiagnosticResult
import com.woocommerce.android.ui.aisupportchat.diagnostics.DiagnosticStatus
import com.woocommerce.android.ui.aisupportchat.diagnostics.DiagnosticTest
import com.woocommerce.android.ui.aisupportchat.diagnostics.SuggestedFixAction
import com.woocommerce.android.ui.aisupportchat.diagnostics.SupportDiagnosticsService
import com.woocommerce.android.ui.aisupportchat.diagnostics.SupportIssueType
import com.woocommerce.android.ui.aisupportchat.diagnostics.TestStatus
import com.woocommerce.android.ui.aisupportchat.networking.model.SupportAreaType
import com.woocommerce.android.ui.aisupportchat.networking.model.SupportChatMessage
import com.woocommerce.android.ui.aisupportchat.networking.model.SupportChatResponse
import com.woocommerce.android.ui.aisupportchat.networking.model.SupportChatRole
import com.woocommerce.android.ui.aisupportchat.networking.model.SupportChatSupportArea
import com.woocommerce.android.ui.login.AccountRepository
import com.woocommerce.android.ui.login.unexpectedresponse.LoginUnexpectedResponseFailure
import com.woocommerce.android.ui.troubleshooting.ConnectivityCheckCardData
import com.woocommerce.android.ui.troubleshooting.ConnectivityCheckStatus
import com.woocommerce.android.ui.troubleshooting.ConnectivityCheckType
import com.woocommerce.android.ui.troubleshooting.toConnectivityDiagnosticLog
import com.woocommerce.android.util.WooLog
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event
import com.woocommerce.android.viewmodel.ResourceProvider
import com.woocommerce.android.viewmodel.ScopedViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.wordpress.android.fluxc.network.rest.wpcom.wc.WooError
import javax.inject.Inject

@Suppress("LargeClass")
@HiltViewModel
class AiSupportChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SupportChatRepository,
    private val contextProvider: SupportChatContextProvider,
    private val diagnosticsService: SupportDiagnosticsService,
    private val accountRepository: AccountRepository,
    private val analyticsTracker: AiSupportChatAnalyticsTracker,
    private val resourceProvider: ResourceProvider
) : ScopedViewModel(savedStateHandle) {
    private val _viewState = MutableStateFlow(
        AiSupportChatViewState(
            messages = initialMessages(),
            canPersistChatHistory = accountRepository.isUserLoggedIn()
        )
    )
    val viewState = _viewState.asStateFlow()

    private var localMessageId = 0L
    private var launchModeLoaded = false
    private var resumeLaunchMode: AiSupportChatLaunchMode.Resume? = null
    private val trackedEscalationButtonTriggers = mutableSetOf<AiSupportChatEscalationTrigger>()
    private var didTrackResolutionButtonShown = false
    private var initialStatusReport: String? = null

    fun onLaunchModeLoaded(launchMode: AiSupportChatLaunchMode) {
        if (launchModeLoaded) return
        launchModeLoaded = true
        val entryPoint = launchMode.entryPoint
        _viewState.update {
            it.copy(
                entryPoint = entryPoint,
                siteAddress = launchMode.siteAddress
            )
        }
        analyticsTracker.trackEntryPointTapped(
            entryPoint = entryPoint,
            isAuthenticated = accountRepository.isUserLoggedIn(),
            isResumedChat = launchMode is AiSupportChatLaunchMode.Resume
        )

        when (launchMode) {
            is AiSupportChatLaunchMode.Help -> Unit
            is AiSupportChatLaunchMode.PreLogin -> startFromPreLogin()
            is AiSupportChatLaunchMode.ConnectivityTool -> startFromConnectivityTool(launchMode.checks)
            is AiSupportChatLaunchMode.StoreConnectionError -> startFromStoreConnectionError()
            is AiSupportChatLaunchMode.LoginUnexpectedResponse -> startFromLoginUnexpectedResponse(launchMode.failure)
            is AiSupportChatLaunchMode.Resume -> resumeChat(launchMode)
        }
    }

    fun onInputChanged(input: String) {
        _viewState.update { it.copy(input = input) }
    }

    fun onSendClicked() {
        val state = _viewState.value
        val message = state.input.trim()
        if (message.isBlank() || state.isSending || !state.canSendMessages) return

        launch { sendMessage(message) }
    }

    fun onSendErrorDismissed() {
        _viewState.update { it.copy(showSendError = false) }
    }

    fun onSuggestedFixActionErrorDismissed() {
        _viewState.update { it.copy(showSuggestedFixActionError = false) }
    }

    fun onRetryLoadHistoryClicked() {
        resumeLaunchMode?.let(::resumeChat)
    }

    fun onFeedbackClicked(messageId: Long, rating: AiSupportChatFeedbackRating) {
        val state = _viewState.value
        val chatId = state.chatId ?: return
        val sessionId = state.sessionId ?: return
        if (messageId in state.messageRatings) return

        analyticsTracker.trackFeedbackSubmitted(
            rating = rating,
            entryPoint = state.entryPoint,
            supportArea = state.latestSupportArea,
            userMessageCount = state.userMessageCount
        )

        _viewState.update {
            val updatedRatings = it.messageRatings + (messageId to rating)
            it.copy(
                messageRatings = updatedRatings,
                messages = if (
                    rating == AiSupportChatFeedbackRating.UP &&
                    it.messages.latestBotResponse?.messageId == messageId
                ) {
                    it.messages.appendResolvedPromptIfNeeded()
                } else {
                    it.messages
                }
            )
        }
        trackResolutionButtonShownIfNeeded()

        launch {
            repository.submitFeedback(
                botSlug = state.botSlug,
                chatId = chatId,
                messageId = messageId,
                sessionId = sessionId,
                upvoted = rating == AiSupportChatFeedbackRating.UP
            ).onFailure { error ->
                WooLog.e(WooLog.T.AI, "Submitting AI support chat feedback failed", error)
            }
        }
    }

    fun onMarkResolvedClicked() {
        _viewState.update { it.copy(showMarkResolvedConfirmation = true) }
    }

    fun onMarkResolvedDismissed() {
        _viewState.update { it.copy(showMarkResolvedConfirmation = false) }
    }

    fun onMarkResolvedConfirmed() {
        val chatId = _viewState.value.chatId
        analyticsTracker.trackMarkResolvedTapped()
        _viewState.update {
            it.copy(
                isChatResolved = true,
                showMarkResolvedConfirmation = false,
                showHumanSupportPrompt = false,
                showSendError = false,
                input = ""
            )
        }

        if (chatId != null) {
            launch {
                runCatching {
                    repository.markChatAsResolved(chatId)
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    WooLog.e(WooLog.T.AI, "Marking AI support chat as resolved failed", error)
                }
            }
        }
    }

    fun onContactSupportClicked(source: HumanSupportContactSource, canCreateTicketDirectly: Boolean) {
        val state = _viewState.value
        if (state.hasCreatedTicket || state.isSending) return

        analyticsTracker.trackEscalationTapped(
            source = source,
            entryPoint = state.entryPoint,
            supportArea = state.latestSupportArea,
            userMessageCount = state.userMessageCount
        )

        if (source == HumanSupportContactSource.ERROR_DIALOG) {
            _viewState.update { it.copy(showSendError = false) }
        }
        val chatId = state.chatId
        val userId = accountRepository.getUserAccount()?.userId
        // Both guests and application-password logins can have no WordPress.com account.
        val wasLoggedIn = accountRepository.isUserLoggedIn()
        val signer = AiChatHandoff.Signer(chatId) {
            _viewState.value.takeIf {
                it.chatId == chatId &&
                    accountRepository.isUserLoggedIn() == wasLoggedIn &&
                    accountRepository.getUserAccount()?.userId == userId
            }?.sessionId
        }
        addCloseable(HANDOFF_SIGNER, signer)
        triggerEvent(
            createContactHumanSupportEvent(
                handoff = signer.handoff,
                transcript = state.messages.toTranscript(draftUserMessage = state.input.takeIf { state.showSendError }),
                source = source,
                supportArea = state.latestSupportArea,
                canCreateTicketDirectly = canCreateTicketDirectly
            )
        )
    }

    fun onSupportTicketCreated() {
        getCloseable<AiChatHandoff.Signer>(HANDOFF_SIGNER)?.close()
        val chatId = _viewState.value.chatId
        _viewState.update {
            it.copy(
                input = "",
                hasCreatedTicket = true,
                showHumanSupportPrompt = false,
                showSendError = false
            )
        }

        if (chatId != null) {
            launch {
                runCatching {
                    repository.markChatAsTicketCreated(chatId)
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    WooLog.e(WooLog.T.AI, "Marking AI support chat as ticket created failed", error)
                }
            }
        }
    }

    fun onIssueSelected(issueType: SupportIssueType, issueLabel: String) {
        runDiagnostics(issueType, issueLabel, shouldTrackIssueSelection = true)
    }

    private fun runDiagnostics(
        issueType: SupportIssueType,
        issueLabel: String,
        shouldTrackIssueSelection: Boolean
    ) {
        val state = _viewState.value
        if (!state.canHandleDiagnosticAction) return
        if (shouldTrackIssueSelection) {
            analyticsTracker.trackIssueSelected(issueType = issueType, entryPoint = state.entryPoint)
        }

        _viewState.update {
            it.copy(
                input = "",
                selectedIssueType = issueType,
                selectedIssueLabel = issueLabel,
                isRunningDiagnostics = issueType != SupportIssueType.OTHER,
                hasProceededToChat = issueType == SupportIssueType.OTHER,
                showSendError = false
            )
        }

        if (issueType == SupportIssueType.OTHER) {
            _viewState.update {
                it.copy(
                    messages = selectedIssueMessages(issueLabel).appendPostDiagnosticsGreeting()
                )
            }
            return
        }

        launch {
            diagnosticsService.runDiagnostics(issueType)
                .catch { error ->
                    if (error is CancellationException) throw error
                    handleDiagnosticsFailure(issueType, issueLabel, error)
                }
                .collect { result ->
                    val hasFailure = result.firstFailure != null
                    _viewState.update {
                        it.copy(
                            input = "",
                            selectedIssueType = issueType,
                            selectedIssueLabel = issueLabel,
                            diagnosticResult = result,
                            diagnosticSuggestedActionOverride = null,
                            isRunningDiagnostics = !result.isComplete && !hasFailure,
                            showSendError = false,
                            messages = diagnosticsMessages(result, issueLabel)
                        )
                    }
                    if (result.isComplete || hasFailure) {
                        analyticsTracker.trackTroubleshootingCompleted(
                            issueType = issueType,
                            result = result.toTroubleshootingResult(),
                            failedTest = result.firstFailure?.test
                        )
                    }
                }
        }
    }

    private fun rerunDiagnostics() {
        val state = _viewState.value
        val issueType = state.selectedIssueType ?: return
        val issueLabel = state.selectedIssueLabel ?: return
        runDiagnostics(issueType, issueLabel, shouldTrackIssueSelection = false)
    }

    fun onSuggestedFixActionClicked(action: SuggestedFixAction) {
        val state = _viewState.value
        if (!state.canHandleDiagnosticAction) return

        when (action) {
            SuggestedFixAction.EnableAnalytics -> enableAnalytics()
            SuggestedFixAction.OpenNotificationSettings -> openNotificationSettings()
            SuggestedFixAction.RegisterPushNotifications -> registerPushNotifications()
            SuggestedFixAction.RerunDiagnostics -> rerunDiagnostics()
        }
    }

    private fun openNotificationSettings() {
        _viewState.update {
            it.copy(diagnosticSuggestedActionOverride = SuggestedFixAction.RerunDiagnostics)
        }
        triggerEvent(OpenAppNotificationSettings)
    }

    fun onContinueAfterDiagnosticsClicked() {
        val state = _viewState.value
        if (!state.canHandleDiagnosticAction) return

        _viewState.update {
            it.copy(
                input = "",
                hasProceededToChat = true,
                isRunningDiagnostics = false,
                showSendError = false,
                messages = it.messages.appendPostDiagnosticsGreeting()
            )
        }
    }

    private fun enableAnalytics() {
        launch {
            _viewState.update {
                it.copy(
                    isExecutingFixAction = true,
                    showSuggestedFixActionError = false
                )
            }

            diagnosticsService.enableAnalytics()
                .onSuccess {
                    _viewState.update { it.copy(isExecutingFixAction = false) }
                    rerunDiagnostics()
                }
                .onFailure { error ->
                    WooLog.e(WooLog.T.AI, "Enabling WooCommerce Analytics failed", error)
                    _viewState.update {
                        it.copy(
                            isExecutingFixAction = false,
                            showSuggestedFixActionError = true
                        )
                    }
                }
        }
    }

    private fun registerPushNotifications() {
        launch {
            _viewState.update {
                it.copy(
                    isExecutingFixAction = true,
                    showSuggestedFixActionError = false
                )
            }

            diagnosticsService.registerPushNotifications()
                .onSuccess {
                    _viewState.update { it.copy(isExecutingFixAction = false) }
                    rerunDiagnostics()
                }
                .onFailure { error ->
                    WooLog.e(WooLog.T.AI, "Registering push notifications failed", error)
                    _viewState.update {
                        it.copy(
                            isExecutingFixAction = false,
                            showSuggestedFixActionError = true
                        )
                    }
                }
        }
    }

    private fun startFromPreLogin() {
        _viewState.update {
            it.copy(
                input = "",
                messages = listOf(greetingMessage()),
                loginContext = AiSupportChatLoginContext.DuringLogin(contextProvider.buildLoginContext()),
                hasStartedChat = true,
                hasProceededToChat = true,
                canPersistChatHistory = false,
                showSendError = false
            )
        }
    }

    private fun startFromConnectivityTool(checks: List<ConnectivityCheckCardData>) {
        val result = checks.toDiagnosticResult()
        _viewState.update {
            it.copy(
                input = "",
                messages = listOf(greetingMessage()),
                selectedIssueType = SupportIssueType.OTHER,
                diagnosticResult = result,
                diagnosticLog = checks.toConnectivityDiagnosticLog(),
                hasProceededToChat = true,
                canPersistChatHistory = accountRepository.isUserLoggedIn(),
                showSendError = false
            )
        }
    }

    private fun startFromStoreConnectionError() {
        val result = DiagnosticResult(
            issueType = SupportIssueType.OTHER,
            statuses = listOf(
                DiagnosticStatus(
                    test = DiagnosticTest.STORE_CONNECTION,
                    status = TestStatus.Failed(technicalDetails = STORE_CONNECTION_ERROR_DETAIL)
                )
            )
        )
        _viewState.update {
            it.copy(
                input = "",
                messages = listOf(greetingMessage()),
                selectedIssueType = SupportIssueType.OTHER,
                diagnosticResult = result,
                launchExtraTags = listOf(STORE_CONNECTION_ERROR_DETAIL),
                hasProceededToChat = true,
                hasStartedChat = true,
                canPersistChatHistory = accountRepository.isUserLoggedIn(),
                showSendError = false
            )
        }
        launch {
            sendMessage(resourceProvider.getString(R.string.ai_support_chat_store_connection_error_message))
        }
    }

    private fun startFromLoginUnexpectedResponse(failure: LoginUnexpectedResponseFailure) {
        val result = DiagnosticResult(
            issueType = SupportIssueType.OTHER,
            statuses = listOf(
                DiagnosticStatus(
                    test = DiagnosticTest.STORE_CONNECTION,
                    status = TestStatus.Failed(technicalDetails = failure.supportDetails)
                )
            )
        )
        _viewState.update {
            it.copy(
                input = resourceProvider.getString(R.string.ai_support_chat_login_unexpected_response_message),
                messages = listOf(greetingMessage()),
                selectedIssueType = SupportIssueType.OTHER,
                diagnosticResult = result,
                diagnosticLog = failure.supportDetails,
                loginContext = AiSupportChatLoginContext.DuringLogin(contextProvider.buildLoginContext()),
                launchExtraTags = listOf(LoginUnexpectedResponseFailure.SUPPORT_TAG),
                hasProceededToChat = true,
                hasStartedChat = true,
                canPersistChatHistory = accountRepository.isUserLoggedIn(),
                showSendError = false
            )
        }
    }

    private fun resumeChat(launchMode: AiSupportChatLaunchMode.Resume) {
        resumeLaunchMode = launchMode
        _viewState.update {
            it.copy(
                input = "",
                messages = emptyList(),
                chatId = launchMode.chatId,
                sessionId = launchMode.sessionId,
                botSlug = launchMode.botSlug,
                hasProceededToChat = true,
                hasStartedChat = true,
                hasCreatedTicket = launchMode.hasCreatedTicket,
                isChatResolved = launchMode.isResolved,
                launchExtraTags = launchMode.extraTags,
                isLoadingHistory = true,
                showSendError = false,
                showLoadHistoryError = false
            )
        }

        launch {
            repository.fetchChat(
                botSlug = launchMode.botSlug,
                chatId = launchMode.chatId,
                sessionId = launchMode.sessionId
            ).onSuccess { response ->
                handleResumeSuccess(response)
            }.onFailure { error ->
                WooLog.e(WooLog.T.AI, "Fetching AI support chat history failed", error)
                _viewState.update {
                    it.copy(
                        isLoadingHistory = false,
                        showLoadHistoryError = true
                    )
                }
            }
        }
    }

    private suspend fun handleResumeSuccess(response: SupportChatResponse) {
        _viewState.update {
            val remoteMessages = response.messages.toUiMessages(isNewInSession = false)
            val shouldPromptHumanSupport = response.messages.shouldPromptHumanSupport()
            it.copy(
                chatId = response.chatId,
                sessionId = response.sessionId,
                botSlug = response.botSlug,
                hasSentChatMessage = response.messages.any { message -> message.role == SupportChatRole.USER },
                hasReceivedBotResponse = response.messages.hasBotResponse(),
                userMessageCount = response.messages.count { message -> message.role == SupportChatRole.USER },
                completedUserMessageResponseCount = response.messages.count { message ->
                    message.role == SupportChatRole.BOT && !message.isBotEscalationPrompt()
                },
                latestSupportArea = response.messages.latestSupportArea() ?: it.latestSupportArea,
                showHumanSupportPrompt = shouldPromptHumanSupport && !it.hasCreatedTicket,
                messages = remoteMessages.toLoadedChatMessages(shouldPromptHumanSupport),
                isLoadingHistory = false,
                showSendError = false,
                showLoadHistoryError = false
            )
        }
        markChatAsUpdated(response.chatId, response.sessionId)
        if (_viewState.value.showHumanSupportPrompt) {
            trackEscalationButtonShownIfNeeded(AiSupportChatEscalationTrigger.BOT_FORWARDED_TO_HUMAN_SUPPORT)
        }
        trackVisibleActionsIfNeeded()
    }

    private fun handleDiagnosticsFailure(issueType: SupportIssueType, issueLabel: String, error: Throwable) {
        val result = DiagnosticResult(
            issueType = issueType,
            statuses = listOf(
                DiagnosticStatus(
                    test = DiagnosticTest.INTERNET_CONNECTION,
                    status = TestStatus.Failed(
                        technicalDetails = error.message ?: error::class.java.simpleName
                    )
                )
            )
        )
        _viewState.update {
            it.copy(
                input = "",
                selectedIssueType = issueType,
                selectedIssueLabel = issueLabel,
                diagnosticResult = result,
                isRunningDiagnostics = false,
                showSendError = false,
                messages = diagnosticsMessages(result, issueLabel)
            )
        }
        analyticsTracker.trackTroubleshootingCompleted(
            issueType = issueType,
            result = TroubleshootingResult.FAILED,
            failedTest = result.firstFailure?.test
        )
    }

    private suspend fun sendMessage(message: String) {
        val state = _viewState.value
        if (message.isBlank() || state.isSending || !state.canSendMessages) return
        val chatId = state.chatId
        val hasDiagnosticsContext = chatId == null &&
            (state.diagnosticResult != null || state.loginContext is AiSupportChatLoginContext.DuringLogin)
        analyticsTracker.trackMessageSent(
            entryPoint = state.entryPoint,
            isFirstMessage = chatId == null,
            hasDiagnosticsContext = hasDiagnosticsContext
        )

        val optimisticMessage = AiSupportChatMessage(
            id = nextLocalMessageId(),
            role = AiSupportChatMessageRole.USER,
            content = AiSupportChatMessageContent.Text(message)
        )
        _viewState.update {
            it.copy(
                input = "",
                messages = it.messages + optimisticMessage,
                userMessageCount = it.userMessageCount + 1,
                isSending = true,
                showSendError = false
            )
        }

        val context = if (chatId == null) buildFirstMessageContext(state) else JsonObject()

        repository.sendMessage(
            botSlug = state.botSlug,
            message = message,
            context = context,
            chatId = chatId,
            sessionId = state.sessionId
        ).onSuccess { response ->
            handleSendSuccess(
                response = response,
                sentMessage = message,
                optimisticMessage = optimisticMessage,
                wasInitialMessage = chatId == null
            )
        }.onFailure { error ->
            handleSendFailure(message = message, optimisticMessage = optimisticMessage, error = error)
        }
    }

    private suspend fun buildFirstMessageContext(state: AiSupportChatViewState): JsonObject {
        val statusReport = initialStatusReport
            ?: contextProvider.buildStatusReport(state.siteAddress).also { initialStatusReport = it }
        val (loginDetails, loginDiagnosticResult, recentAppLogs) = when (val loginContext = state.loginContext) {
            AiSupportChatLoginContext.NotDuringLogin -> Triple(null, null, null)
            is AiSupportChatLoginContext.DuringLogin -> Triple(
                loginContext.details,
                diagnosticsService.runLoginDiagnostics().last(),
                contextProvider.buildRecentAppLogs(
                    keepStoreResponseExcerpts = LoginUnexpectedResponseFailure.SUPPORT_TAG !in state.launchExtraTags
                )
            )
        }
        return contextProvider.buildInitialContext(
            diagnosticResult = loginDiagnosticResult.withStatusesOf(state.diagnosticResult),
            siteAddress = state.siteAddress,
            statusReport = statusReport,
            loginContext = loginDetails,
            recentAppLogs = recentAppLogs
        )
    }

    private suspend fun handleSendSuccess(
        response: SupportChatResponse,
        sentMessage: String,
        optimisticMessage: AiSupportChatMessage,
        wasInitialMessage: Boolean
    ) {
        val shouldPromptHumanSupport = response.messages.shouldPromptHumanSupport()
        _viewState.update {
            val remoteMessages = response.messages.toUiMessages(isNewInSession = true)
            val latestSupportArea = response.messages.latestSupportArea() ?: it.latestSupportArea
            val hasBotResponse = response.messages.hasBotResponse()
            val completedUserMessageResponseCount = it.completedUserMessageResponseCount +
                if (hasBotResponse) 1 else 0
            val messages = if (remoteMessages.isEmpty()) {
                it.messages
            } else {
                it.messages.supportMessages() + it.messages.threadMessages().mergeWithRemoteMessages(
                    remoteMessages = remoteMessages,
                    optimisticMessage = optimisticMessage
                )
            }.let { messages ->
                if (!shouldPromptHumanSupport && messages.latestBotResponse?.isResolved == true) {
                    messages.appendResolvedPromptIfNeeded()
                } else {
                    messages
                }
            }
            it.copy(
                chatId = response.chatId,
                sessionId = response.sessionId,
                botSlug = response.botSlug,
                hasStartedChat = true,
                hasSentChatMessage = true,
                hasReceivedBotResponse = it.hasReceivedBotResponse || hasBotResponse,
                completedUserMessageResponseCount = completedUserMessageResponseCount,
                latestSupportArea = latestSupportArea,
                showHumanSupportPrompt = shouldPromptHumanSupport && !it.hasCreatedTicket,
                messages = messages,
                isSending = false,
                showSendError = false
            )
        }
        trackSendSuccessAnalytics(shouldPromptHumanSupport)

        if (_viewState.value.canPersistChatHistory) {
            if (wasInitialMessage) {
                runCatching {
                    repository.registerChat(
                        chatId = response.chatId,
                        botSlug = response.botSlug,
                        sessionId = response.sessionId,
                        firstUserMessage = sentMessage,
                        extraTags = _viewState.value.launchExtraTags
                    )
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    WooLog.e(WooLog.T.AI, "Registering AI support chat failed", error)
                }
            } else {
                markChatAsUpdated(response.chatId, response.sessionId)
            }
        }
    }

    private suspend fun markChatAsUpdated(chatId: Long, sessionId: String?) {
        runCatching {
            repository.markChatAsUpdated(chatId, sessionId)
        }.onFailure { error ->
            if (error is CancellationException) throw error
            WooLog.e(WooLog.T.AI, "Marking AI support chat as updated failed", error)
        }
    }

    private fun List<SupportChatMessage>.latestSupportArea(): SupportChatSupportArea? =
        asReversed()
            .firstOrNull { it.role == SupportChatRole.BOT && it.context?.supportArea != null }
            ?.context
            ?.supportArea

    private fun List<SupportChatMessage>.shouldPromptHumanSupport(): Boolean =
        any { it.role == SupportChatRole.BOT && it.context?.flags?.forwardToHumanSupport == true }

    private fun List<SupportChatMessage>.hasBotResponse(): Boolean =
        any { it.role == SupportChatRole.BOT }

    private fun List<AiSupportChatMessage>.mergeWithRemoteMessages(
        remoteMessages: List<AiSupportChatMessage>,
        optimisticMessage: AiSupportChatMessage
    ): List<AiSupportChatMessage> {
        if (remoteMessages.isEmpty()) return this

        val optimisticText = optimisticMessage.content as? AiSupportChatMessageContent.Text
        val messagesWithoutRemoteOptimisticDuplicate = if (
            optimisticText != null && remoteMessages.containsUserMessage(optimisticText.text)
        ) {
            filterNot { it.id == optimisticMessage.id }
        } else {
            this
        }
        val existingMessageIds = messagesWithoutRemoteOptimisticDuplicate.map { it.id }.toSet()
        return messagesWithoutRemoteOptimisticDuplicate + remoteMessages.filterNot { it.id in existingMessageIds }
    }

    private fun List<AiSupportChatMessage>.containsUserMessage(text: String): Boolean =
        any { message ->
            message.role == AiSupportChatMessageRole.USER &&
                (message.content as? AiSupportChatMessageContent.Text)?.text == text
        }

    private fun handleSendFailure(message: String, optimisticMessage: AiSupportChatMessage, error: Throwable) {
        WooLog.e(WooLog.T.AI, "Sending AI support chat message failed", error)

        _viewState.update {
            it.copy(
                input = message,
                messages = it.messages - optimisticMessage,
                isSending = false,
                showSendError = true
            )
        }
        trackEscalationButtonShownIfNeeded(
            trigger = AiSupportChatEscalationTrigger.ERROR_DIALOG,
            userMessageCount = _viewState.value.userMessageCount.takeIf {
                _viewState.value.completedUserMessageResponseCount > 0
            }
        )
    }

    private fun List<SupportChatMessage>.toUiMessages(isNewInSession: Boolean): List<AiSupportChatMessage> =
        filterNot { it.isBotEscalationPrompt() }
            .map { message ->
                AiSupportChatMessage(
                    id = "${message.role.wireValue}-${message.messageId}",
                    messageId = if (message.role == SupportChatRole.BOT) message.messageId else null,
                    role = message.role.toUiRole(),
                    isResolved = message.context?.isResolved == true,
                    isNewInSession = isNewInSession,
                    content = AiSupportChatMessageContent.Text(message.content)
                )
            }

    private fun SupportChatMessage.isBotEscalationPrompt(): Boolean =
        role == SupportChatRole.BOT && context?.flags?.forwardToHumanSupport == true

    private fun List<AiSupportChatMessage>.supportMessages(): List<AiSupportChatMessage> =
        filter { message ->
            when (message.content) {
                AiSupportChatMessageContent.Greeting,
                AiSupportChatMessageContent.PostDiagnosticsGreeting,
                is AiSupportChatMessageContent.DiagnosticsFailure,
                is AiSupportChatMessageContent.DiagnosticsProgress -> true
                AiSupportChatMessageContent.IssuePicker,
                AiSupportChatMessageContent.ResolvedPrompt -> false
                is AiSupportChatMessageContent.Text -> message.id == SELECTED_ISSUE_MESSAGE_ID
            }
        }

    private fun List<AiSupportChatMessage>.threadMessages(): List<AiSupportChatMessage> =
        filter {
            (it.content is AiSupportChatMessageContent.Text && it.id != SELECTED_ISSUE_MESSAGE_ID) ||
                it.content == AiSupportChatMessageContent.ResolvedPrompt
        }

    private val List<AiSupportChatMessage>.latestBotResponse: AiSupportChatMessage?
        get() = lastOrNull { it.role == AiSupportChatMessageRole.BOT && it.messageId != null }

    private fun List<AiSupportChatMessage>.appendResolvedPromptIfNeeded(): List<AiSupportChatMessage> {
        val messagesWithoutPrompt = filterNot { it.content == AiSupportChatMessageContent.ResolvedPrompt }
        val latestBotResponseIndex = messagesWithoutPrompt.indexOfLast {
            it.role == AiSupportChatMessageRole.BOT && it.messageId != null
        }
        if (latestBotResponseIndex == -1) return messagesWithoutPrompt

        val resolvedPrompt = AiSupportChatMessage(
            id = RESOLVED_PROMPT_MESSAGE_ID,
            role = AiSupportChatMessageRole.BOT,
            content = AiSupportChatMessageContent.ResolvedPrompt
        )
        return messagesWithoutPrompt.toMutableList().apply {
            add(latestBotResponseIndex + 1, resolvedPrompt)
        }
    }

    private fun List<AiSupportChatMessage>.toLoadedChatMessages(
        shouldPromptHumanSupport: Boolean
    ): List<AiSupportChatMessage> =
        if (!shouldPromptHumanSupport && latestBotResponse?.isResolved == true) {
            appendResolvedPromptIfNeeded()
        } else {
            this
        }

    private fun List<AiSupportChatMessage>.appendPostDiagnosticsGreeting(): List<AiSupportChatMessage> =
        if (any { it.id == POST_DIAGNOSTICS_GREETING_MESSAGE_ID }) {
            this
        } else {
            this + AiSupportChatMessage(
                id = POST_DIAGNOSTICS_GREETING_MESSAGE_ID,
                role = AiSupportChatMessageRole.BOT,
                content = AiSupportChatMessageContent.PostDiagnosticsGreeting
            )
        }

    private fun selectedIssueMessages(issueLabel: String): List<AiSupportChatMessage> =
        listOf(
            greetingMessage(),
            AiSupportChatMessage(
                id = SELECTED_ISSUE_MESSAGE_ID,
                role = AiSupportChatMessageRole.USER,
                content = AiSupportChatMessageContent.Text(issueLabel)
            )
        )

    private fun diagnosticsMessages(
        result: DiagnosticResult,
        issueLabel: String,
        showFailureActions: Boolean = true
    ): List<AiSupportChatMessage> =
        selectedIssueMessages(issueLabel) + listOf(
            AiSupportChatMessage(
                id = "diagnostics-${result.issueType.name}",
                role = AiSupportChatMessageRole.BOT,
                content = if (result.firstFailure == null || !showFailureActions) {
                    AiSupportChatMessageContent.DiagnosticsProgress(result)
                } else {
                    AiSupportChatMessageContent.DiagnosticsFailure(result)
                }
            )
        )

    private fun SupportChatRole.toUiRole(): AiSupportChatMessageRole =
        when (this) {
            SupportChatRole.USER -> AiSupportChatMessageRole.USER
            SupportChatRole.BOT, SupportChatRole.UNKNOWN -> AiSupportChatMessageRole.BOT
        }

    private fun nextLocalMessageId(): String {
        localMessageId += 1
        return "local-$localMessageId"
    }

    private fun List<AiSupportChatMessage>.toTranscript(draftUserMessage: String? = null): String =
        buildList {
            addAll(this@toTranscript.filter { it.content !is AiSupportChatMessageContent.Greeting })
            draftUserMessage?.takeIf { it.isNotBlank() }?.let { draft ->
                add(
                    AiSupportChatMessage(
                        id = "draft-user-message",
                        role = AiSupportChatMessageRole.USER,
                        content = AiSupportChatMessageContent.Text(draft)
                    )
                )
            }
        }.toBoundedTranscript()

    private fun List<AiSupportChatMessage>.toBoundedTranscript(): String {
        val messages = takeLast(MAX_TRANSCRIPT_MESSAGES)
        return buildString {
            if (this@toBoundedTranscript.size > MAX_TRANSCRIPT_MESSAGES) {
                append("[Earlier messages trimmed]")
                append("\n\n")
            }
            append(
                messages.joinToString(separator = "\n\n") { message ->
                    val role = when (message.role) {
                        AiSupportChatMessageRole.USER -> "User"
                        AiSupportChatMessageRole.BOT -> "Bot"
                    }
                    "$role: ${message.transcriptText()}"
                }
            )
        }
    }

    private fun AiSupportChatMessage.transcriptText(): String =
        when (content) {
            AiSupportChatMessageContent.Greeting -> ""
            AiSupportChatMessageContent.IssuePicker -> "[Issue picker shown]"
            AiSupportChatMessageContent.PostDiagnosticsGreeting -> "Please describe your issue in more detail."
            AiSupportChatMessageContent.ResolvedPrompt ->
                "Please mark the chat as resolved if your problem is resolved, " +
                    "or leave a message if you have other questions."
            is AiSupportChatMessageContent.Text -> when (role) {
                AiSupportChatMessageRole.USER -> content.text
                AiSupportChatMessageRole.BOT -> content.text.trimToFirstParagraph()
            }
            is AiSupportChatMessageContent.DiagnosticsProgress ->
                "[Diagnostics: ${content.result.statuses.toTranscriptText()}]"
            is AiSupportChatMessageContent.DiagnosticsFailure ->
                "[Diagnostics failed: ${content.result.statuses.toTranscriptText()}]"
        }

    private fun String.trimToFirstParagraph(): String {
        val paragraphs = trim().split(Regex("\\n\\s*\\n"))
        val firstParagraph = paragraphs.firstOrNull().orEmpty()
        return if (paragraphs.size > 1) {
            "$firstParagraph\n[AI response trimmed]"
        } else {
            firstParagraph
        }
    }

    private fun List<DiagnosticStatus>.toTranscriptText(): String =
        joinToString(separator = ", ") { status ->
            "${status.test.transcriptTitle}: ${status.status::class.java.simpleName}"
        }

    private val DiagnosticTest.transcriptTitle: String
        get() = when (this) {
            DiagnosticTest.INTERNET_CONNECTION -> "Internet Connection"
            DiagnosticTest.WPCOM_SERVERS -> "Connecting to WordPress.com Servers"
            DiagnosticTest.STORE_CONNECTION -> "Connecting to your site"
            DiagnosticTest.STORE_ORDERS -> "Fetching your site orders"
            DiagnosticTest.STORE_PRODUCTS -> "Fetching products in your store"
            DiagnosticTest.ANALYTICS_SETTING -> "Checking analytics setting"
            DiagnosticTest.NOTIFICATION_PERMISSION -> "Checking notification permission"
            DiagnosticTest.APP_NOTIFICATIONS_ENABLED -> "Checking app notification settings"
            DiagnosticTest.NOTIFICATION_CHANNELS_ENABLED -> "Checking notification channels"
            DiagnosticTest.PUSH_NOTIFICATION_TOKEN -> "Checking push notification token"
            DiagnosticTest.PUSH_NOTIFICATION_REGISTRATION -> "Checking push registration"
        }

    private fun createContactHumanSupportEvent(
        handoff: AiChatHandoff?,
        transcript: String,
        source: HumanSupportContactSource,
        supportArea: SupportChatSupportArea?,
        canCreateTicketDirectly: Boolean
    ): ContactHumanSupport {
        val siteAddress = _viewState.value.siteAddress.orEmpty()
        val canDirectCreate = supportArea != null &&
            supportArea.isHighConfidence &&
            canCreateTicketDirectly &&
            siteAddress.isNotBlank()
        val mode = if (canDirectCreate) {
            HumanSupportContactMode.DIRECT_CREATE
        } else {
            HumanSupportContactMode.OPEN_FORM
        }
        return ContactHumanSupport(
            handoff = handoff,
            transcript = transcript,
            source = source,
            mode = mode,
            ticketType = supportArea?.ticketType,
            subjectResId = supportArea?.subjectResId,
            extraTags = supportArea.extraTags(_viewState.value.hasReceivedBotResponse),
            siteAddress = siteAddress,
            hasReceivedBotResponse = _viewState.value.hasReceivedBotResponse,
            ticketAnalyticsContext = supportArea.toTicketAnalyticsContext(_viewState.value.entryPoint),
            diagnosticLog = _viewState.value.diagnosticLog
        )
    }

    private fun trackSendSuccessAnalytics(shouldPromptHumanSupport: Boolean) {
        analyticsTracker.trackResponseReceived(
            entryPoint = _viewState.value.entryPoint,
            supportArea = _viewState.value.latestSupportArea,
            forwardToHumanSupport = shouldPromptHumanSupport
        )
        if (shouldPromptHumanSupport) {
            trackEscalationButtonShownIfNeeded(AiSupportChatEscalationTrigger.BOT_FORWARDED_TO_HUMAN_SUPPORT)
        }
        trackVisibleActionsIfNeeded()
    }

    private fun trackVisibleActionsIfNeeded() {
        val state = _viewState.value
        if (state.canContactHumanSupportFromToolbar) {
            trackEscalationButtonShownIfNeeded(AiSupportChatEscalationTrigger.MANUAL_TOOLBAR)
        }
        trackResolutionButtonShownIfNeeded()
    }

    private fun trackEscalationButtonShownIfNeeded(
        trigger: AiSupportChatEscalationTrigger,
        userMessageCount: Int? = _viewState.value.userMessageCount
    ) {
        if (!trackedEscalationButtonTriggers.add(trigger)) return
        val state = _viewState.value
        analyticsTracker.trackEscalationButtonShown(
            trigger = trigger,
            entryPoint = state.entryPoint,
            supportArea = state.latestSupportArea,
            userMessageCount = userMessageCount
        )
    }

    private fun trackResolutionButtonShownIfNeeded() {
        if (didTrackResolutionButtonShown) return
        val state = _viewState.value
        if (!state.shouldShowResolvedButton) return

        didTrackResolutionButtonShown = true
        analyticsTracker.trackResolutionButtonShown(
            entryPoint = state.entryPoint,
            supportArea = state.latestSupportArea,
            userMessageCount = state.userMessageCount
        )
    }

    private fun SupportChatSupportArea?.extraTags(hasReceivedBotResponse: Boolean): List<String> =
        buildList {
            add(SOURCE_TAG)
            if (hasReceivedBotResponse) {
                add(AI_SKIP_TAG)
            }
            this@extraTags?.topic?.takeIf { it.isNotBlank() }?.let { add(it) }
            _viewState.value.launchExtraTags.forEach { tag -> if (tag !in this) add(tag) }
        }

    private val SupportChatSupportArea.ticketType: TicketType
        get() = when (areaType) {
            SupportAreaType.MOBILE_APP -> TicketType.MobileApp
            SupportAreaType.CARD_READER -> TicketType.InPersonPayments
            SupportAreaType.WOO_PAYMENTS -> TicketType.Payments
            SupportAreaType.WOO_COMMERCE_PLUGIN -> TicketType.WooPlugin
            SupportAreaType.OTHER_EXTENSION_PLUGIN -> TicketType.OtherPlugins
        }

    private val SupportChatSupportArea.subjectResId: Int
        get() = when (areaType) {
            SupportAreaType.MOBILE_APP -> R.string.ai_support_chat_support_request_subject_mobile_app
            SupportAreaType.CARD_READER -> R.string.ai_support_chat_support_request_subject_card_reader
            SupportAreaType.WOO_PAYMENTS -> R.string.ai_support_chat_support_request_subject_woo_payments
            SupportAreaType.WOO_COMMERCE_PLUGIN -> R.string.ai_support_chat_support_request_subject_woo_plugin
            SupportAreaType.OTHER_EXTENSION_PLUGIN -> R.string.ai_support_chat_support_request_subject_other_plugin
        }

    companion object {
        const val DEFAULT_BOT_SLUG = "woo-workflow-support_mobile_inapp_all_users"

        private const val POST_DIAGNOSTICS_GREETING_MESSAGE_ID = "post-diagnostics-greeting"
        private const val SELECTED_ISSUE_MESSAGE_ID = "selected-issue"
        private const val RESOLVED_PROMPT_MESSAGE_ID = "resolved-prompt"
        private const val MAX_TRANSCRIPT_MESSAGES = 20
        private const val HANDOFF_SIGNER = "support-chat-handoff"
        private const val SOURCE_TAG = "in_app_support_escalate"
        private const val AI_SKIP_TAG = "ai_skip"
        private const val STORE_CONNECTION_ERROR_DETAIL = WooError.REST_INVALID_SIGNATURE_CODE
    }
}

data class AiSupportChatViewState(
    val entryPoint: AiSupportChatEntryPoint = AiSupportChatEntryPoint.HELP_AND_SUPPORT,
    val siteAddress: String? = null,
    val input: String = "",
    val messages: List<AiSupportChatMessage> = emptyList(),
    val chatId: Long? = null,
    val sessionId: String? = null,
    val botSlug: String = AiSupportChatViewModel.DEFAULT_BOT_SLUG,
    val hasProceededToChat: Boolean = false,
    val hasStartedChat: Boolean = false,
    val selectedIssueType: SupportIssueType? = null,
    val selectedIssueLabel: String? = null,
    val launchExtraTags: List<String> = emptyList(),
    val diagnosticResult: DiagnosticResult? = null,
    val loginContext: AiSupportChatLoginContext = AiSupportChatLoginContext.NotDuringLogin,
    val diagnosticLog: String? = null,
    val diagnosticSuggestedActionOverride: SuggestedFixAction? = null,
    val isRunningDiagnostics: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val isSending: Boolean = false,
    val isExecutingFixAction: Boolean = false,
    val canPersistChatHistory: Boolean = true,
    val showSendError: Boolean = false,
    val showLoadHistoryError: Boolean = false,
    val showSuggestedFixActionError: Boolean = false,
    val showHumanSupportPrompt: Boolean = false,
    val hasCreatedTicket: Boolean = false,
    val isChatResolved: Boolean = false,
    val showMarkResolvedConfirmation: Boolean = false,
    val hasSentChatMessage: Boolean = false,
    val hasReceivedBotResponse: Boolean = false,
    val userMessageCount: Int = 0,
    val completedUserMessageResponseCount: Int = 0,
    val latestSupportArea: SupportChatSupportArea? = null,
    val messageRatings: Map<Long, AiSupportChatFeedbackRating> = emptyMap()
) {
    val canUseDiagnosticActions: Boolean
        get() = !hasProceededToChat &&
            !isSending &&
            !isExecutingFixAction &&
            !hasCreatedTicket &&
            !isChatResolved

    val canHandleDiagnosticAction: Boolean
        get() = canUseDiagnosticActions && !isRunningDiagnostics

    val canSendMessages: Boolean
        get() = hasProceededToChat &&
            !isLoadingHistory &&
            !showLoadHistoryError &&
            !hasCreatedTicket &&
            !isChatResolved

    val showInputBar: Boolean
        get() = canSendMessages && !showHumanSupportPrompt

    val showDiagnosticActions: Boolean
        get() {
            val result = diagnosticResult ?: return false
            return (canUseDiagnosticActions || isExecutingFixAction) &&
                (result.firstFailure != null || result.isComplete)
        }

    val currentDiagnosticSuggestedAction: SuggestedFixAction?
        get() = diagnosticSuggestedActionOverride ?: diagnosticResult?.suggestedAction

    val canContactHumanSupportFromToolbar: Boolean
        get() = !hasCreatedTicket &&
            !isChatResolved &&
            !isSending &&
            !isLoadingHistory &&
            !showLoadHistoryError

    val shouldShowResolvedButton: Boolean
        get() {
            if (!canSendMessages || showHumanSupportPrompt) return false
            val botResponses = messages.filter {
                it.role == AiSupportChatMessageRole.BOT && it.messageId != null
            }
            val latestBotResponse = botResponses.lastOrNull() ?: return false
            val latestResponseResolved = latestBotResponse.isResolved
            val latestResponseUpvoted = messageRatings[latestBotResponse.messageId] == AiSupportChatFeedbackRating.UP
            val hasEnoughBotResponses = botResponses.size >= MIN_BOT_RESPONSES_FOR_RESOLUTION_ACTION
            return latestResponseResolved || latestResponseUpvoted || hasEnoughBotResponses
        }

    private companion object {
        const val MIN_BOT_RESPONSES_FOR_RESOLUTION_ACTION = 2
    }
}

sealed interface AiSupportChatLoginContext {
    data object NotDuringLogin : AiSupportChatLoginContext
    data class DuringLogin(val details: String) : AiSupportChatLoginContext
}

enum class HumanSupportContactSource {
    TOOLBAR,
    BANNER,
    ERROR_DIALOG
}

enum class AiSupportChatFeedbackRating {
    UP,
    DOWN
}

enum class HumanSupportContactMode {
    DIRECT_CREATE,
    OPEN_FORM
}

data class ContactHumanSupport(
    val handoff: AiChatHandoff?,
    val transcript: String,
    val source: HumanSupportContactSource,
    val mode: HumanSupportContactMode,
    val ticketType: TicketType?,
    val subjectResId: Int?,
    val extraTags: List<String>,
    val siteAddress: String,
    val hasReceivedBotResponse: Boolean,
    val ticketAnalyticsContext: AiSupportChatTicketAnalyticsContext,
    val diagnosticLog: String?
) : Event()

data object OpenAppNotificationSettings : Event()

data class AiSupportChatMessage(
    val id: String,
    val messageId: Long? = null,
    val role: AiSupportChatMessageRole,
    val isResolved: Boolean = false,
    val isNewInSession: Boolean = false,
    val content: AiSupportChatMessageContent
) {
    val shouldShowFeedback: Boolean
        get() = role == AiSupportChatMessageRole.BOT &&
            isNewInSession &&
            !isResolved &&
            messageId != null &&
            content is AiSupportChatMessageContent.Text
}

enum class AiSupportChatMessageRole {
    USER,
    BOT
}

sealed interface AiSupportChatMessageContent {
    data object Greeting : AiSupportChatMessageContent
    data object IssuePicker : AiSupportChatMessageContent
    data object PostDiagnosticsGreeting : AiSupportChatMessageContent
    data object ResolvedPrompt : AiSupportChatMessageContent
    data class Text(val text: String) : AiSupportChatMessageContent
    data class DiagnosticsProgress(val result: DiagnosticResult) : AiSupportChatMessageContent
    data class DiagnosticsFailure(val result: DiagnosticResult) : AiSupportChatMessageContent
}

private fun initialMessages(): List<AiSupportChatMessage> =
    listOf(
        greetingMessage(),
        AiSupportChatMessage(
            id = "issue-picker",
            role = AiSupportChatMessageRole.BOT,
            content = AiSupportChatMessageContent.IssuePicker
        )
    )

private fun greetingMessage(): AiSupportChatMessage =
    AiSupportChatMessage(
        id = "greeting",
        role = AiSupportChatMessageRole.BOT,
        content = AiSupportChatMessageContent.Greeting
    )

private val AiSupportChatLaunchMode.entryPoint: AiSupportChatEntryPoint
    get() = when (this) {
        is AiSupportChatLaunchMode.Help -> AiSupportChatEntryPoint.HELP_AND_SUPPORT
        is AiSupportChatLaunchMode.PreLogin -> AiSupportChatEntryPoint.PRE_LOGIN
        is AiSupportChatLaunchMode.ConnectivityTool -> AiSupportChatEntryPoint.CONNECTIVITY_TOOL
        is AiSupportChatLaunchMode.StoreConnectionError -> AiSupportChatEntryPoint.STORE_CONNECTION_ERROR
        is AiSupportChatLaunchMode.LoginUnexpectedResponse -> AiSupportChatEntryPoint.LOGIN_UNEXPECTED_RESPONSE
        is AiSupportChatLaunchMode.Resume -> AiSupportChatEntryPoint.CHAT_HISTORY
    }

private fun DiagnosticResult.toTroubleshootingResult(): TroubleshootingResult =
    when {
        statuses.isEmpty() -> TroubleshootingResult.SKIPPED
        firstFailure != null -> TroubleshootingResult.FAILED
        else -> TroubleshootingResult.PASSED
    }

private fun List<ConnectivityCheckCardData>.toDiagnosticResult(): DiagnosticResult =
    DiagnosticResult(
        issueType = SupportIssueType.OTHER,
        statuses = filter { it.status.isComplete }
            .map { check ->
                DiagnosticStatus(
                    test = check.type.toDiagnosticTest(),
                    status = check.status.toTestStatus()
                )
            }
    )

private val ConnectivityCheckStatus.isComplete: Boolean
    get() = this is ConnectivityCheckStatus.Success || this is ConnectivityCheckStatus.Failure

private fun ConnectivityCheckType.toDiagnosticTest(): DiagnosticTest =
    when (this) {
        ConnectivityCheckType.INTERNET -> DiagnosticTest.INTERNET_CONNECTION
        ConnectivityCheckType.WP_COM -> DiagnosticTest.WPCOM_SERVERS
        ConnectivityCheckType.STORE -> DiagnosticTest.STORE_CONNECTION
        ConnectivityCheckType.ORDERS -> DiagnosticTest.STORE_ORDERS
        ConnectivityCheckType.PRODUCTS -> DiagnosticTest.STORE_PRODUCTS
    }

private fun ConnectivityCheckStatus.toTestStatus(): TestStatus =
    when (this) {
        ConnectivityCheckStatus.NotStarted -> TestStatus.Pending
        ConnectivityCheckStatus.InProgress -> TestStatus.Running
        is ConnectivityCheckStatus.Success -> TestStatus.Passed
        is ConnectivityCheckStatus.Failure -> TestStatus.Failed(
            failureType = error,
            technicalDetails = technicalDetails,
            durationMs = durationMs
        )
    }

private fun DiagnosticResult?.withStatusesOf(other: DiagnosticResult?): DiagnosticResult? = when {
    this == null -> other
    other == null -> this
    else -> other.copy(statuses = statuses + other.statuses)
}
