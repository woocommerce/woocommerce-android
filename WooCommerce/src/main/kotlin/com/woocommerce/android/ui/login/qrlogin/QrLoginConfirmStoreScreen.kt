package com.woocommerce.android.ui.login.qrlogin

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.LoginHelpTopBar
import com.woocommerce.android.ui.login.LoginNoticeScreen
import com.woocommerce.android.ui.login.LoginSecondaryButtonStyle
import com.woocommerce.android.ui.login.isolateLtr

/**
 * Shows the address of the store in the QR code and asks the user to accept it before the app
 * contacts that store. The address is never shortened, so the whole host is always readable.
 */
@Composable
fun QrLoginConfirmStoreScreen(
    siteAddress: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onHelpClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LoginNoticeScreen(
        title = stringResource(id = R.string.login_qr_confirm_store_title),
        body = stringResource(id = R.string.login_qr_confirm_store_body),
        primaryButtonText = stringResource(id = R.string.login_qr_confirm_store_approve),
        onPrimaryClick = onConfirm,
        modifier = modifier,
        supportingContent = { SiteAddressCard(siteAddress) },
        secondaryButtonText = stringResource(id = R.string.cancel),
        onSecondaryClick = onCancel,
        secondaryButtonStyle = LoginSecondaryButtonStyle.Text,
        onBack = onCancel,
        topBar = { LoginHelpTopBar(onHelpClicked = onHelpClicked) },
    )
}

@Composable
private fun SiteAddressCard(siteAddress: String) {
    Text(
        text = siteAddress.isolateLtr(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = dimensionResource(id = R.dimen.minor_10),
                color = MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.medium,
            )
            .padding(dimensionResource(id = R.dimen.major_100)),
    )
}

@LightDarkThemePreviews
@Composable
private fun QrLoginConfirmStoreScreenPreview() {
    LegacyWooThemeWithBackground {
        QrLoginConfirmStoreScreen(
            siteAddress = "store.example.com/shop",
            onConfirm = {},
            onCancel = {},
            onHelpClicked = {},
        )
    }
}
