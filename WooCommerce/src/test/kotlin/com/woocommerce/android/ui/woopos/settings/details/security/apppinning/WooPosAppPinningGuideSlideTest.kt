package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.PIN_APP
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.SEARCH_SETTINGS
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.TURN_ON
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosAppPinningGuideSlideTest {
    @Test
    fun `when moving from each slide, then the guide follows the order of its steps`() {
        assertThat(SEARCH_SETTINGS.previous).isNull()
        assertThat(SEARCH_SETTINGS.next).isEqualTo(TURN_ON)
        assertThat(TURN_ON.previous).isEqualTo(SEARCH_SETTINGS)
        assertThat(TURN_ON.next).isEqualTo(PIN_APP)
        assertThat(PIN_APP.previous).isEqualTo(TURN_ON)
        assertThat(PIN_APP.next).isNull()
    }
}
