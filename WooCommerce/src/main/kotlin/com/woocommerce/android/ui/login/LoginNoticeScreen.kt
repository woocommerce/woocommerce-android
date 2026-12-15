@file:Suppress("MatchingDeclarationName")

package com.woocommerce.android.ui.login

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.component.WCColoredButton
import com.woocommerce.android.ui.compose.component.WCOutlinedButton
import com.woocommerce.android.ui.compose.component.WCTextButton
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground

enum class LoginSecondaryButtonStyle { Text, Outlined }

@Composable
fun LoginNoticeScreen(
    title: String,
    body: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    hero: @Composable (() -> Unit)? = null,
    heroBottomSpacing: Dp = dimensionResource(R.dimen.major_200),
    supportingContent: @Composable (() -> Unit)? = null,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryButtonStyle: LoginSecondaryButtonStyle = LoginSecondaryButtonStyle.Text,
    onBack: (() -> Unit)? = null,
    topBar: @Composable (() -> Unit)? = null,
) {
    LoginNoticeScreen(
        title = title,
        body = AnnotatedString(body),
        primaryButtonText = primaryButtonText,
        onPrimaryClick = onPrimaryClick,
        modifier = modifier,
        titleStyle = titleStyle,
        hero = hero,
        heroBottomSpacing = heroBottomSpacing,
        supportingContent = supportingContent,
        secondaryButtonText = secondaryButtonText,
        onSecondaryClick = onSecondaryClick,
        secondaryButtonStyle = secondaryButtonStyle,
        onBack = onBack,
        topBar = topBar,
    )
}

@Composable
fun LoginNoticeScreen(
    title: String,
    body: AnnotatedString,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    hero: @Composable (() -> Unit)? = null,
    heroBottomSpacing: Dp = dimensionResource(R.dimen.major_200),
    supportingContent: @Composable (() -> Unit)? = null,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryButtonStyle: LoginSecondaryButtonStyle = LoginSecondaryButtonStyle.Text,
    onBack: (() -> Unit)? = null,
    topBar: @Composable (() -> Unit)? = null,
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { topBar?.invoke() },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = dimensionResource(R.dimen.major_150)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                hero?.let {
                    it()
                    Spacer(Modifier.height(heroBottomSpacing))
                }
                Text(
                    text = title,
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(dimensionResource(R.dimen.major_100)))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                supportingContent?.let {
                    Spacer(Modifier.height(dimensionResource(R.dimen.major_150)))
                    it()
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = dimensionResource(R.dimen.major_150),
                        bottom = dimensionResource(R.dimen.major_100),
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WCColoredButton(
                    onClick = onPrimaryClick,
                    text = primaryButtonText,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (secondaryButtonText != null && onSecondaryClick != null) {
                    when (secondaryButtonStyle) {
                        LoginSecondaryButtonStyle.Text -> {
                            Spacer(Modifier.height(dimensionResource(R.dimen.major_75)))
                            WCTextButton(
                                onClick = onSecondaryClick,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = secondaryButtonText)
                            }
                        }
                        LoginSecondaryButtonStyle.Outlined -> {
                            Spacer(Modifier.height(dimensionResource(R.dimen.major_150)))
                            WCOutlinedButton(
                                onClick = onSecondaryClick,
                                text = secondaryButtonText,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoginLoadingScreen(
    @StringRes message: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(horizontal = dimensionResource(R.dimen.major_150)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(dimensionResource(R.dimen.major_150)))
        Text(
            text = stringResource(id = message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun LoginErrorIllustration(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.img_woo_generic_error),
        contentDescription = null,
        modifier = modifier.size(120.dp),
    )
}

@Composable
internal fun LoginHelpTopBar(onHelpClicked: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        HelpButton(
            onClick = onHelpClicked,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

internal fun String.sanitizeDisplayIdentifier(): String = filterNot { ch ->
    ch.isISOControl() || ch in UNSAFE_DISPLAY_CHARS
}.trim()

internal fun String.isolateLtr(): String = "\u2066${sanitizeDisplayIdentifier()}\u2069"

private val UNSAFE_DISPLAY_CHARS = setOf(
    '\u061C',
    '\u200E',
    '\u200F',
    '\u202A',
    '\u202B',
    '\u202C',
    '\u202D',
    '\u202E',
    '\u2066',
    '\u2067',
    '\u2068',
    '\u2069',
    '\u2028',
    '\u2029',
)

@LightDarkThemePreviews
@Composable
private fun LoginLoadingScreenPreview() {
    LegacyWooThemeWithBackground {
        LoginLoadingScreen(message = R.string.login_qr_scanner_authenticating)
    }
}
