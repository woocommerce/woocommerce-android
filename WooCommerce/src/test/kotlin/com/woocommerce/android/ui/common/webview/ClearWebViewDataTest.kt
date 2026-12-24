package com.woocommerce.android.ui.common.webview

import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebStorage
import com.woocommerce.android.viewmodel.BaseUnitTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class ClearWebViewDataTest : BaseUnitTest() {
    private val cookieManager: CookieManager = mock()
    private val webStorage: WebStorage = mock()

    private val sut = ClearWebViewData(
        cookieManager = { cookieManager },
        webStorage = { webStorage },
        dispatchers = coroutinesTestRule.testDispatchers
    )

    @Test
    fun `when clearing data, then it completes after the cookies are removed and flushed`() = testBlocking {
        val callback = argumentCaptor<ValueCallback<Boolean>>()

        val result = async { sut() }
        runCurrent()

        verify(webStorage).deleteAllData()
        verify(cookieManager).removeAllCookies(callback.capture())
        verify(cookieManager, never()).flush()
        assertThat(result.isCompleted).isFalse()

        callback.firstValue.onReceiveValue(true)
        advanceUntilIdle()

        verify(cookieManager).flush()
        assertThat(result.isCompleted).isTrue()
    }

    @Test
    fun `given cookies removal never reports back, when clearing data, then it still completes`() = testBlocking {
        val result = async { sut() }
        advanceUntilIdle()

        verify(cookieManager).removeAllCookies(any())
        verify(cookieManager).flush()
        assertThat(result.isCompleted).isTrue()
    }

    @Test
    fun `given the WebView is not available, when clearing data, then it does not throw`() = testBlocking {
        val sut = ClearWebViewData(
            cookieManager = { error("No WebView installed") },
            webStorage = { error("No WebView installed") },
            dispatchers = coroutinesTestRule.testDispatchers
        )

        assertThat(runCatching { sut() }.isSuccess).isTrue()
    }
}
