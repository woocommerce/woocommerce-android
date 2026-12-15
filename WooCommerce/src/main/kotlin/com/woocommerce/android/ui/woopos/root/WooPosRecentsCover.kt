package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.color.MaterialColors

internal class WooPosRecentsCover(
    private val activity: ComponentActivity,
    private val isProtected: () -> Boolean,
) : DefaultLifecycleObserver {
    private var isTopResumed = false
    private var cover by mutableStateOf<Dialog?>(null)
    private val backgroundColor by lazy(LazyThreadSafetyMode.NONE) {
        MaterialColors.getColor(activity, android.R.attr.colorBackground, "WooPosRecentsCover")
    }

    // The inactivity timer can open the lock dialog above an existing cover.
    val lockModifier = Modifier.drawWithContent {
        if (cover == null) drawContent() else drawRect(Color(backgroundColor))
    }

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
        if (!canShow || isTopResumed || !isProtected()) {
            hide()
            return
        }
        if (cover != null) return
        cover = Dialog(activity, android.R.style.Theme_Material_NoActionBar).apply {
            setCancelable(false)
            checkNotNull(window).apply {
                setBackgroundDrawable(backgroundColor.toDrawable())
                setWindowAnimations(0)
                addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            }
            show()
        }
    }

    private fun hide() {
        cover?.dismiss()
        cover = null
    }
}
