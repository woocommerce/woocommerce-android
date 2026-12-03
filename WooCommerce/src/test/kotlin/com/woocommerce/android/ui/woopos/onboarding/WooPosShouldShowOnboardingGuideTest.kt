package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class WooPosShouldShowOnboardingGuideTest {
    private val preferencesRepository: WooPosPreferencesRepository = mock()

    private val sut = WooPosShouldShowOnboardingGuide(preferencesRepository)

    @Before
    fun setup() = runTest {
        whenever(preferencesRepository.hasCompletedOnboardingGuide()).thenReturn(false)
        whenever(preferencesRepository.wasOpenedOnce).thenReturn(flowOf(false))
    }

    @Test
    fun `given POS never opened and the guide not completed, when checked, then the guide shows`() = runTest {
        // THEN
        assertThat(sut()).isTrue()
    }

    @Test
    fun `given the guide was completed for the store, when checked, then the guide doesn't show`() = runTest {
        // GIVEN
        whenever(preferencesRepository.hasCompletedOnboardingGuide()).thenReturn(true)

        // THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given POS was opened before, when checked, then the guide doesn't show`() = runTest {
        // GIVEN
        whenever(preferencesRepository.wasOpenedOnce).thenReturn(flowOf(true))

        // THEN
        assertThat(sut()).isFalse()
    }
}
