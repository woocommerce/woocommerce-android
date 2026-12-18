package com.woocommerce.android.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import com.woocommerce.android.AppPrefsWrapper
import com.woocommerce.android.R
import com.woocommerce.android.analytics.AnalyticsEvent
import com.woocommerce.android.analytics.AnalyticsTracker
import com.woocommerce.android.analytics.AnalyticsTrackerWrapper
import com.woocommerce.android.notifications.NotificationChannelType.NEW_ORDER
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NotificationChannelsHandlerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val appPrefsWrapper: AppPrefsWrapper = mock()
    private val analyticsTracker: AnalyticsTrackerWrapper = mock()
    private val sut = NotificationChannelsHandler(context, appPrefsWrapper, analyticsTracker)

    private val chaChingUri = context.getChaChingUri()
    private val baseChannelId = context.getString(R.string.notification_channel_order_id)
    private var channelSuffix: Int? = null

    init {
        whenever(appPrefsWrapper.getNotificationChannelTypeSuffix(NEW_ORDER)).thenAnswer { channelSuffix }
        doAnswer {
            channelSuffix = (channelSuffix ?: 0) + 1
            null
        }.whenever(appPrefsWrapper).incrementNotificationChannelTypeSuffix(NEW_ORDER)
    }

    @Test
    fun `when init creates new order channel, then set cha-ching sound with notification usage and sonification content type`() {
        sut.init()

        val channel = notificationManager.getNotificationChannel(orderChannelId())
        assertThat(channel.sound).isEqualTo(chaChingUri)
        assertThat(channel.audioAttributes.usage).isEqualTo(AudioAttributes.USAGE_NOTIFICATION)
        assertThat(channel.audioAttributes.contentType).isEqualTo(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    }

    @Test
    fun `given existing new order channel with default sound, when init runs, then track default status and channel properties`() {
        createOrderChannel(NotificationManager.IMPORTANCE_DEFAULT, chaChingUri)

        sut.init()

        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_SOUND,
            mapOf(
                AnalyticsTracker.KEY_SOUND_STATUS to "DEFAULT",
                AnalyticsTracker.KEY_CHANNEL_IMPORTANCE to AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_DEFAULT
            )
        )
    }

    @Test
    fun `given existing new order channel with default importance and null sound, when init runs, then track disabled status with default importance`() {
        createOrderChannel(NotificationManager.IMPORTANCE_DEFAULT, sound = null)

        sut.init()

        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_SOUND,
            mapOf(
                AnalyticsTracker.KEY_SOUND_STATUS to "DISABLED",
                AnalyticsTracker.KEY_CHANNEL_IMPORTANCE to AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_DEFAULT
            )
        )
    }

    @Test
    fun `given existing new order channel at each importance level, when init runs, then map channel importance accurately`() {
        // importance below DEFAULT means the channel makes no sound, so only DEFAULT and HIGH report DEFAULT status
        val expected = mapOf(
            NotificationManager.IMPORTANCE_NONE to Pair("DISABLED", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_OFF),
            NotificationManager.IMPORTANCE_MIN to Pair("DISABLED", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_SILENT),
            NotificationManager.IMPORTANCE_LOW to Pair("DISABLED", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_SILENT),
            NotificationManager.IMPORTANCE_DEFAULT to
                Pair("DEFAULT", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_DEFAULT),
            NotificationManager.IMPORTANCE_HIGH to Pair("DEFAULT", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_HIGH),
            NotificationManager.IMPORTANCE_UNSPECIFIED to
                Pair("DISABLED", AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_UNKNOWN)
        )

        expected.entries.forEachIndexed { index, (importance, statusAndImportance) ->
            channelSuffix = index + 1
            createOrderChannel(importance, chaChingUri)
            clearInvocations(analyticsTracker)

            sut.init()

            verify(analyticsTracker).track(
                AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_SOUND,
                mapOf(
                    AnalyticsTracker.KEY_SOUND_STATUS to statusAndImportance.first,
                    AnalyticsTracker.KEY_CHANNEL_IMPORTANCE to statusAndImportance.second
                )
            )
        }
    }

    @Test
    fun `given existing new order channel with modified sound, when init runs, then track sound modified status`() {
        createOrderChannel(NotificationManager.IMPORTANCE_DEFAULT, Uri.parse("content://custom/sound.mp3"))

        sut.init()

        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_SOUND,
            mapOf(
                AnalyticsTracker.KEY_SOUND_STATUS to "SOUND_MODIFIED",
                AnalyticsTracker.KEY_CHANNEL_IMPORTANCE to AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_DEFAULT
            )
        )
    }

    @Test
    fun `given legacy numeric resource sound uri, when init runs, then recreate channel and track updated channel properties`() {
        val legacyUri = Uri.parse("android.resource://${context.packageName}/12345")
        createOrderChannel(NotificationManager.IMPORTANCE_DEFAULT, legacyUri)

        sut.init()

        assertThat(notificationManager.getNotificationChannel(orderChannelId()).sound).isEqualTo(chaChingUri)
        verify(analyticsTracker).track(
            AnalyticsEvent.NEW_ORDER_PUSH_NOTIFICATION_SOUND,
            mapOf(
                AnalyticsTracker.KEY_SOUND_STATUS to "DEFAULT",
                AnalyticsTracker.KEY_CHANNEL_IMPORTANCE to AnalyticsTracker.VALUE_CHANNEL_IMPORTANCE_DEFAULT
            )
        )
    }

    @Test
    fun `when recreateNotificationChannel is called, then delete old channel, increment suffix, and create new channel with sonification attributes`() {
        createOrderChannel(NotificationManager.IMPORTANCE_DEFAULT, sound = null)

        sut.recreateNotificationChannel(NEW_ORDER)

        verify(appPrefsWrapper).incrementNotificationChannelTypeSuffix(NEW_ORDER)
        assertThat(notificationManager.getNotificationChannel(baseChannelId)).isNull()
        val channel = notificationManager.getNotificationChannel(orderChannelId())
        assertThat(channel.sound).isEqualTo(chaChingUri)
        assertThat(channel.audioAttributes.contentType).isEqualTo(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    }

    private fun orderChannelId() = channelSuffix?.let { "$baseChannelId-$it" } ?: baseChannelId

    private fun createOrderChannel(importance: Int, sound: Uri?) {
        notificationManager.createNotificationChannel(
            NotificationChannel(orderChannelId(), "Orders", importance).apply {
                setSound(
                    sound,
                    sound?.let { AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build() }
                )
            }
        )
    }
}
