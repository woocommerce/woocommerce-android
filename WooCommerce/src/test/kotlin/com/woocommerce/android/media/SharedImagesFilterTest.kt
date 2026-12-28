package com.woocommerce.android.media

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SharedImagesFilterTest : BaseUnitTest() {
    private var reportedType: String? = "image/jpeg"
    private val contentResolver: ContentResolver = mock {
        on { getType(any()) } doAnswer { reportedType }
    }
    private val ownProvider = ProviderInfo().apply { packageName = OWN_PACKAGE }
    private val packageManager: PackageManager = mock {
        on { resolveContentProvider(eq(OWN_AUTHORITY), any<Int>()) } doReturn ownProvider
    }
    private val context: Context = mock {
        on { packageName } doReturn OWN_PACKAGE
        on { packageManager } doReturn packageManager
        on { contentResolver } doReturn contentResolver
    }
    private val sut = SharedImagesFilter(context, coroutinesTestRule.testDispatchers)

    @Test
    fun `given an image from another app, when filtering, then it is kept`() = testBlocking {
        assertThat(sut(listOf(IMAGE))).containsExactly(IMAGE)
    }

    @Test
    fun `given a file that is not an image, when filtering, then it is dropped`() = testBlocking {
        reportedType = "application/pdf"

        assertThat(sut(listOf(IMAGE))).isEmpty()
    }

    @Test
    fun `given a file without a type, when filtering, then it is dropped`() = testBlocking {
        reportedType = null

        assertThat(sut(listOf(IMAGE))).isEmpty()
    }

    @Test
    fun `given addresses that are not content, when filtering, then they are dropped`() = testBlocking {
        val uris = listOf("file:///sdcard/image.jpg", "https://example.com/image.jpg", "content:image.jpg", "null", "")

        assertThat(sut(uris)).isEmpty()
    }

    @Test
    fun `given a file from our own provider, when filtering, then it is dropped`() = testBlocking {
        val uris = listOf("content://$OWN_AUTHORITY/image.jpg", "content://0@$OWN_AUTHORITY/image.jpg")

        assertThat(sut(uris)).isEmpty()
    }

    private companion object {
        const val OWN_PACKAGE = "com.woocommerce.android"
        const val OWN_AUTHORITY = "com.woocommerce.android.provider"
        const val IMAGE = "content://media/external/images/1"
    }
}
