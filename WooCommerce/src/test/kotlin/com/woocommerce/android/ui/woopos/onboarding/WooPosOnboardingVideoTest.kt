package com.woocommerce.android.ui.woopos.onboarding

import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosOnboardingVideoTest {
    @Test
    fun `given a phone, when picking the video, then the vertical phone video is used`() {
        val video = WooPosOnboardingVideo.forBreakpoint(WooPosBreakpoint.Phone)

        assertThat(video.url).contains("tYq9IuBMK8E")
        assertThat(video.aspectRatio).isLessThan(1f)
    }

    @Test
    fun `given a small tablet, when picking the video, then the landscape tablet video is used`() {
        val video = WooPosOnboardingVideo.forBreakpoint(WooPosBreakpoint.SmallTablet)

        assertThat(video.url).contains("usA5iO-7dz4")
        assertThat(video.aspectRatio).isGreaterThan(1f)
    }

    @Test
    fun `given a tablet, when picking the video, then the landscape tablet video is used`() {
        val video = WooPosOnboardingVideo.forBreakpoint(WooPosBreakpoint.Tablet)

        assertThat(video.url).contains("usA5iO-7dz4")
        assertThat(video.aspectRatio).isGreaterThan(1f)
    }
}
