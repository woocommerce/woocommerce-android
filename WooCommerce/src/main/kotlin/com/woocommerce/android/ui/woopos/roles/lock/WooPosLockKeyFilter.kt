package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent

internal class WooPosLockKeyFilter {
    private var focusMovesBeforeActivation = 0

    fun onKeyEvent(event: KeyEvent): Boolean {
        val isKeyDown = event.action == KeyEvent.ACTION_DOWN
        val isNewPress = isKeyDown && event.repeatCount == 0
        return when {
            event.keyCode in ACTIVATION_KEYS -> isKeyDown && focusMovesBeforeActivation > 0
            event.keyCode in FOCUS_KEYS -> {
                if (isNewPress && focusMovesBeforeActivation > 0) focusMovesBeforeActivation--
                false
            }
            // A scan can end with Tab and Enter, so its Tab alone must not let the Enter press the focused key.
            event.isPrintingKey -> {
                if (isKeyDown) focusMovesBeforeActivation = FOCUS_MOVES_AFTER_TYPING
                true
            }
            else -> event.keyCode == KeyEvent.KEYCODE_DEL
        }
    }

    fun onUnhandledKeyEvent(event: KeyEvent): Boolean = event.isPrintingKey && onKeyEvent(event)

    private companion object {
        const val FOCUS_MOVES_AFTER_TYPING = 2
        val ACTIVATION_KEYS = setOf(
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_DPAD_CENTER,
        )
        val FOCUS_KEYS = setOf(
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        )
    }
}
