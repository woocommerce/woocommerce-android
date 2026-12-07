package com.woocommerce.android.ui.woopos.root

import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WooPosIsolatedWebView
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wordpress.android.fluxc.network.UserAgent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class WooPosWebSessionIsolationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun protectedWebContentUsesFreshCookiesAndPreservesTheOrdinaryAppWebSession() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val userAgent = UserAgent(context, "ContainmentTest")
        val visible = mutableStateOf(true)
        lateinit var root: View
        var existingProfiles = emptyList<String>()
        val seeded = CountDownLatch(1)
        val pageFinished = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            existingProfiles = ProfileStore.getInstance().allProfileNames
            CookieManager.getInstance().setCookie(URL, "$COOKIE=ordinary-session; Path=/; Secure") {
                seeded.countDown()
            }
        }
        assertThat(seeded.await(5, TimeUnit.SECONDS)).isTrue()
        compose.setContent {
            root = LocalView.current.rootView
            WooPosTheme {
                if (visible.value) {
                    WooPosIsolatedWebView(URL, userAgent, onUrlLoaded = { url ->
                        if (url == COMPLETION_URL) pageFinished.countDown()
                    })
                }
            }
        }
        lateinit var firstProfile: String
        compose.runOnIdle {
            val web = requireNotNull(findWebView(root))
            val profile = WebViewCompat.getProfile(web)
            firstProfile = profile.name
            assertThat(existingProfiles).doesNotContain(firstProfile)
            assertThat(profile.cookieManager.getCookie(URL)).isNull()
            web.loadDataWithBaseURL(COMPLETION_URL, "<html>Done</html>", "text/html", "UTF-8", null)
        }
        assertThat(pageFinished.await(5, TimeUnit.SECONDS)).isTrue()
        compose.runOnIdle {
            val profile = WebViewCompat.getProfile(requireNotNull(findWebView(root)))
            profile.cookieManager.setCookie(URL, "$COOKIE=pos-session; Path=/; Secure")
            visible.value = false
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertThat(CookieManager.getInstance().getCookie(URL)).contains("ordinary-session")
            visible.value = true
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val profile = WebViewCompat.getProfile(requireNotNull(findWebView(root)))
            assertThat(profile.name).isNotEqualTo(firstProfile)
            assertThat(profile.cookieManager.getCookie(URL)).isNull()
            CookieManager.getInstance().setCookie(URL, "$COOKIE=; Max-Age=0; Path=/; Secure")
        }
    }

    @Test
    fun rendererExitReleasesTheIsolatedViewAndShowsAnError() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val userAgent = UserAgent(context, "ContainmentTest")
        lateinit var root: View
        compose.setContent {
            root = LocalView.current.rootView
            WooPosTheme {
                WooPosIsolatedWebView(URL, userAgent)
            }
        }

        compose.runOnIdle {
            val web = requireNotNull(findWebView(root))

            @Suppress("DEPRECATION")
            val detail = object : RenderProcessGoneDetail() {
                override fun didCrash() = true
                override fun rendererPriorityAtExit() = WebView.RENDERER_PRIORITY_IMPORTANT
            }
            val handled = web.webViewClient.onRenderProcessGone(web, detail)
            assertThat(handled).isTrue()
        }

        compose.onNodeWithText(context.getString(R.string.error_cant_open_url)).assertIsDisplayed()
        compose.runOnIdle { assertThat(findWebView(root)).isNull() }
    }

    @Test
    fun systemBackReturnsToThePreviousPageWithinTheIsolatedProfile() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val userAgent = UserAgent(context, "ContainmentTest")
        val firstUrl = "${URL}first"
        val secondUrl = "${URL}second"
        val firstPage = CountDownLatch(1)
        val secondPage = CountDownLatch(1)
        val returned = CountDownLatch(1)
        val visitedSecond = AtomicBoolean()
        lateinit var root: View
        compose.setContent {
            root = LocalView.current.rootView
            WooPosTheme {
                WooPosIsolatedWebView(URL, userAgent, onUrlLoaded = { loaded ->
                    when (loaded) {
                        firstUrl -> if (visitedSecond.get()) returned.countDown() else firstPage.countDown()
                        secondUrl -> {
                            visitedSecond.set(true)
                            secondPage.countDown()
                        }
                        else -> Unit
                    }
                })
            }
        }

        compose.runOnIdle {
            requireNotNull(findWebView(root)).loadDataWithBaseURL(firstUrl, "First", "text/html", "UTF-8", firstUrl)
        }
        assertThat(firstPage.await(5, TimeUnit.SECONDS)).isTrue()
        compose.runOnIdle {
            requireNotNull(findWebView(root)).loadDataWithBaseURL(secondUrl, "Second", "text/html", "UTF-8", secondUrl)
        }
        assertThat(secondPage.await(5, TimeUnit.SECONDS)).isTrue()

        Espresso.pressBack()

        assertThat(returned.await(5, TimeUnit.SECONDS)).isTrue()
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private companion object {
        const val COMPLETION_URL = "https://pos-web-session.example.invalid/completion"
        const val URL = "https://pos-web-session.example.invalid/"
        const val COOKIE = "wordpress_logged_in_containment_fixture"
    }
}
