package com.woocommerce.android.ui.woopos.root

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.woocommerce.android.ui.main.MainActivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class WooPosEntryActivityIntentTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `given a task-clearing notification intent, when it is wrapped, then the entry cannot clear the POS task`() {
        // GIVEN
        val target = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(MainActivity.FIELD_OPENED_FROM_PUSH, true)

        // WHEN
        val entry = WooPosEntryActivity.wrap(context, target)

        // THEN
        assertThat(entry.component?.className).isEqualTo(WooPosEntryActivity::class.java.name)
        assertThat(entry.flags).isEqualTo(Intent.FLAG_ACTIVITY_NEW_TASK)
        assertThat(entry.getBooleanExtra(MainActivity.FIELD_OPENED_FROM_PUSH, false)).isTrue()
    }

    @Test
    fun `given a wrapped shortcut intent, when it is forwarded, then the original target, flags and data return`() {
        // GIVEN
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        val target = Intent(context, MainActivity::class.java)
            .setAction(SHORTCUT_ACTION)
            .setData(Uri.parse("https://woocommerce.com/mobile/payments"))
            .addFlags(flags)
            .putExtra(MainActivity.FIELD_WIDGET_NAME, "today-stats")

        // WHEN
        val forwarded = requireNotNull(WooPosEntryActivity.unwrap(context, WooPosEntryActivity.wrap(context, target)))

        // THEN
        assertThat(forwarded.component).isEqualTo(target.component)
        assertThat(forwarded.flags).isEqualTo(flags)
        assertThat(forwarded.action).isEqualTo(SHORTCUT_ACTION)
        assertThat(forwarded.data).isEqualTo(target.data)
        assertThat(forwarded.getStringExtra(MainActivity.FIELD_WIDGET_NAME)).isEqualTo("today-stats")
        assertThat(forwarded.extras?.keySet()).containsExactly(MainActivity.FIELD_WIDGET_NAME)
    }

    @Test
    fun `given an entry without a target, when it is read, then nothing is forwarded`() {
        // WHEN
        val forwarded = WooPosEntryActivity.unwrap(context, Intent(context, WooPosEntryActivity::class.java))

        // THEN
        assertThat(forwarded).isNull()
    }

    @Test
    fun `given an entry that targets another app screen, when it is read, then nothing is forwarded`() {
        // GIVEN
        val entry = WooPosEntryActivity.wrap(context, Intent(context, WooPosActivity::class.java))

        // WHEN
        val forwarded = WooPosEntryActivity.unwrap(context, entry)

        // THEN
        assertThat(forwarded).isNull()
    }

    @Test
    fun `given shared images, when approval is cancelled, then the original receiver is released once`() {
        listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE).forEach { action ->
            val owner = object : WooPosEntryRules.Owner {
                override val isProtected = true
                override val isPaymentInProgress = false
                override fun canRequestExit() = true
            }
            val pending = WooPosEntryRules.PendingEntry(owner)
            val images = ClipData.newRawUri("image", Uri.parse("content://images/1"))
            if (action == Intent.ACTION_SEND_MULTIPLE) images.addItem(ClipData.Item(Uri.parse("content://images/2")))
            val share = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            share.clipData = images
            assertThat(WooPosActivity.isImageShare(share)).isTrue()
            val results = mutableListOf<Boolean>()
            pending.request(share) { results += it }
            pending.confirm({ _, cancel, _ -> cancel() }) { error("Unexpected replay") }
            pending.dismiss()

            assertThat(results).containsExactly(false)
            assertThat(pending.target).isNull()
        }
    }

    private companion object {
        const val SHORTCUT_ACTION = "com.woocommerce.android.payments"
    }
}
