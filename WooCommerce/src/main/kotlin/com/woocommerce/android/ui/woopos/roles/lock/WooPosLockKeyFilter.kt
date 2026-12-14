package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent

internal class WooPosLockKeyFilter {
    private var canActivate = true

    fun onKeyEvent(event: KeyEvent): Boolean {
        val isKeyDown = event.action == KeyEvent.ACTION_DOWN
        return when {
            event.keyCode in ACTIVATION_KEYS -> isKeyDown && !canActivate
            event.keyCode in FOCUS_KEYS -> {
                if (isKeyDown) canActivate = true
                false
            }
            // Typed characters block activation until the next focus key, so a scan's Enter cannot press a key.
            event.isPrintingKey -> {
                canActivate = false
                true
            }
            else -> event.keyCode == KeyEvent.KEYCODE_DEL
        }
    }

    private companion object {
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
