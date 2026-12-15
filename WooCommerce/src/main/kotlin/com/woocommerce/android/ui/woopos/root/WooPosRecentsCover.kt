package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.color.MaterialColors

internal val LocalWooPosRecentsCover = staticCompositionLocalOf<WooPosRecentsCover?> { null }

internal class WooPosRecentsCover(
    private val activity: ComponentActivity,
    private val isProtected: () -> Boolean,
) : DefaultLifecycleObserver {
    private var isTopResumed = false
    private var cover by mutableStateOf<Dialog?>(null)

    val isShowing: Boolean
        get() = cover != null

    init {
        activity.lifecycle.addObserver(this)
    }

    fun onTopResumedActivityChanged(isTopResumed: Boolean) {
        this.isTopResumed = isTopResumed
        update()
    }

    override fun onResume(owner: LifecycleOwner) = update()

    override fun onPause(owner: LifecycleOwner) = hide()

    // Recents can keep the activity resumed and display its live windows, including POS dialogs.
    fun update() {
        val canShow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing
        if (!canShow || isTopResumed || !isProtected()) return hide()
        if (cover != null) return
        val backgroundColor = MaterialColors.getColor(activity, android.R.attr.colorBackground, "WooPosRecentsCover")
        cover = Dialog(activity, android.R.style.Theme_Material_NoActionBar).apply {
            setCancelable(false)
            checkNotNull(window).apply {
                setBackgroundDrawable(backgroundColor.toDrawable())
                setWindowAnimations(0)
                // Cover keyboard suggestions but let a tap restore POS focus in split screen.
                addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            }
            show()
        }
    }

    private fun hide() {
        cover?.dismiss()
        cover = null
    }
}
