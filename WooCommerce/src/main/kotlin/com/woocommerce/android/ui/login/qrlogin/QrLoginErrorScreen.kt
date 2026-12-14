package com.woocommerce.android.ui.login.qrlogin

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.annotatedStringRes
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.LoginErrorIllustration
import com.woocommerce.android.ui.login.LoginHelpTopBar
import com.woocommerce.android.ui.login.LoginNoticeScreen
import com.woocommerce.android.ui.login.LoginSecondaryButtonStyle

@Composable
fun QrLoginErrorScreen(
    content: QrLoginErrorContent,
    onPrimaryClicked: () -> Unit,
    onSecondaryClicked: () -> Unit,
    onHelpClicked: (() -> Unit)? = null,
) {
    LoginNoticeScreen(
        title = stringResource(id = content.title),
        body = bodyAnnotatedString(content),
        primaryButtonText = stringResource(id = content.primaryAction),
        onPrimaryClick = onPrimaryClicked,
        titleStyle = MaterialTheme.typography.headlineSmall,
        hero = { LoginErrorIllustration() },
        heroBottomSpacing = dimensionResource(id = R.dimen.major_150),
        secondaryButtonText = stringResource(id = content.secondaryAction),
        onSecondaryClick = onSecondaryClicked,
        secondaryButtonStyle = LoginSecondaryButtonStyle.Outlined,
        topBar = onHelpClicked?.let { { LoginHelpTopBar(onHelpClicked = it) } },
    )
}

@LightDarkThemePreviews
@Composable
private fun QrLoginErrorScreenPreview() {
    LegacyWooThemeWithBackground {
        QrLoginErrorScreen(
            content = QrLoginErrorContent(
                title = R.string.login_qr_scanner_error_token_title,
                body = R.string.login_qr_scanner_error_token_body,
                primaryAction = R.string.login_qr_endpoint_missing_retry,
            ),
            onPrimaryClicked = {},
            onSecondaryClicked = {},
        )
    }
}

/**
 * Resolves the body text for an error. Body strings are formatted via `%1$s` / `%2$s`
 * placeholders filled from [QrLoginErrorContent.bodyHighlightedArgs], then parsed as HTML so
 * `<b>…</b>` (and any other supported markup) is rendered as styled spans instead of literal
 * tags.
 */
@Composable
private fun bodyAnnotatedString(content: QrLoginErrorContent): AnnotatedString {
    val args = content.bodyHighlightedArgs.map { stringResource(id = it) }.toTypedArray()
    @Suppress("SpreadOperator")
    return annotatedStringRes(content.body, *args)
}
