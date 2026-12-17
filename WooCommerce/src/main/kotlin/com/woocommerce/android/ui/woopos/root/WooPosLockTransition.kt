package com.woocommerce.android.ui.woopos.root

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Picture
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.view.animation.PathInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.doOnPreDraw
import androidx.core.view.drawToBitmap
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import kotlin.math.roundToInt

internal class WooPosLockTransition(
    private val sale: Window,
    private val motionEnabled: () -> Boolean = ValueAnimator::areAnimatorsEnabled,
    private val isActive: () -> Boolean,
) {
    private var dialog: View? = null
    private var pending: OneShotPreDrawListener? = null
    private var cover: BitmapDrawable? = null
    private var animation: ValueAnimator? = null
    private var previous: WooPosAccessSessionState? = null
    private val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
        if (!focused) cancel()
    }

    fun onSessionChanged(state: WooPosAccessSessionState) {
        val from = previous
        previous = state
        when (state) {
            is WooPosAccessSessionState.Locked -> when {
                state.manual && from?.isLocked == true -> Unit
                state.manual && from is WooPosAccessSessionState.Unlocked && animation == null ->
                    coverSale(sale.decorView)
                state.status == WooPosPINEntryStatus.Checking && from?.isLocked == true -> prepareUnlock()
                else -> cancel()
            }
            is WooPosAccessSessionState.Unlocked -> showUnlock(from)
            WooPosAccessSessionState.Unprotected -> cancel()
        }
    }

    private fun showUnlock(from: WooPosAccessSessionState?) {
        val frame = cover
        val wasCheckingPIN = from is WooPosAccessSessionState.Locked && !from.manual &&
            from.status == WooPosPINEntryStatus.Checking
        if (!wasCheckingPIN || frame == null || !canAnimate()) return cancel()

        // The final PIN dot may have finished animating during verification.
        if (dialog?.snapshot(frame.bitmap) == null) return cancel()
        frame.invalidateSelf()
        fade(sale.decorView, frame, UNLOCK_GROWTH)
    }

    private fun prepareUnlock() {
        cancel()
        val view = dialog ?: return
        // The dialog can disappear before the activity submits its first unlocked frame.
        // Keep an opaque copy underneath it. Only success starts a fade.
        pending = view.doOnPreDraw { coverSale(view) }
        view.invalidate()
    }

    fun onSaleFocusLost() {
        if (dialog == null) cancel()
    }

    private fun canAnimate() = isActive() && motionEnabled() &&
        sale.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0

    private fun coverSale(source: View) {
        pending = null
        if (!source.isLaidOut || !source.hasWindowFocus() || !canAnimate()) return
        val frame = source.snapshot() ?: return
        cover = sale.decorView.show(frame)
    }

    private fun View.snapshot(reuse: Bitmap? = null): Bitmap? = try {
        when {
            reuse != null -> reuse.also { draw(Canvas(it)) }
            this === sale.decorView && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                // Product thumbnails can be hardware bitmaps, which a software canvas cannot draw.
                val picture = Picture()
                draw(picture.beginRecording(width, height))
                picture.endRecording()
                Bitmap.createBitmap(picture)
            }
            else -> drawToBitmap()
        }
    } catch (_: IllegalArgumentException) {
        // Keep the opaque lock if the surface cannot be copied.
        null
    }

    fun attach(view: View) {
        dialog = view
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        val frame = cover ?: return
        pending = view.doOnPreDraw {
            pending = null
            if (canAnimate()) fade(view, view.show(frame.bitmap)) else cancel()
        }
    }

    fun detach(view: View) {
        if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        if (dialog === view) {
            dialog = null
            if (previous?.isLocked == true) cancel()
        }
    }

    private fun View.show(frame: Bitmap): BitmapDrawable =
        BitmapDrawable(resources, frame).also {
            it.setBounds(0, 0, width, height)
            overlay.add(it)
        }

    private fun fade(host: View, drawable: BitmapDrawable, growth: Float = 0f) {
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MILLIS
            interpolator = EASE_OUT
            addUpdateListener {
                if (!canAnimate()) {
                    it.cancel()
                    return@addUpdateListener
                }
                val progress = it.animatedFraction
                val dx = (host.width * growth * progress / 2).roundToInt()
                val dy = (host.height * growth * progress / 2).roundToInt()
                drawable.setBounds(-dx, -dy, host.width + dx, host.height + dy)
                drawable.alpha = (OPAQUE * (1f - progress)).roundToInt()
            }
            doOnEnd {
                host.overlay.remove(drawable)
                removeCover()
                animation = null
            }
        }
        animation = animator
        animator.start()
    }

    private fun removeCover() {
        cover?.let { sale.decorView.overlay.remove(it) }
        cover = null
    }

    fun cancel() {
        pending?.removeListener()
        pending = null
        animation?.cancel()
        removeCover()
    }

    private companion object {
        const val FADE_MILLIS = 200L
        const val UNLOCK_GROWTH = 0.04f
        const val OPAQUE = 255
        val EASE_OUT = PathInterpolator(0f, 0f, 0.58f, 1f)
    }
}
