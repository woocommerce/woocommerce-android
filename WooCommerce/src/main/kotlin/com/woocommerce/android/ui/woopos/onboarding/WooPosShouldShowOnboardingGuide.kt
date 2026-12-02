package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import com.woocommerce.android.util.FeatureFlag
import com.woocommerce.android.util.FeatureFlagRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class WooPosShouldShowOnboardingGuide @Inject constructor(
    private val featureFlagRepository: FeatureFlagRepository,
    private val preferencesRepository: WooPosPreferencesRepository,
) {
    suspend operator fun invoke(): Boolean =
        featureFlagRepository.isEnabled(FeatureFlag.WOO_POS_ONBOARDING_GUIDE) &&
            !preferencesRepository.hasCompletedOnboardingGuide() &&
            !preferencesRepository.wasOpenedOnce.first()
}
