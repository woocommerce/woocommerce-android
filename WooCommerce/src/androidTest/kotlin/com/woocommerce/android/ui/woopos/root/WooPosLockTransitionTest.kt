package com.woocommerce.android.ui.woopos.root

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.drawToBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState.Locked
import com.woocommerce.android.ui.woopos.roles.lock.WooPosAccessSessionState.Unlocked
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosLockTransitionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var transition: WooPosLockTransition
    private lateinit var lock: Dialog
    private var active = true
    private val checking = Locked(WooPosPINEntryStatus.Checking)
    private val unlocked = Unlocked(WooPosLocalRole.ADMIN)

    @Before
    fun showLock() {
        compose.runOnIdle {
            val window = compose.activity.window
            window.decorView.setBackgroundColor(Color.BLUE)
            transition = WooPosLockTransition(window) { active }
            transition.onSessionChanged(Locked(WooPosPINEntryStatus.Idle))
            lock = Dialog(compose.activity, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
            val dialog = requireNotNull(lock.window)
            dialog.setBackgroundDrawable(ColorDrawable(Color.RED))
            lock.show()
            transition.attach(dialog.decorView)
        }
        compose.waitUntil { lock.window?.decorView?.hasWindowFocus() == true }
    }

    @After
    fun closeLock() {
        compose.runOnIdle {
            transition.cancel()
            lock.dismiss()
        }
    }

    @Test
    fun relockRemovesTheOutgoingFrameBeforeTheNextDraw() {
        checkPIN()
        compose.runOnIdle {
            transition.onSessionChanged(unlocked)
            lock.dismiss()
            assertThat(salePixel()).isEqualTo(Color.RED)
            transition.onSessionChanged(Locked(WooPosPINEntryStatus.Idle))
            assertThat(salePixel()).isEqualTo(Color.BLUE)
        }
    }

    @Test
    fun leavingTheAppImmediatelyDiscardsTheOutgoingFrame() {
        checkPIN()
        compose.runOnIdle {
            transition.onSessionChanged(unlocked)
            assertThat(salePixel()).isEqualTo(Color.RED)
            transition.cancel()
            assertThat(salePixel()).isEqualTo(Color.BLUE)
        }
    }

    @Test
    fun inactiveOwnerSkipsUnlock() {
        compose.runOnIdle {
            active = false
            transition.onSessionChanged(checking)
            transition.onSessionChanged(unlocked)
            assertThat(salePixel()).isEqualTo(Color.BLUE)
        }
    }

    @Test
    fun failedPINDiscardsTheCopyUnderTheLiveDialog() {
        checkPIN()
        compose.runOnIdle {
            transition.onSessionChanged(Locked(WooPosPINEntryStatus.Incorrect))
            assertThat(lock.isShowing).isTrue()
            assertThat(salePixel()).isEqualTo(Color.BLUE)
        }
    }

    @Test
    fun secureWindowNeverCopiesTheSale() {
        compose.runOnIdle {
            transition.onSessionChanged(unlocked)
            lock.dismiss()
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        compose.waitUntil { compose.activity.hasWindowFocus() }
        compose.runOnIdle {
            transition.onSessionChanged(Locked(WooPosPINEntryStatus.Checking, manual = true))
            compose.activity.window.decorView.setBackgroundColor(Color.BLACK)
            assertThat(salePixel()).isEqualTo(Color.BLACK)
        }
    }

    private fun checkPIN() {
        compose.runOnIdle { transition.onSessionChanged(checking) }
        compose.waitForIdle()
        compose.runOnIdle { assertThat(salePixel()).isEqualTo(Color.RED) }
    }

    private fun salePixel(): Int {
        val image = compose.activity.window.decorView.drawToBitmap()
        return image.getPixel(image.width / 2, image.height / 2)
    }
}
