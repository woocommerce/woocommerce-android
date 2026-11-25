package com.woocommerce.android.ui.woopos.root

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.WooCommerce
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class WooPosPresentationReturnTest {
    @Test
    fun retainedActivityWaitsForThePosOwnerAndCanReturnWithoutRecreation() {
        val returned = CountDownLatch(1)
        lateinit var original: ComponentActivity
        lateinit var request: Intent
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                original = activity
                WooPosActivity.retainPresentation(activity)
                request = request(activity, activity.taskId, returned)
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                WooPosActivity.confirmPresentationReturn(request)
            }
            assertThat(returned.await(5, TimeUnit.SECONDS)).isTrue()
            assertThat(scenario.state).isEqualTo(Lifecycle.State.CREATED)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                original.startActivity(
                    Intent().setComponent(original.componentName).setFlags(
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                )
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { assertThat(it).isSameAs(original) }
        }
    }

    @Test
    fun staleTaskAndDestroyedActivityCannotConfirmReturn() {
        val returned = CountDownLatch(1)
        lateinit var wrongTask: Intent
        lateinit var destroyed: Intent
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                WooPosActivity.retainPresentation(activity)
                wrongTask = request(activity, activity.taskId + 1, returned)
                destroyed = request(activity, activity.taskId, returned)
            }
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                WooPosActivity.confirmPresentationReturn(wrongTask)
            }
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            WooPosActivity.confirmPresentationReturn(destroyed)
        }
        assertThat(returned.await(300, TimeUnit.MILLISECONDS)).isFalse()
    }

    private fun request(
        activity: ComponentActivity,
        taskId: Int,
        returned: CountDownLatch,
    ): Intent = Intent().apply {
        putExtra(WooCommerce.POS_RESTORE_PRESENTATION, activity.componentName)
        putExtra(WooCommerce.POS_PRESENTATION_TASK, taskId)
        putExtra(
            WooCommerce.POS_PRESENTATION_REPLY,
            object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                    returned.countDown()
                }
            }
        )
    }
}
