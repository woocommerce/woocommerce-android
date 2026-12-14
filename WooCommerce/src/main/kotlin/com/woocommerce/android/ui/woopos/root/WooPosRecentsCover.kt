package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

internal class WooPosRecentsCover(private val activity: ComponentActivity) : DefaultLifecycleObserver {
    private var cover: Dialog? = null

    init {
        activity.lifecycle.addObserver(this)
    }

    // Recents can keep the activity resumed and display its live windows, including POS dialogs.
    fun update(isTopResumed: Boolean, isProtected: Boolean) {
        val canShow = !activity.isFinishing && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (isTopResumed || !isProtected || !canShow) {
            hide()
            return
        }
        if (cover != null) return
        cover = Dialog(activity, android.R.style.Theme_Material_NoActionBar).apply {
            setCancelable(false)
            checkNotNull(window).apply {
                setBackgroundDrawable(ColorDrawable(Color.BLACK))
                setWindowAnimations(0)
                addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            }
            show()
        }
    }

    override fun onStop(owner: LifecycleOwner) = hide()

    private fun hide() {
        cover?.dismiss()
        cover = null
    }
}
