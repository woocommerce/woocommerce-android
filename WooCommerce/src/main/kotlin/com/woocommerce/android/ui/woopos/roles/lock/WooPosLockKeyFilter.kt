package com.woocommerce.android.ui.woopos.roles.lock

import android.view.KeyEvent

internal class WooPosLockKeyFilter {
    private var canActivate = true

    fun consumes(event: KeyEvent): Boolean = when (event.keyCode) {
        in ACTIVATION_KEYS -> !canActivate
        in FOCUS_KEYS -> {
            canActivate = true
            false
        }
        // Typed characters block activation until focus moves, so a scan's trailing Enter cannot press a key.
        else -> (event.isPrintingKey || event.keyCode == KeyEvent.KEYCODE_DEL).also { if (it) canActivate = false }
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
