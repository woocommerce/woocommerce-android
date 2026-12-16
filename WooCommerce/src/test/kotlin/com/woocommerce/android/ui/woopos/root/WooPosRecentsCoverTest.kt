package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import androidx.activity.ComponentActivity
import com.woocommerce.android.R
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class WooPosRecentsCoverTest {
    private val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    private val activity = controller.get()
    private var isProtected = false
    private val cover = WooPosRecentsCover(activity) { isProtected }

    @After
    fun tearDown() {
        controller.close()
    }

    @Test
    fun `given a protected dialog, when POS loses and regains top position, then only the cover is removed`() {
        // GIVEN
        val approval = Dialog(activity).apply { show() }

        // WHEN
        val privacyWindow = showCover()

        // THEN
        assertThat(privacyWindow).isNotSameAs(approval)
        assertThat(privacyWindow.isShowing).isTrue()
        cover.onTopResumedActivityChanged(true)
        assertThat(privacyWindow.isShowing).isFalse()
        assertThat(approval.isShowing).isTrue()
        approval.dismiss()
    }

    @Test
    fun `given a light theme, when POS is covered, then the preview matches the opaque window background`() {
        // GIVEN
        activity.setTheme(android.R.style.Theme_Material_Light_NoActionBar)
        val background = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.colorBackground, background, true)

        // WHEN
        val window = checkNotNull(showCover().window)

        // THEN
        val color = (window.decorView.background as ColorDrawable).color
        assertThat(color).isEqualTo(background.data)
        assertThat(Color.alpha(color)).isEqualTo(255)
    }

    @Test
    fun `given translucent reader onboarding, when POS loses top position, then its cover is opaque`() {
        // GIVEN
        activity.setTheme(R.style.Theme_WooPos_Transparent)

        // WHEN
        val window = checkNotNull(showCover().window)

        // THEN
        val background = window.decorView.background as ColorDrawable
        assertThat(Color.alpha(background.color)).isEqualTo(255)
    }

    @Test
    fun `given unprotected POS, when the launcher takes focus, then no window covers the register`() {
        // WHEN
        cover.onTopResumedActivityChanged(false)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    @Test
    fun `given an authorized exit, when POS loses top position, then no cover opens on the finishing activity`() {
        // GIVEN
        activity.finish()

        // WHEN
        isProtected = true
        cover.onTopResumedActivityChanged(false)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    @Test
    fun `given a live preview, when protection changes, then there is at most one cover`() {
        // GIVEN
        val initial = showCover()

        // WHEN
        cover.update()
        isProtected = false
        cover.update()

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isSameAs(initial)
        assertThat(initial.isShowing).isFalse()
    }

    @Test
    fun `given stopped POS, when a late lock arrives, then the window stays closed`() {
        // GIVEN
        showCover()
        controller.pause().stop()
        assertThat(ShadowDialog.getLatestDialog().isShowing).isFalse()

        // WHEN
        cover.update()

        // THEN
        assertThat(ShadowDialog.getLatestDialog().isShowing).isFalse()
    }

    @Test
    fun `given a translucent activity over POS, when protection updates, then the paused register stays visible`() {
        // GIVEN
        val preview = showCover()
        controller.pause()

        // WHEN
        cover.update()

        // THEN
        assertThat(preview.isShowing).isFalse()
        assertThat(ShadowDialog.getLatestDialog()).isSameAs(preview)
    }

    @Test
    fun `given protected POS, when resumed without a top position callback, then the register stays covered`() {
        // GIVEN
        controller.pause().stop()
        isProtected = true

        // WHEN
        controller.restart().start().resume()

        // THEN
        assertThat(ShadowDialog.getLatestDialog().isShowing).isTrue()
    }

    @Test
    @Config(sdk = [32])
    fun `given Android 12L, when protected POS loses top position, then no extra window opens`() {
        // GIVEN
        isProtected = true

        // WHEN
        cover.onTopResumedActivityChanged(false)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    private fun showCover(): Dialog {
        isProtected = true
        cover.onTopResumedActivityChanged(false)
        return ShadowDialog.getLatestDialog()
    }
}
