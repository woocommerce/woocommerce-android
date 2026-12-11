package com.woocommerce.android.ui.woopos.common.composeui.component

import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFullScreenModalHeaderButtons.Button
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosFullScreenModalHeaderButtonsTest {

    @Test
    fun `given a title and no back, when resolving buttons, then close is before the title`() {
        // When
        val result = WooPosFullScreenModalHeaderButtons.of(hasTitle = true, hasBack = false, hasClose = true)

        // Then
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = Button.CLOSE, trailing = null))
    }

    @Test
    fun `given a title and back, when resolving buttons, then back is before the title and close is after it`() {
        // When
        val result = WooPosFullScreenModalHeaderButtons.of(hasTitle = true, hasBack = true, hasClose = true)

        // Then
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = Button.BACK, trailing = Button.CLOSE))
    }

    @Test
    fun `given no title and no back, when resolving buttons, then close is at the end`() {
        // When
        val result = WooPosFullScreenModalHeaderButtons.of(hasTitle = false, hasBack = false, hasClose = true)

        // Then
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = null, trailing = Button.CLOSE))
    }
}
