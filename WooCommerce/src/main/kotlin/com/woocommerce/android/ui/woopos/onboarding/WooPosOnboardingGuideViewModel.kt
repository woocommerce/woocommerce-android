package com.woocommerce.android.ui.woopos.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WooPosOnboardingGuideViewModel @Inject constructor(
    private val analyticsTracker: WooPosAnalyticsTracker,
    private val preferencesRepository: WooPosPreferencesRepository,
) : ViewModel() {
    // Buffered, so an event sent while the screen is being recreated still arrives.
    private val _events = Channel<WooPosOnboardingGuideEvent>(Channel.BUFFERED)
    val events: Flow<WooPosOnboardingGuideEvent> = _events.receiveAsFlow()

    private var isStartingPos = false

    private var viewedStep: WooPosOnboardingGuideStep? = null
    private val currentStep: WooPosOnboardingGuideStep
        get() = viewedStep ?: WooPosOnboardingGuideStep.entries.first()

    init {
        viewModelScope.launch { analyticsTracker.track(WooPosAnalyticsEvent.Event.OnboardingShown) }
    }

    fun onUIEvent(event: WooPosOnboardingGuideUIEvent) {
        when (event) {
            is WooPosOnboardingGuideUIEvent.StepViewed -> onStepViewed(event.step)
            WooPosOnboardingGuideUIEvent.StartSellingClicked -> onStartSellingClicked()
            WooPosOnboardingGuideUIEvent.ExitPosClicked -> onExitPosClicked()
            WooPosOnboardingGuideUIEvent.LearnMoreClicked -> onLearnMoreClicked()
        }
    }

    private fun onStepViewed(step: WooPosOnboardingGuideStep) {
        // The screen reports its step again after a configuration change; that isn't a new view.
        if (step == viewedStep) return
        viewedStep = step
        viewModelScope.launch { analyticsTracker.track(WooPosAnalyticsEvent.Event.OnboardingStepViewed(step)) }
    }

    private fun onStartSellingClicked() {
        if (isStartingPos) return
        isStartingPos = true
        val step = currentStep
        viewModelScope.launch {
            analyticsTracker.track(WooPosAnalyticsEvent.Event.OnboardingStartSellingTapped(step))
            preferencesRepository.markOnboardingGuideCompleted()
            _events.send(WooPosOnboardingGuideEvent.StartPos)
        }
    }

    private fun onExitPosClicked() {
        val step = currentStep
        viewModelScope.launch {
            analyticsTracker.track(WooPosAnalyticsEvent.Event.OnboardingExitTapped(step))
            _events.send(WooPosOnboardingGuideEvent.ExitPos)
        }
    }

    private fun onLearnMoreClicked() {
        val step = currentStep
        viewModelScope.launch { analyticsTracker.track(WooPosAnalyticsEvent.Event.OnboardingVideoTapped(step)) }
    }
}

sealed interface WooPosOnboardingGuideUIEvent {
    data class StepViewed(val step: WooPosOnboardingGuideStep) : WooPosOnboardingGuideUIEvent
    data object StartSellingClicked : WooPosOnboardingGuideUIEvent
    data object ExitPosClicked : WooPosOnboardingGuideUIEvent
    data object LearnMoreClicked : WooPosOnboardingGuideUIEvent
}

sealed interface WooPosOnboardingGuideEvent {
    data object StartPos : WooPosOnboardingGuideEvent
    data object ExitPos : WooPosOnboardingGuideEvent
}
