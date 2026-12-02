package com.woocommerce.android.ui.woopos.onboarding

import android.content.Context
import android.content.res.Resources
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.view.Display
import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class WooPosShouldShowOnboardingGuideTest {
    private val context: Context = mock()
    private val resources: Resources = mock()
    private val displayManager: DisplayManager = mock()
    private val display: Display = mock()
    private val featureFlagRepository: FeatureFlagRepository = mock()
    private val preferencesRepository: WooPosPreferencesRepository = mock()

    private val sut = WooPosShouldShowOnboardingGuide(context, featureFlagRepository, preferencesRepository)

    @Before
    fun setup() = runTest {
        whenever(context.resources).thenReturn(resources)
        whenever(resources.displayMetrics).thenReturn(DisplayMetrics().apply { density = 1f })
        whenever(context.getSystemService(DisplayManager::class.java)).thenReturn(displayManager)
        whenever(displayManager.getDisplay(Display.DEFAULT_DISPLAY)).thenReturn(display)
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ONBOARDING_GUIDE)).thenReturn(true)
        whenever(preferencesRepository.hasCompletedOnboardingGuide()).thenReturn(false)
        givenDisplaySize(PHONE_WIDTH, PHONE_HEIGHT)
    }

    @Test
    fun `given flag on, a phone and the guide not completed, when checked, then the guide shows`() = runTest {
        // THEN
        assertThat(sut()).isTrue()
    }

    @Test
    fun `given the flag is off, when checked, then the guide doesn't show`() = runTest {
        // GIVEN
        whenever(featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ONBOARDING_GUIDE)).thenReturn(false)

        // THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given a tablet, when checked, then the guide doesn't show`() = runTest {
        // GIVEN
        givenDisplaySize(TABLET_WIDTH, TABLET_HEIGHT)

        // THEN
        assertThat(sut()).isFalse()
    }

    @Test
    fun `given the guide was completed for the store, when checked, then the guide doesn't show`() = runTest {
        // GIVEN
        whenever(preferencesRepository.hasCompletedOnboardingGuide()).thenReturn(true)

        // THEN
        assertThat(sut()).isFalse()
    }

    @Suppress("DEPRECATION")
    private fun givenDisplaySize(width: Int, height: Int) {
        doAnswer { invocation ->
            invocation.getArgument<Point>(0).apply {
                x = width
                y = height
            }
            Unit
        }.whenever(display).getRealSize(any())
    }

    private companion object {
        const val PHONE_WIDTH = 411
        const val PHONE_HEIGHT = 891
        const val TABLET_WIDTH = 800
        const val TABLET_HEIGHT = 1280
    }
}
