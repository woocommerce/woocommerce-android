package com.woocommerce.android.ui.woopos.common.composeui.component

import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFullScreenModalHeaderButtons.Button
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosFullScreenModalHeaderButtonsTest {
    private val onBackClick: () -> Unit = {}
    private val onCloseClick: () -> Unit = {}

    @Test
    fun `given no back, when resolving buttons, then nothing is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            onBackClick = null,
            onCloseClick = onCloseClick,
        )

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons(leading = null, trailing = Button.Close(onCloseClick))
        )
    }

    @Test
    fun `given back, when resolving buttons, then back is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            onBackClick = onBackClick,
            onCloseClick = onCloseClick,
        )

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons(
                leading = Button.Back(onBackClick),
                trailing = Button.Close(onCloseClick),
            )
        )
    }

    @Test
    fun `given no buttons, when resolving buttons, then the header has no buttons`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            onBackClick = null,
            onCloseClick = null,
        )

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = null, trailing = null))
    }
}
