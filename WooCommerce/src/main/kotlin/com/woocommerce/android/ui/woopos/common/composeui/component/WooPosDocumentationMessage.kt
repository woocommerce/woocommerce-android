package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import com.woocommerce.android.R

@Composable
internal fun wooPosDocumentationMessage(message: String, link: LinkAnnotation.Url): AnnotatedString {
    val visitDocumentation = stringResource(R.string.woopos_scanning_setup_visit_documentation)
    val linkStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    return buildAnnotatedString {
        append(message)
        append(" ")
        withStyle(linkStyle) {
            withLink(link) {
                append(visitDocumentation)
            }
        }
        append(".")
    }
}
