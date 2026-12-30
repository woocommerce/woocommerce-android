package com.woocommerce.android.ui.woopos.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.woocommerce.android.R

enum class WooPosOnboardingGuideStep(
    @DrawableRes val illustration: Int,
    @StringRes val title: Int,
    @StringRes val message: Int,
    val analyticsValue: String,
    /** The illustration is a thumbnail of the video of a sale, and opens it. */
    val hasVideo: Boolean = false,
) {
    SellInPerson(
        illustration = R.drawable.woopos_onboarding_video_thumbnail,
        title = R.string.woopos_onboarding_guide_sell_in_person_title,
        message = R.string.woopos_onboarding_guide_sell_in_person_message,
        analyticsValue = "step_1",
        hasVideo = true,
    ),
    SameStore(
        illustration = R.drawable.woopos_tshirts_sync,
        title = R.string.woopos_onboarding_guide_same_store_title,
        message = R.string.woopos_onboarding_guide_same_store_message,
        analyticsValue = "step_2",
    ),
    SimpleSale(
        illustration = R.drawable.woopos_ready_for_payment,
        title = R.string.woopos_onboarding_guide_simple_sale_title,
        message = R.string.woopos_onboarding_guide_simple_sale_message,
        analyticsValue = "step_3",
    ),
}
