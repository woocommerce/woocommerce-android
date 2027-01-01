package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.woocommerce.android.R

@Composable
internal fun wooPosDocumentationMessage(
    link: LinkAnnotation.Url,
    message: @Composable (String) -> String,
): AnnotatedString {
    val linkText = stringResource(R.string.woopos_scanning_setup_visit_documentation)
    val text = message(linkText)
    val style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    return buildAnnotatedString {
        append(text)
        val start = text.lastIndexOf(linkText)
        if (start >= 0) {
            val end = start + linkText.length
            addStyle(style, start, end)
            addLink(link, start, end)
        }
    }
}
