package com.woocommerce.android.ui.woopos.root

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WooPosPaymentActivityMonitorTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val receiver = WooPosPaymentActivityMonitor.Receiver()
    private var deliveredBroadcasts = 0

    @Before
    fun reset() {
        receiver.onReceive(context, visibility(false))
    }

    @Test
    fun `given SDK screen is visible, when it stops, then SDK foreground is cleared`() {
        receiver.onReceive(context, visibility(true, mock()))
        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isTrue()

        receiver.onReceive(context, visibility(false))

        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isFalse()
    }

    @Test
    fun `given SDK screen is visible, when its process dies, then SDK foreground is cleared`() {
        val process: IBinder = mock()
        receiver.onReceive(context, visibility(true, process))
        val recipient = argumentCaptor<IBinder.DeathRecipient>()
        verify(process).linkToDeath(recipient.capture(), eq(0))

        recipient.firstValue.binderDied()
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isFalse()
    }

    @Test
    fun `given new SDK process is visible, when the old death callback arrives, then it stays foreground`() {
        val oldProcess: IBinder = mock()
        receiver.onReceive(context, visibility(true, oldProcess))
        val recipient = argumentCaptor<IBinder.DeathRecipient>()
        verify(oldProcess).linkToDeath(recipient.capture(), eq(0))
        receiver.onReceive(context, visibility(true, mock()))

        recipient.firstValue.binderDied()
        shadowOf(Looper.getMainLooper()).idle()

        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isTrue()
        receiver.onReceive(context, visibility(false))
    }

    @Test
    fun `given SDK process is registered, when its screen starts and stops, then main process sees visible then hidden`() {
        WooPosPaymentActivityMonitor.register(context)
        val screen = Robolectric.buildActivity(Activity::class.java).create().start()

        deliverSdkBroadcasts()
        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isTrue()

        screen.stop()
        deliverSdkBroadcasts()

        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isFalse()
    }

    @Test
    fun `given SDK screen is visible, when another SDK screen takes over, then SDK foreground never drops`() {
        WooPosPaymentActivityMonitor.register(context)
        val first = Robolectric.buildActivity(Activity::class.java).create().start()
        val second = Robolectric.buildActivity(Activity::class.java).create().start()

        first.stop()

        assertThat(sdkBroadcasts().map { it.getBooleanExtra("visible", false) }).containsExactly(true, true, true)
        assertThat(sdkBroadcasts().map { it.extras?.getBinder("process") }.distinct()).hasSize(1).doesNotContainNull()
        deliverSdkBroadcasts()
        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isTrue()

        second.stop()
        deliverSdkBroadcasts()
        assertThat(WooPosPaymentActivityMonitor.isVisible.value).isFalse()
    }

    private fun sdkBroadcasts() = shadowOf(context).broadcastIntents.filter { it.action == ACTION }

    // Stands in for cross-process delivery to the manifest receiver in the main process.
    private fun deliverSdkBroadcasts() {
        shadowOf(Looper.getMainLooper()).idle()
        val pending = sdkBroadcasts().drop(deliveredBroadcasts)
        deliveredBroadcasts += pending.size
        pending.forEach { receiver.onReceive(context, it) }
    }

    private fun visibility(visible: Boolean, process: IBinder? = null) = Intent(ACTION).apply {
        putExtra("visible", visible)
        if (process != null) putExtras(Bundle().apply { putBinder("process", process) })
    }

    private companion object {
        const val ACTION = "com.woocommerce.android.POS_PAYMENT_ACTIVITY_VISIBILITY"
    }
}
