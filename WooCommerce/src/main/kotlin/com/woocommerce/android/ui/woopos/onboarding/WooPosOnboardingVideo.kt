package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_ONBOARDING_PHONE_VIDEO_URL
import com.woocommerce.android.ui.woopos.common.data.WOO_POS_ONBOARDING_TABLET_VIDEO_URL

/** The video of a sale that the onboarding guide plays: a vertical Short on phones, a landscape video on tablets. */
internal enum class WooPosOnboardingVideo(val url: String, val aspectRatio: Float) {
    Phone(url = WOO_POS_ONBOARDING_PHONE_VIDEO_URL, aspectRatio = 9f / 16f),
    Tablet(url = WOO_POS_ONBOARDING_TABLET_VIDEO_URL, aspectRatio = 16f / 9f);

    companion object {
        fun forBreakpoint(breakpoint: WooPosBreakpoint) = when (breakpoint) {
            WooPosBreakpoint.Phone -> Phone
            WooPosBreakpoint.SmallTablet, WooPosBreakpoint.Tablet -> Tablet
        }
    }
}
