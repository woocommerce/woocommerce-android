package com.woocommerce.android.ui.woopos.common.composeui.component

import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosFullScreenModalHeaderButtons.Button
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosFullScreenModalHeaderButtonsTest {
    private val back = WooPosModalHeader.Action(onClick = {})
    private val close = WooPosModalHeader.Action(onClick = {})

    @Test
    fun `given no back, when resolving buttons, then nothing is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.Shown(title = TITLE, close = close))

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = null, trailing = Button.Close(close)))
    }

    @Test
    fun `given back, when resolving buttons, then back is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.Shown(title = TITLE, close = close, back = back)
        )

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons(leading = Button.Back(back), trailing = Button.Close(close))
        )
    }

    @Test
    fun `given disabled back and close, when resolving buttons, then both stay in their places`() {
        // GIVEN
        val disabledBack = back.copy(enabled = false)
        val disabledClose = close.copy(enabled = false)

        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.Shown(title = TITLE, close = disabledClose, back = disabledBack)
        )

        // THEN
        assertThat(result).isEqualTo(
            WooPosFullScreenModalHeaderButtons(
                leading = Button.Back(disabledBack),
                trailing = Button.Close(disabledClose)
            )
        )
    }

    @Test
    fun `given no buttons, when resolving buttons, then the header has no buttons`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(WooPosModalHeader.Shown(title = TITLE, close = null))

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = null, trailing = null))
    }

    @Test
    fun `given enabled back, when system back is pressed, then back runs instead of dismissal`() {
        // GIVEN
        var backClicks = 0
        var dismissals = 0
        val header = WooPosModalHeader.Shown(
            title = TITLE,
            close = close,
            back = WooPosModalHeader.Action({ backClicks++ })
        )

        // WHEN
        header.onSystemBack { dismissals++ }

        // THEN
        assertThat(backClicks to dismissals).isEqualTo(1 to 0)
    }

    @Test
    fun `given disabled back, when system back is pressed, then nothing happens`() {
        // GIVEN
        var backClicks = 0
        var dismissals = 0
        val header = WooPosModalHeader.Shown(
            title = TITLE,
            close = close,
            back = WooPosModalHeader.Action(onClick = { backClicks++ }, enabled = false),
        )

        // WHEN
        header.onSystemBack { dismissals++ }

        // THEN
        assertThat(backClicks to dismissals).isEqualTo(0 to 0)
    }

    @Test
    fun `given no back, when system back is pressed, then the modal is dismissed`() {
        // GIVEN
        var dismissals = 0

        // WHEN
        WooPosModalHeader.Shown(title = TITLE, close = close).onSystemBack { dismissals++ }
        WooPosModalHeader.None.onSystemBack { dismissals++ }

        // THEN
        assertThat(dismissals).isEqualTo(2)
    }

    @Test
    fun `given a shown header with nothing in it, when resolving it, then it is none`() {
        // WHEN
        val result = WooPosModalHeader.Shown(title = null, close = null).orNoneWhenEmpty()

        // THEN
        assertThat(result).isEqualTo(WooPosModalHeader.None)
    }

    @Test
    fun `given a shown header with only a title, only close or only back, when resolving it, then it stays shown`() {
        // GIVEN
        val headers = listOf(
            WooPosModalHeader.Shown(title = TITLE, close = null),
            WooPosModalHeader.Shown(title = null, close = close),
            WooPosModalHeader.Shown(title = null, close = null, back = back),
        )

        // WHEN
        val result = headers.map { it.orNoneWhenEmpty() }

        // THEN
        assertThat(result).isEqualTo(headers)
    }

    @Test
    fun `given a shown header that only reserves space, when resolving it, then it stays shown`() {
        // GIVEN
        val header = WooPosModalHeader.Shown(
            title = null,
            close = null,
            reserveSpaceFor = listOf(WooPosModalHeader.Reserved(TITLE, WooPosModalHeader.ReservedButtons.CLOSE)),
        )

        // WHEN
        val result = header.orNoneWhenEmpty()

        // THEN
        assertThat(result).isEqualTo(header)
    }

    private companion object {
        const val TITLE = "Card reader"
    }
}
