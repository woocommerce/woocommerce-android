package com.woocommerce.android.detektrules.woopos

import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.rules.KotlinCoreEnvironmentTest
import io.gitlab.arturbosch.detekt.test.compileAndLint
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

@KotlinCoreEnvironmentTest
class WooPosAuthenticatedWebViewRuleTest {
    @Test
    fun `when POS calls an authenticated web view directly, then report plain and qualified calls`() {
        val findings = lint(
            """
            WCWebView(authenticator = auth)
            com.woocommerce.android.ui.compose.component.web.WCWebView(authenticator = auth)
            """
        )
        assertThat(findings).hasSize(2)
    }

    @Test
    fun `when POS uses the wrapper or a public page, then allow it`() {
        val findings = lint(
            """
            WooPosSessionWebView(authenticator = auth)
            WCWebView()
            WCWebView(authenticator = null)
            """
        )
        assertThat(findings).isEmpty()
    }

    @Test
    fun `when the session wrapper or store app authenticates a page, then allow it`() {
        val call = "WCWebView(authenticator = auth)"
        assertThat(lint(call, "woopos.common.composeui.component.authenticatedwebview", "WooPosSessionWebView"))
            .isEmpty()
        assertThat(lint(call, "orders")).isEmpty()
    }

    private fun lint(body: String, feature: String = "woopos.sample", function: String = "Screen") =
        WooPosAuthenticatedWebViewRule(Config.empty).compileAndLint(
            """
            package com.woocommerce.android.ui.$feature
            import com.woocommerce.android.ui.compose.component.web.WCWebView
            fun $function() {
                $body
            }
            """.trimIndent()
        )
}
