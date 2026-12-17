package com.woocommerce.android.ui.login.sessionreplace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceViewModel.UiState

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
        UiState.Confirming -> SessionReplaceWarningScreen(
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

@LightDarkThemePreviews
@Composable
private fun SessionReplaceWarningScreenPreview() {
    LegacyWooThemeWithBackground {
        SessionReplaceWarningScreen(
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
