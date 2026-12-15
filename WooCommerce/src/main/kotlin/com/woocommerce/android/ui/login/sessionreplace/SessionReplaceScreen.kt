package com.woocommerce.android.ui.login.sessionreplace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.HelpButton
import com.woocommerce.android.ui.login.LoginErrorIllustration
import com.woocommerce.android.ui.login.LoginHelpTopBar
import com.woocommerce.android.ui.login.LoginLoadingScreen
import com.woocommerce.android.ui.login.LoginNoticeScreen
import com.woocommerce.android.ui.login.LoginSecondaryButtonStyle
import com.woocommerce.android.ui.login.isolateLtr
import com.woocommerce.android.ui.login.qrlogin.QrLoginPayload
import com.woocommerce.android.ui.login.sanitizeDisplayIdentifier
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceViewModel.UiState
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun QrLoginPayload.toIncomingTarget(): String? = when (this) {
    is QrLoginPayload.AppLogin.WpComEmail -> wpComEmail.sanitizeDisplayIdentifier().takeIf { it.isNotEmpty() }
    is QrLoginPayload.AppLogin.Credentials -> credentialsIncomingTarget(siteUrl = siteUrl, username = username)
    else -> null
}

internal fun credentialsIncomingTarget(siteUrl: String, username: String): String? {
    val trimmedUser = username.sanitizeDisplayIdentifier().takeIf { it.isNotEmpty() } ?: return null
    return siteUrl.toHttpUrlOrNull()?.host?.let { host -> "$trimmedUser ($host)" } ?: trimmedUser
}

@Composable
fun SessionReplaceScreen(
    viewModel: SessionReplaceViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SessionReplaceScreen(
        uiState = uiState,
        onConfirm = viewModel::onConfirm,
        onCancel = viewModel::onCancel,
        onHelpClicked = viewModel::onHelpClicked,
        modifier = modifier,
    )
}

@Composable
fun SessionReplaceScreen(
    uiState: UiState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onHelpClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        is UiState.Confirming -> SessionReplaceWarningScreen(
            accountDetails = uiState.accountDetails,
            onConfirm = onConfirm,
            onCancel = onCancel,
            modifier = modifier,
            onHelpClicked = onHelpClicked,
        )
        UiState.SigningOut -> Box(modifier = modifier.fillMaxSize()) {
            BackHandler {}
            LoginLoadingScreen(message = R.string.login_qr_scanner_signing_out)
            HelpButton(
                onClick = onHelpClicked,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        UiState.LogoutFailed -> SessionReplaceLogoutErrorScreen(
            onRetry = onConfirm,
            onCancel = onCancel,
            modifier = modifier,
            onHelpClicked = onHelpClicked,
        )
    }
}

@Composable
fun SessionReplaceWarningScreen(
    accountDetails: SessionReplaceAccountDetails,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onHelpClicked: (() -> Unit)? = null,
) {
    LoginNoticeScreen(
        title = stringResource(id = R.string.login_qr_session_replace_title),
        body = stringResource(id = R.string.login_qr_session_replace_body),
        primaryButtonText = stringResource(id = R.string.login_qr_session_replace_continue),
        onPrimaryClick = onConfirm,
        modifier = modifier,
        hero = { WarningIconBadge() },
        supportingContent = if (accountDetails.hasAnyDetails) {
            { SessionDetailsCard(accountDetails) }
        } else {
            null
        },
        secondaryButtonText = stringResource(id = R.string.login_qr_session_replace_cancel),
        onSecondaryClick = onCancel,
        secondaryButtonStyle = LoginSecondaryButtonStyle.Text,
        onBack = onCancel,
        topBar = onHelpClicked?.let { { LoginHelpTopBar(onHelpClicked = it) } },
    )
}

@Composable
fun SessionReplaceLogoutErrorScreen(
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onHelpClicked: (() -> Unit)? = null,
) {
    LoginNoticeScreen(
        title = stringResource(id = R.string.login_qr_scanner_error_network_title),
        body = stringResource(id = R.string.login_qr_scanner_error_network_body),
        primaryButtonText = stringResource(id = R.string.login_qr_error_primary_retry),
        onPrimaryClick = onRetry,
        modifier = modifier,
        titleStyle = MaterialTheme.typography.headlineSmall,
        hero = { LoginErrorIllustration() },
        heroBottomSpacing = dimensionResource(R.dimen.major_150),
        secondaryButtonText = stringResource(id = R.string.cancel),
        onSecondaryClick = onCancel,
        secondaryButtonStyle = LoginSecondaryButtonStyle.Text,
        onBack = onCancel,
        topBar = onHelpClicked?.let { { LoginHelpTopBar(onHelpClicked = it) } },
    )
}

@Composable
private fun WarningIconBadge() {
    Box(
        modifier = Modifier
            .size(dimensionResource(id = R.dimen.image_major_72))
            .clip(CircleShape)
            .background(colorResource(id = R.color.color_alert).copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_warning_filled_24dp),
            contentDescription = null,
            tint = colorResource(id = R.color.color_alert),
            modifier = Modifier.size(dimensionResource(id = R.dimen.image_minor_100))
        )
    }
}

@Composable
private fun SessionDetailsCard(details: SessionReplaceAccountDetails) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = dimensionResource(id = R.dimen.minor_10),
                color = MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.medium,
            )
            .padding(dimensionResource(id = R.dimen.major_100))
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.major_75)),
    ) {
        val currentSession = details.currentSession
        val incomingTarget = details.incomingTarget
        if (!currentSession.isNullOrBlank()) {
            DetailLabel(text = stringResource(id = R.string.login_session_replace_current_session))
            DetailValue(text = currentSession.isolateLtr())
        }
        if (!currentSession.isNullOrBlank() && !incomingTarget.isNullOrBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        }
        if (!incomingTarget.isNullOrBlank()) {
            DetailLabel(text = stringResource(id = R.string.login_session_replace_new_sign_in))
            DetailValue(text = incomingTarget.isolateLtr())
        }
    }
}

@Composable
private fun DetailLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DetailValue(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Start,
    )
}

@LightDarkThemePreviews
@Composable
private fun SessionReplaceWarningScreenPreview() {
    LegacyWooThemeWithBackground {
        SessionReplaceWarningScreen(
            accountDetails = SessionReplaceAccountDetails(
                currentSession = "@store-owner",
                incomingTarget = "shop-manager (example.com)",
            ),
            onConfirm = {},
            onCancel = {},
        )
    }
}

@LightDarkThemePreviews
@Composable
private fun SessionReplaceWarningScreenCurrentOnlyPreview() {
    LegacyWooThemeWithBackground {
        SessionReplaceWarningScreen(
            accountDetails = SessionReplaceAccountDetails(currentSession = "example.com"),
            onConfirm = {},
            onCancel = {},
        )
    }
}

@LightDarkThemePreviews
@Composable
private fun SessionReplaceLogoutErrorScreenPreview() {
    LegacyWooThemeWithBackground {
        SessionReplaceLogoutErrorScreen(onRetry = {}, onCancel = {})
    }
}
