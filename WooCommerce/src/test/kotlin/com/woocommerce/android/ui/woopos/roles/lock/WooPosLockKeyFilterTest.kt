package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WooPosLockKeyFilterTest {
    private val filter = WooPosLockKeyFilter()

    @Test
    fun `when an activation key is pressed, then it reaches the focused control`() {
        listOf(
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_CENTER,
        ).forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(false)
        }
    }

    @Test
    fun `when a focus key is pressed, then it moves focus`() {
        listOf(
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        ).forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(false)
        }
    }

    @Test
    fun `when a character or Backspace is typed, then it is blocked`() {
        listOf(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DEL).forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(true)
        }
    }

    @Test
    fun `given a scan typed digits, when its Enter arrives, then the focused control is not activated`() {
        // GIVEN
        repeat(4) { filter.press(KeyEvent.KEYCODE_1) }

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)
        val space = filter.press(KeyEvent.KEYCODE_SPACE)

        // THEN
        assertThat(enter + space).containsOnly(true)
    }

    @Test
    fun `given a scan typed digits, when focus moves, then activation keys work again`() {
        listOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_RIGHT).forEach { focusKey ->
            // GIVEN
            filter.press(KeyEvent.KEYCODE_2)
            filter.press(focusKey)

            // WHEN
            val enter = filter.press(KeyEvent.KEYCODE_ENTER)

            // THEN
            assertThat(enter).describedAs("after key %d", focusKey).containsOnly(false)
        }
    }

    private fun WooPosLockKeyFilter.press(keyCode: Int) = listOf(
        consumes(KeyEvent(KeyEvent.ACTION_DOWN, keyCode)),
        consumes(KeyEvent(KeyEvent.ACTION_UP, keyCode)),
    )
}
