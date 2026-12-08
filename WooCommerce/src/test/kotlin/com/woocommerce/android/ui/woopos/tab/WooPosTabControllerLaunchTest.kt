package com.woocommerce.android.ui.woopos.tab

import android.content.Intent
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.woopos.root.WooPosActivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WooPosTabControllerLaunchTest {
    @Test
    fun `when the POS tab opens POS, then POS starts above Store Management in the same task`() {
        // GIVEN
        val activity: MainActivity = mock { on { packageName }.thenReturn("com.woocommerce.android") }
        val controller = WooPosTabController(mock(), mock(), mock(), mock(), mock(), mock())
        WooPosTabController::class.java.getDeclaredField("activity").apply { isAccessible = true }
            .set(controller, activity)

        // WHEN
        controller.navigateToPOS()

        // THEN
        val intent = argumentCaptor<Intent>().apply { verify(activity).startActivity(capture()) }.firstValue
        assertThat(intent.component?.className).isEqualTo(WooPosActivity::class.java.name)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isZero()
    }
}
