@file:Suppress("MatchingDeclarationName")

package com.woocommerce.android.ui.login

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.woocommerce.android.extensions.WindowSizeClass
import com.woocommerce.android.extensions.windowHeightSizeClass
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
    // Phones in landscape are too short to show the supporting content above stacked buttons
    val useSideBySideLayout = supportingContent != null &&
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        LocalContext.current.windowHeightSizeClass == WindowSizeClass.Compact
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
            if (useSideBySideLayout) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.major_100)),
                ) {
                    val halfModifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                    ScrollableColumn(halfModifier) {
                        NoticeText(
                            title = title,
                            body = body,
                            titleStyle = MaterialTheme.typography.headlineSmall,
                            hero = hero,
                            heroBottomSpacing = dimensionResource(R.dimen.minor_100),
                            titleBottomSpacing = dimensionResource(R.dimen.minor_100),
                        )
                    }
                    ScrollableColumn(halfModifier) { supportingContent() }
                }
            } else {
                ScrollableColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    NoticeText(
                        title = title,
                        body = body,
                        titleStyle = titleStyle,
                        hero = hero,
                        heroBottomSpacing = heroBottomSpacing,
                        titleBottomSpacing = dimensionResource(R.dimen.major_100),
                    )
                    supportingContent?.let {
                        Spacer(Modifier.height(dimensionResource(R.dimen.major_150)))
                        it()
                    }
                }
            }
            NoticeButtons(
                primaryButtonText = primaryButtonText,
                onPrimaryClick = onPrimaryClick,
                secondaryButtonText = secondaryButtonText,
                onSecondaryClick = onSecondaryClick,
                secondaryButtonStyle = secondaryButtonStyle,
                useSideBySideLayout = useSideBySideLayout,
            )
        }
    }
}

@Composable
private fun ScrollableColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun NoticeText(
    title: String,
    body: AnnotatedString,
    titleStyle: TextStyle,
    hero: @Composable (() -> Unit)?,
    heroBottomSpacing: Dp,
    titleBottomSpacing: Dp,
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
    Spacer(Modifier.height(titleBottomSpacing))
    Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun NoticeButtons(
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    secondaryButtonText: String?,
    onSecondaryClick: (() -> Unit)?,
    secondaryButtonStyle: LoginSecondaryButtonStyle,
    useSideBySideLayout: Boolean,
) {
    @Composable
    fun Buttons(modifier: Modifier) {
        WCColoredButton(
            onClick = onPrimaryClick,
            text = primaryButtonText,
            modifier = modifier,
        )
        if (secondaryButtonText != null && onSecondaryClick != null) {
            when (secondaryButtonStyle) {
                LoginSecondaryButtonStyle.Text -> {
                    Spacer(Modifier.size(dimensionResource(R.dimen.major_75)))
                    WCTextButton(
                        onClick = onSecondaryClick,
                        modifier = modifier,
                    ) {
                        Text(text = secondaryButtonText)
                    }
                }
                LoginSecondaryButtonStyle.Outlined -> {
                    Spacer(Modifier.size(dimensionResource(R.dimen.major_150)))
                    WCOutlinedButton(
                        onClick = onSecondaryClick,
                        text = secondaryButtonText,
                        modifier = modifier,
                    )
                }
            }
        }
    }

    if (useSideBySideLayout) {
        Row(
            modifier = Modifier
                .padding(vertical = dimensionResource(R.dimen.minor_100))
                .height(IntrinsicSize.Min),
        ) {
            Buttons(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = dimensionResource(R.dimen.major_150),
                    bottom = dimensionResource(R.dimen.major_100),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Buttons(Modifier.fillMaxWidth())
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

@LightDarkThemePreviews
@Composable
private fun LoginLoadingScreenPreview() {
    LegacyWooThemeWithBackground {
        LoginLoadingScreen(message = R.string.login_qr_scanner_authenticating)
    }
}
