package com.woocommerce.android.ui.woopos.home.items.coupons.creation

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window

internal class WooPosInputReportingWindowCallback(
    private val original: Window.Callback,
    private val onUserInteraction: () -> Unit,
) : Window.Callback by original {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) onUserInteraction()
        return original.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onUserInteraction()
        return original.dispatchTouchEvent(event)
    }
}
