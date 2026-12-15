package com.woocommerce.android.ui.woopos.home.items.coupons.creation

import android.view.MotionEvent
import android.view.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class WooPosDialogInteractionsTest {
    private val dialog: Window.Callback = mock()
    private var interactions = 0
    private val callback = WooPosDialogInteractions(dialog) { interactions++ }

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

    private fun touch(action: Int): MotionEvent = mock {
        on { actionMasked }.thenReturn(action)
    }
}
