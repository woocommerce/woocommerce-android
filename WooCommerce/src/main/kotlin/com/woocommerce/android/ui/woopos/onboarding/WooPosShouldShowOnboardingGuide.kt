package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.util.datastore.WooPosPreferencesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class WooPosShouldShowOnboardingGuide @Inject constructor(
    private val preferencesRepository: WooPosPreferencesRepository,
) {
    suspend operator fun invoke(): Boolean =
        !preferencesRepository.hasCompletedOnboardingGuide() &&
            !preferencesRepository.wasOpenedOnce.first()
}
