package com.woocommerce.android.detektrules.woopos

import io.gitlab.arturbosch.detekt.api.CodeSmell
import io.gitlab.arturbosch.detekt.api.Config
import io.gitlab.arturbosch.detekt.api.Debt
import io.gitlab.arturbosch.detekt.api.Entity
import io.gitlab.arturbosch.detekt.api.Issue
import io.gitlab.arturbosch.detekt.api.Severity
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.psiUtil.getParentOfType

class WooPosAuthenticatedWebViewRule(config: Config) : WooPosBaseDetektRule(config) {
    override val issue = Issue(
        javaClass.simpleName,
        Severity.Security,
        "Use WooPosSessionWebView so authenticated pages follow the current POS operator's access.",
        Debt.FIVE_MINS
    )

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val authenticator = expression.valueArguments.firstOrNull {
            it.getArgumentName()?.asName?.asString() == "authenticator"
        } ?: return
        val name = expression.calleeExpression?.text ?: return
        val qualified = expression.parent as? KtDotQualifiedExpression
        val isWebView = if (qualified?.selectorExpression == expression) {
            "${qualified.receiverExpression.text}.$name" == WEB_VIEW
        } else {
            expression.containingKtFile.importDirectives.any {
                it.importedFqName?.asString() == WEB_VIEW && it.importedName?.asString() == name
            }
        }
        if (!isWebView) return
        if (expression.getParentOfType<KtNamedFunction>(true)?.fqName?.asString() == SESSION_VIEW) return
        if (authenticator.getArgumentExpression()?.text != "null") {
            report(CodeSmell(issue, Entity.from(expression), issue.description))
        }
    }

    private companion object {
        const val WEB_VIEW = "com.woocommerce.android.ui.compose.component.web.WCWebView"
        const val SESSION_VIEW =
            "com.woocommerce.android.ui.woopos.common.composeui.component.authenticatedwebview.WooPosSessionWebView"
    }
}
