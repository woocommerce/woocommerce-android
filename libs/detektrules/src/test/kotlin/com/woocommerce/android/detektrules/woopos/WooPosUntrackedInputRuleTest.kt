package com.woocommerce.android.detektrules.woopos

import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.rules.KotlinCoreEnvironmentTest
import io.gitlab.arturbosch.detekt.test.compileAndLint
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

@KotlinCoreEnvironmentTest
class WooPosUntrackedInputRuleTest {
    private val rule = WooPosUntrackedInputRule(Config.empty)

    @Test
    fun `given separate windows and text fields, when used in POS, then suggest activity aware components`() {
        val findings = rule.compileAndLint(
            """
            package com.woocommerce.android.ui.woopos.sample

            import androidx.compose.ui.window.Dialog
            import androidx.compose.material3.DropdownMenu as Menu
            import androidx.compose.material3.ModalBottomSheet
            import androidx.compose.foundation.text.BasicTextField

            fun screen() {
                Dialog { Menu() }
                androidx.compose.material3.AlertDialog()
                ModalBottomSheet { BasicTextField() }
                androidx.compose.material3.OutlinedTextField()
            }
            """.trimIndent()
        )

        assertThat(findings).hasSize(6)
        val messages = findings.joinToString { it.message }
        assertThat(messages).contains(
            "Use WooPosDialog ",
            "WooPosDialogWrapper",
            "WooPosDropdownMenu",
            "WooPosBottomSheet",
            "WooPosInputField"
        )
    }

    @Test
    fun `given a wildcard import, when a POS component wraps a raw control, then only flag direct use`() {
        val findings = rule.compileAndLint(
            """
            package com.woocommerce.android.ui.woopos.sample
            import androidx.compose.ui.window.*

            @Suppress("WooPosUntrackedInputRule")
            fun WooPosDialog() { Dialog() }

            fun screen() {
                WooPosDialog()
                Style.Dialog()
                Popup()
            }
            """.trimIndent()
        )

        assertThat(findings).hasSize(1)
        assertThat(findings.single().message).contains("WooPosDropdownMenu")
    }

    @Test
    fun `given a Store screen or an unrelated import, when calling Dialog, then allow it`() {
        val store = """
            package com.woocommerce.android.ui.orders
            import androidx.compose.ui.window.Dialog
            fun screen() { Dialog() }
        """.trimIndent()
        val other = """
            package com.woocommerce.android.ui.woopos.sample
            import example.Style.Dialog
            fun screen() { Dialog() }
        """.trimIndent()

        assertThat(rule.compileAndLint(store)).isEmpty()
        assertThat(rule.compileAndLint(other)).isEmpty()
    }
}
