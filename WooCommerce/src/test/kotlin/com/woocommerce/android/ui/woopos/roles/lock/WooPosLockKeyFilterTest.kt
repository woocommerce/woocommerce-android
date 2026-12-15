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
    fun `when an activation key is pressed, then it is not consumed`() {
        ACTIVATION_KEYS.forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(false)
        }
    }

    @Test
    fun `when a focus key is pressed, then it is not consumed`() {
        FOCUS_KEYS.forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(false)
        }
    }

    @Test
    fun `when a character is typed, then it is consumed`() {
        listOf(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_A).forEach { keyCode ->
            assertThat(filter.press(keyCode)).describedAs("key %d", keyCode).containsOnly(true)
        }
    }

    @Test
    fun `when Backspace is pressed, then it is consumed`() {
        assertThat(filter.press(KeyEvent.KEYCODE_DEL)).containsOnly(true)
    }

    @Test
    fun `given digits were typed, when an activation key goes down, then it is consumed`() {
        ACTIVATION_KEYS.forEach { keyCode ->
            // GIVEN
            val filter = WooPosLockKeyFilter()
            repeat(4) { filter.press(KeyEvent.KEYCODE_1) }

            // WHEN
            val consumed = filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))

            // THEN
            assertThat(consumed).describedAs("key %d", keyCode).isTrue()
        }
    }

    @Test
    fun `given digits were typed, when an activation key goes up, then it is not consumed`() {
        // GIVEN
        filter.press(KeyEvent.KEYCODE_1)

        // WHEN
        val consumed = filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))

        // THEN
        assertThat(consumed).isFalse()
    }

    @Test
    fun `given an uppercase scan, when Enter is pressed, then it is consumed`() {
        // GIVEN
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT))
        filter.press(KeyEvent.KEYCODE_A)
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT))

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter.first()).isTrue()
    }

    @Test
    fun `given a scan ending with Tab, when its Enter arrives, then it is consumed`() {
        // GIVEN
        repeat(4) { filter.press(KeyEvent.KEYCODE_1) }
        filter.press(KeyEvent.KEYCODE_TAB)

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter.first()).isTrue()
    }

    @Test
    fun `given digits were typed, when focus moves twice, then activation keys are not consumed`() {
        FOCUS_KEYS.forEach { focusKey ->
            // GIVEN
            filter.press(KeyEvent.KEYCODE_2)
            repeat(2) { filter.press(focusKey) }

            // WHEN
            val enter = filter.press(KeyEvent.KEYCODE_ENTER)

            // THEN
            assertThat(enter).describedAs("after key %d", focusKey).containsOnly(false)
        }
    }

    @Test
    fun `given digits were typed, when a held focus key is released, then Enter is consumed`() {
        // GIVEN
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB))
        filter.press(KeyEvent.KEYCODE_2)
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_TAB))

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter.first()).isTrue()
    }

    @Test
    fun `given Backspace was pressed, when Enter is pressed, then it is not consumed`() {
        // GIVEN
        filter.press(KeyEvent.KEYCODE_DEL)

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter).containsOnly(false)
    }

    @Test
    fun `given digits were typed, when a focus key is held, then Enter is consumed`() {
        // GIVEN
        filter.press(KeyEvent.KEYCODE_2)
        repeat(3) { filter.onKeyEvent(KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB, it)) }
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_TAB))

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter.first()).isTrue()
    }

    @Test
    fun `given a digit is released after a focus move, when focus moves again, then Enter is not consumed`() {
        // GIVEN
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_2))
        filter.press(KeyEvent.KEYCODE_TAB)
        filter.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_2))
        filter.press(KeyEvent.KEYCODE_TAB)

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(enter).containsOnly(false)
    }

    @Test
    fun `given digits were typed without focus, when Tab and Enter follow, then Enter is consumed`() {
        // GIVEN
        val digit = filter.onUnhandledKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_2))
        filter.press(KeyEvent.KEYCODE_TAB)

        // WHEN
        val enter = filter.press(KeyEvent.KEYCODE_ENTER)

        // THEN
        assertThat(digit).isTrue()
        assertThat(enter.first()).isTrue()
    }

    @Test
    fun `given digits were typed, when an unhandled focus key arrives, then it does not count`() {
        // GIVEN
        filter.press(KeyEvent.KEYCODE_2)
        filter.press(KeyEvent.KEYCODE_TAB)

        // WHEN
        val consumed = filter.onUnhandledKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB))

        // THEN
        assertThat(consumed).isFalse()
        assertThat(filter.press(KeyEvent.KEYCODE_ENTER).first()).isTrue()
    }

    private fun WooPosLockKeyFilter.press(keyCode: Int) = listOf(
        onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode)),
        onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode)),
    )

    private companion object {
        val ACTIVATION_KEYS = listOf(
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_CENTER,
        )
        val FOCUS_KEYS = listOf(
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        )
    }
}
