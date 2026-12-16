package com.woocommerce.android.detektrules.woopos

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective

class WooPosUntrackedInputRule(config: Config) : WooPosBaseDetektRule(config) {
    override val issue = Issue(
        javaClass.simpleName,
        Severity.Defect,
        "Use POS components so dialog touches and software keyboard input restart the inactivity timer.",
        Debt.FIVE_MINS
    )

    private val imports = mutableMapOf<String, String>()

    override fun visitKtFile(file: KtFile) {
        imports.clear()
        super.visitKtFile(file)
    }

    override fun visitImportDirective(importDirective: KtImportDirective) {
        val path = importDirective.importedFqName?.asString() ?: return
        if (importDirective.isAllUnder) {
            replacements.keys.filter { it.substringBeforeLast('.') == path }.forEach {
                imports[it.substringAfterLast('.')] = it
            }
        } else if (path in replacements) {
            imports[importDirective.aliasName ?: path.substringAfterLast('.')] = path
        }
    }

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val name = expression.calleeExpression?.text ?: return
        if (name !in imports && name !in standardNames) return
        val parent = expression.parent as? KtDotQualifiedExpression
        val path = if (parent?.selectorExpression == expression) {
            "${parent.receiverExpression.text}.$name"
        } else {
            imports[name]
        }
        val replacement = replacements[path] ?: return
        val message = "Use $replacement to report input to the POS inactivity timer."
        report(CodeSmell(issue, Entity.from(expression), message))
    }

    private companion object {
        val replacements = buildMap {
            put("androidx.compose.ui.window.Dialog", "WooPosDialog")
            put("androidx.compose.ui.window.Popup", "WooPosDropdownMenu or WooPosDialog")
            put("androidx.compose.foundation.text.BasicTextField", "WooPosInputField or WooPosSearchInput")
            for (material in listOf("androidx.compose.material", "androidx.compose.material3")) {
                put("$material.AlertDialog", "WooPosDialogWrapper")
                put("$material.BasicAlertDialog", "WooPosDialogWrapper")
                put("$material.DatePickerDialog", "WooPosDialogWrapper")
                put("$material.DropdownMenu", "WooPosDropdownMenu")
                put("$material.ModalBottomSheet", "WooPosBottomSheet")
                put("$material.TextField", "WooPosInputField or WooPosSearchInput")
                put("$material.OutlinedTextField", "WooPosInputField or WooPosSearchInput")
            }
        }
        val standardNames = replacements.keys.map { it.substringAfterLast('.') }.toSet()
    }
}
