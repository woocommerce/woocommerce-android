package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.util.WooPosCoroutineTestRule
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsEvent
import com.woocommerce.android.ui.woopos.util.analytics.WooPosAnalyticsTracker
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.argThat
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class WooPosOnboardingGuideViewModelTest {
    @Rule
    @JvmField
    val coroutineTestRule = WooPosCoroutineTestRule()

    private val analyticsTracker: WooPosAnalyticsTracker = mock()
    private val preferencesRepository: WooPosPreferencesRepository = mock()

    @Test
    fun `when vm created, then the guide is tracked as shown`() = runTest {
        // WHEN
        createViewModel()

        // THEN
        verify(analyticsTracker).track(argThat { this is WooPosAnalyticsEvent.Event.OnboardingShown })
    }

    @Test
    fun `when a step is viewed, then it is tracked with its step`() = runTest {
        // GIVEN
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SameStore))

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.OnboardingStepViewed(WooPosOnboardingGuideStep.SameStore)
        )
    }

    @Test
    fun `given a step was viewed, when the same step is reported again, then it is not tracked again`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SellInPerson))

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SellInPerson))

        // THEN
        verify(analyticsTracker, times(1)).track(
            WooPosAnalyticsEvent.Event.OnboardingStepViewed(WooPosOnboardingGuideStep.SellInPerson)
        )
    }

    @Test
    fun `given the merchant swiped back, when the earlier step is shown, then it is tracked again`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SellInPerson))
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SameStore))

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SellInPerson))

        // THEN
        verify(analyticsTracker, times(2)).track(
            WooPosAnalyticsEvent.Event.OnboardingStepViewed(WooPosOnboardingGuideStep.SellInPerson)
        )
    }

    @Test
    fun `given a step is viewed, when start selling clicked, then it is tracked with that step`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SameStore))

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StartSellingClicked)

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.OnboardingStartSellingTapped(WooPosOnboardingGuideStep.SameStore)
        )
    }

    @Test
    fun `when start selling clicked, then the choice is saved and POS starts`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val events = collectEvents(viewModel)

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StartSellingClicked)

        // THEN
        verify(preferencesRepository).markOnboardingGuideCompleted()
        assertThat(events).containsExactly(WooPosOnboardingGuideEvent.StartPos)
    }

    @Test
    fun `given no step reported yet, when exit clicked, then it is tracked with the first step`() = runTest {
        // GIVEN
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked)

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.OnboardingExitTapped(WooPosOnboardingGuideStep.SellInPerson)
        )
    }

    @Test
    fun `when exit clicked, then nothing is saved and POS exits`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val events = collectEvents(viewModel)

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked)

        // THEN
        verify(preferencesRepository, never()).markOnboardingGuideCompleted()
        assertThat(events).containsExactly(WooPosOnboardingGuideEvent.ExitPos)
    }

    @Test
    fun `given the last step is viewed, when learn more clicked, then it is tracked with that step`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(WooPosOnboardingGuideStep.SimpleSale))

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.LearnMoreClicked)

        // THEN
        verify(analyticsTracker).track(
            WooPosAnalyticsEvent.Event.OnboardingVideoTapped(WooPosOnboardingGuideStep.SimpleSale)
        )
    }

    @Test
    fun `when learn more clicked, then POS neither starts nor exits and nothing is saved`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val events = collectEvents(viewModel)

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.LearnMoreClicked)

        // THEN
        assertThat(events).isEmpty()
        verify(preferencesRepository, never()).markOnboardingGuideCompleted()
    }

    @Test
    fun `when start selling is tapped twice quickly, then it is tracked and saved once`() = runTest {
        // GIVEN
        val viewModel = createViewModel()

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StartSellingClicked)
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StartSellingClicked)

        // THEN
        verify(analyticsTracker, times(1)).track(
            WooPosAnalyticsEvent.Event.OnboardingStartSellingTapped(WooPosOnboardingGuideStep.SellInPerson)
        )
        verify(preferencesRepository, times(1)).markOnboardingGuideCompleted()
    }

    @Test
    fun `given exit was tapped, when exit is tapped again, then POS is asked to exit again`() = runTest {
        // GIVEN
        val viewModel = createViewModel()
        val events = collectEvents(viewModel)
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked)

        // WHEN
        viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked)

        // THEN
        assertThat(events).containsExactly(WooPosOnboardingGuideEvent.ExitPos, WooPosOnboardingGuideEvent.ExitPos)
    }

    private fun TestScope.collectEvents(viewModel: WooPosOnboardingGuideViewModel): List<WooPosOnboardingGuideEvent> {
        val events = mutableListOf<WooPosOnboardingGuideEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }
        return events
    }

    private fun createViewModel() = WooPosOnboardingGuideViewModel(
        analyticsTracker = analyticsTracker,
        preferencesRepository = preferencesRepository,
    )
}
