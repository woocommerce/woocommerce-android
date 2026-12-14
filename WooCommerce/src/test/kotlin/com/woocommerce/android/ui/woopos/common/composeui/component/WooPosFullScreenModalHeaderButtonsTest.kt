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
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.Shown(
                title = TITLE,
                buttons = WooPosModalHeader.Buttons.Close(close),
            )
        )

        // THEN
        assertThat(result).isEqualTo(WooPosFullScreenModalHeaderButtons(leading = null, trailing = Button.Close(close)))
    }

    @Test
    fun `given back, when resolving buttons, then back is before the title and close is after it`() {
        // WHEN
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.Shown(
                title = TITLE,
                buttons = WooPosModalHeader.Buttons.BackAndClose(back = back, close = close),
            )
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
            WooPosModalHeader.Shown(
                title = TITLE,
                buttons = WooPosModalHeader.Buttons.BackAndClose(back = disabledBack, close = disabledClose),
            )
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
        val result = WooPosFullScreenModalHeaderButtons.of(
            WooPosModalHeader.Shown(
                title = TITLE,
                buttons = WooPosModalHeader.Buttons.None,
            )
        )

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
            buttons = WooPosModalHeader.Buttons.BackAndClose(
                back = WooPosModalHeader.Action({ backClicks++ }),
                close = close
            ),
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
            buttons = WooPosModalHeader.Buttons.BackAndClose(
                back = WooPosModalHeader.Action(onClick = { backClicks++ }, enabled = false),
                close = close
            ),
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
        WooPosModalHeader.Shown(
            title = TITLE,
            buttons = WooPosModalHeader.Buttons.Close(close),
        ).onSystemBack { dismissals++ }
        WooPosModalHeader.None.onSystemBack { dismissals++ }

        // THEN
        assertThat(dismissals).isEqualTo(2)
    }

    @Test
    fun `given a shown header with nothing in it, when resolving it, then it is none`() {
        // WHEN
        val result = WooPosModalHeader.Shown(
            title = null,
            buttons = WooPosModalHeader.Buttons.None,
        ).orNoneWhenEmpty()

        // THEN
        assertThat(result).isEqualTo(WooPosModalHeader.None)
    }

    @Test
    fun `given a shown header with only a title or only buttons, when resolving it, then it stays shown`() {
        // GIVEN
        val headers = listOf(
            WooPosModalHeader.Shown(
                title = TITLE,
                buttons = WooPosModalHeader.Buttons.None,
            ),
            WooPosModalHeader.Shown(
                title = null,
                buttons = WooPosModalHeader.Buttons.Close(close),
            ),
            WooPosModalHeader.Shown(
                title = null,
                buttons = WooPosModalHeader.Buttons.BackAndClose(back = back, close = close),
            ),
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
            buttons = WooPosModalHeader.Buttons.None,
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
