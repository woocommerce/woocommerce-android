package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import androidx.activity.ComponentActivity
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
    private val cover = WooPosRecentsCover(activity)

    @After
    fun tearDown() {
        controller.close()
    }

    @Test
    fun `given a protected dialog, when POS loses and regains top position, then only the cover is removed`() {
        // GIVEN
        val approval = Dialog(activity).apply { show() }

        // WHEN
        cover.update(isTopResumed = false, isProtected = true)
        val privacyWindow = ShadowDialog.getLatestDialog()

        // THEN
        assertThat(privacyWindow).isNotSameAs(approval)
        assertThat(privacyWindow.isShowing).isTrue()
        cover.update(isTopResumed = true, isProtected = true)
        assertThat(privacyWindow.isShowing).isFalse()
        assertThat(approval.isShowing).isTrue()
        approval.dismiss()
    }

    @Test
    fun `given unprotected POS, when the launcher takes focus, then no window covers the register`() {
        // WHEN
        cover.update(isTopResumed = false, isProtected = false)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    @Test
    fun `given an authorized exit, when POS loses top position, then no cover opens on the finishing activity`() {
        // GIVEN
        activity.finish()

        // WHEN
        cover.update(isTopResumed = false, isProtected = true)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isNull()
    }

    @Test
    fun `given a live preview, when protection changes, then there is at most one cover`() {
        // GIVEN
        cover.update(isTopResumed = false, isProtected = true)
        val initial = ShadowDialog.getLatestDialog()

        // WHEN
        cover.update(isTopResumed = false, isProtected = true)
        cover.update(isTopResumed = false, isProtected = false)

        // THEN
        assertThat(ShadowDialog.getLatestDialog()).isSameAs(initial)
        assertThat(initial.isShowing).isFalse()
    }

    @Test
    fun `given stopped POS, when a late lock arrives, then the window stays closed`() {
        // GIVEN
        cover.update(isTopResumed = false, isProtected = true)
        controller.pause().stop()
        assertThat(ShadowDialog.getLatestDialog().isShowing).isFalse()

        // WHEN
        cover.update(isTopResumed = false, isProtected = true)

        // THEN
        assertThat(ShadowDialog.getLatestDialog().isShowing).isFalse()
    }
}
