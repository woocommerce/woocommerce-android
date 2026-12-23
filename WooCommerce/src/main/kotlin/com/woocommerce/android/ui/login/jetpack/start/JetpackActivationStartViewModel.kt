package com.woocommerce.android.ui.login.jetpack.start

import androidx.lifecycle.LiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.model.JetpackStatus
import com.woocommerce.android.support.help.HelpOrigin.JETPACK_INSTALLATION
import com.woocommerce.android.ui.login.UnifiedLoginTracker
import com.woocommerce.android.ui.login.jetpack.main.JetpackActivationMainViewModel
import com.woocommerce.android.ui.login.jetpack.toSiteDisplayAddress
import com.woocommerce.android.viewmodel.MultiLiveEvent
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.Exit
import com.woocommerce.android.viewmodel.MultiLiveEvent.Event.NavigateToHelpScreen
import com.woocommerce.android.viewmodel.ScopedViewModel
import com.woocommerce.android.viewmodel.getStateFlow
import com.woocommerce.android.viewmodel.navArgs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import org.wordpress.android.util.UrlUtils
import javax.inject.Inject

@HiltViewModel
class JetpackActivationStartViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val analyticsTrackerWrapper: AnalyticsTrackerWrapper,
    private val unifiedLoginTracker: UnifiedLoginTracker
) : ScopedViewModel(savedStateHandle) {
    companion object {
        private const val CONNECTION_DISMISSED_KEY = "connection-dismissed"
    }

    private val navArgs: JetpackActivationStartFragmentArgs by savedStateHandle.navArgs()

    private val isConnectionDismissed = savedStateHandle.getStateFlow(
        scope = viewModelScope,
        initialValue = false,
        key = CONNECTION_DISMISSED_KEY
    )

    val viewState: LiveData<JetpackActivationState> = isConnectionDismissed.map { isConnectionDismissed ->
        JetpackActivationState(
            url = navArgs.siteUrl.toSiteDisplayAddress(),
            faviconUrl = "${navArgs.siteUrl.trimEnd('/')}/favicon.ico",
            isJetpackInstalled = navArgs.jetpackStatus.isJetpackInstalled,
            isConnectionDismissed = isConnectionDismissed
        )
    }.asLiveData()

    init {
        // Tracks this screen outside a login journey, which the login-only step below does not.
        analyticsTrackerWrapper.track(
            stat = if (navArgs.jetpackStatus.isJetpackInstalled) {
                AnalyticsEvent.LOGIN_JETPACK_CONNECTION_ERROR_SHOWN
            } else {
                AnalyticsEvent.LOGIN_JETPACK_REQUIRED_SCREEN_VIEWED
            }
        )
        if (navArgs.openedFromLogin) {
            unifiedLoginTracker.track(
                flow = unifiedLoginTracker.getFlow() ?: UnifiedLoginTracker.Flow.EPILOGUE,
                step = if (navArgs.jetpackStatus.isJetpackInstalled) {
                    UnifiedLoginTracker.Step.JETPACK_NOT_CONNECTED
                } else {
                    UnifiedLoginTracker.Step.JETPACK_NOT_INSTALLED
                },
                // The tracker appends the selected store, not the site being connected.
                properties = mapOf(AnalyticsTracker.KEY_URL to UrlUtils.removeScheme(navArgs.siteUrl))
            )
        }
    }

    fun onHelpButtonClick() {
        analyticsTrackerWrapper.track(
            stat = AnalyticsEvent.JETPACK_SETUP_FLOW,
            properties = mapOf(
                AnalyticsTracker.KEY_STEP to if (navArgs.jetpackStatus.isJetpackInstalled) {
                    JetpackActivationMainViewModel.StepType.Connection.analyticsName
                } else {
                    JetpackActivationMainViewModel.StepType.Installation.analyticsName
                },
                AnalyticsTracker.KEY_TAP to AnalyticsTracker.VALUE_JETPACK_SETUP_TAP_SUPPORT,
            )
        )
        triggerEvent(NavigateToHelpScreen(JETPACK_INSTALLATION))
    }

    fun onBackButtonClick() {
        triggerEvent(Exit)
    }

    fun onConnectionDismissed() {
        analyticsTrackerWrapper.track(AnalyticsEvent.LOGIN_JETPACK_CONNECT_DISMISSED)
        isConnectionDismissed.value = true
    }

    fun onContinueButtonClick() {
        if (isConnectionDismissed.value) {
            analyticsTrackerWrapper.track(
                stat = AnalyticsEvent.JETPACK_SETUP_FLOW,
                properties = mapOf(
                    AnalyticsTracker.KEY_STEP to JetpackActivationMainViewModel.StepType.Connection.analyticsName,
                    AnalyticsTracker.KEY_TAP to AnalyticsTracker.VALUE_JETPACK_SETUP_TAP_CONTINUE_SETUP,
                )
            )

            isConnectionDismissed.value = false
            triggerEvent(
                ContinueJetpackConnection(
                    siteUrl = navArgs.siteUrl,
                    jetpackStatus = navArgs.jetpackStatus
                )
            )
        } else {
            analyticsTrackerWrapper.track(
                stat = if (navArgs.jetpackStatus.isJetpackInstalled) {
                    AnalyticsEvent.LOGIN_JETPACK_CONNECT_BUTTON_TAPPED
                } else {
                    AnalyticsEvent.LOGIN_JETPACK_SETUP_BUTTON_TAPPED
                }
            )
            triggerEvent(
                NavigateToSiteCredentialsScreen(
                    siteUrl = navArgs.siteUrl,
                    jetpackStatus = navArgs.jetpackStatus
                )
            )
        }
    }

    data class JetpackActivationState(
        val url: String,
        val faviconUrl: String,
        val isJetpackInstalled: Boolean,
        val isConnectionDismissed: Boolean
    )

    data class NavigateToSiteCredentialsScreen(
        val siteUrl: String,
        val jetpackStatus: JetpackStatus
    ) : MultiLiveEvent.Event()

    data class ContinueJetpackConnection(
        val siteUrl: String,
        val jetpackStatus: JetpackStatus
    ) : MultiLiveEvent.Event()
}
