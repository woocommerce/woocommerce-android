package com.woocommerce.android.media

import android.app.NotificationManager
import android.content.Context
import com.woocommerce.android.ui.main.MainActivity
import com.woocommerce.android.ui.products.ProductTestUtils
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ProductImagesNotificationHandlerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val sut = ProductImagesNotificationHandler(context)

    @Test
    fun `given two stores with the same product ID, when their products are updated, then each notification opens its store`() {
        val product = ProductTestUtils.generateProduct(productId = 1L)

        sut.postUpdateSuccessNotification(ProductUploadTarget(1, product.remoteId), product, imagesCount = 1)
        sut.postUpdateSuccessNotification(ProductUploadTarget(2, product.remoteId), product, imagesCount = 1)

        val openedStores = shadowOf(notificationManager).allNotifications.map {
            shadowOf(it.contentIntent).savedIntent.getIntExtra(MainActivity.FIELD_LOCAL_SITE_ID, 0)
        }
        assertThat(openedStores).containsExactlyInAnyOrder(1, 2)
    }
}
