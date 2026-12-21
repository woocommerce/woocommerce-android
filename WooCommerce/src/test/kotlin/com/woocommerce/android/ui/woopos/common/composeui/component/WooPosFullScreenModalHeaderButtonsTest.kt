package com.woocommerce.android.ui.woopos.common.composeui.component

import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFullScreenModalHeaderButtons.Button
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosFullScreenModalHeaderButtonsTest {
    private val back = WooPosModalHeader.Action(onClick = {})
    private val close = WooPosModalHeader.Action(onClick = {})

    @Test
    fun `given a close header, when resolving buttons, then nothing is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.Close(close, title = null))

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons.Slots(leading = null, trailing = Button.Close(close))
        )
    }

    @Test
    fun `given a back and close header, when resolving buttons, then back is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.BackAndClose(back = back, close = close, title = null)
        )

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons.Slots(leading = Button.Back(back), trailing = Button.Close(close))
        )
    }

    @Test
    fun `given no header, when resolving buttons, then the header has no button slots`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.None)

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons.None)
    }

    @Test
    fun `given a header drawn in the content, when resolving buttons, then the header has no button slots`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.InContent)

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons.None)
    }

    @Test
    fun `given a title only header, when resolving buttons, then the header has no button slots`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.Title("Forgot PIN?"))

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons.None)
    }

    @Test
    fun `given a step title header, when resolving buttons, then both button slots stay empty`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.StepTitle("Connecting"))

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons.Slots(leading = null, trailing = null))
    }

    @Test
    fun `given a back header, when resolving buttons, then back is before the title and nothing is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.Back(back = back, title = null))

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons.Slots(leading = Button.Back(back), trailing = null)
        )
    }
}
