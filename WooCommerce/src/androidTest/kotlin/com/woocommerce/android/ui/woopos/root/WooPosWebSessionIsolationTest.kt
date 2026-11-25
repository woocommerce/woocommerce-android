package com.woocommerce.android.ui.woopos.root

import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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
        var oldProfiles = emptyList<String>()
        val seeded = CountDownLatch(1)
        val pageFinished = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            oldProfiles = ProfileStore.getInstance().allProfileNames.filter { it.startsWith("woopos-") }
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
        compose.runOnIdle {
            assertThat(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)).isTrue()
            assertThat(ProfileStore.getInstance().allProfileNames.intersect(oldProfiles.toSet())).isEmpty()
        }
        lateinit var firstProfile: String
        compose.runOnIdle {
            val web = requireNotNull(findWebView(root))
            val profile = WebViewCompat.getProfile(web)
            firstProfile = profile.name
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
