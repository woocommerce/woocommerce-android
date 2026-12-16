package com.woocommerce.android.ui.woopos.home.items.coupons.creation

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class WooPosInputReportingWindowCallbackTest {
    private val dialog: Window.Callback = mock()
    private var interactions = 0
    private val callback = WooPosInputReportingWindowCallback(dialog) { interactions++ }

    @Test
    fun `given a dialog gesture, when it starts, then report once and forward every touch`() {
        // GIVEN
        val down = touch(MotionEvent.ACTION_DOWN)
        val move = touch(MotionEvent.ACTION_MOVE)
        val up = touch(MotionEvent.ACTION_UP)
        whenever(dialog.dispatchTouchEvent(down)).thenReturn(true)

        // WHEN
        val handled = callback.dispatchTouchEvent(down)
        val reportsAtStart = interactions
        callback.dispatchTouchEvent(move)
        callback.dispatchTouchEvent(up)

        // THEN
        assertThat(handled).isTrue()
        assertThat(reportsAtStart).isEqualTo(1)
        assertThat(interactions).isEqualTo(1)
        verify(dialog).dispatchTouchEvent(down)
        verify(dialog).dispatchTouchEvent(move)
        verify(dialog).dispatchTouchEvent(up)
    }

    @Test
    fun `given a dialog ignores a tap, when reporting activity, then leave the tap unconsumed`() {
        // GIVEN
        val down = touch(MotionEvent.ACTION_DOWN)
        whenever(dialog.dispatchTouchEvent(down)).thenReturn(false)

        // WHEN
        val handled = callback.dispatchTouchEvent(down)

        // THEN
        assertThat(handled).isFalse()
        assertThat(interactions).isEqualTo(1)
    }

    @Test
    fun `given a dialog key press, when forwarded, then report only key down and preserve handling`() {
        // GIVEN
        val down = mock<KeyEvent> { on { action }.thenReturn(KeyEvent.ACTION_DOWN) }
        val up = mock<KeyEvent> { on { action }.thenReturn(KeyEvent.ACTION_UP) }
        whenever(dialog.dispatchKeyEvent(down)).thenReturn(true)

        // WHEN
        val handledDown = callback.dispatchKeyEvent(down)
        val reportsAtStart = interactions
        val handledUp = callback.dispatchKeyEvent(up)

        // THEN
        assertThat(reportsAtStart).isEqualTo(1)
        assertThat(interactions).isEqualTo(1)
        assertThat(handledDown).isTrue()
        assertThat(handledUp).isFalse()
        verify(dialog).dispatchKeyEvent(down)
        verify(dialog).dispatchKeyEvent(up)
    }

    private fun touch(action: Int): MotionEvent = mock {
        on { actionMasked }.thenReturn(action)
    }
}
