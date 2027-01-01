package com.woocommerce.android.ui.login.qrlogin

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.preview.LightDarkThemePreviews
import com.woocommerce.android.ui.compose.theme.LegacyWooThemeWithBackground
import com.woocommerce.android.ui.login.LoginHelpTopBar
import com.woocommerce.android.ui.login.LoginNoticeScreen
import com.woocommerce.android.ui.login.sessionreplace.SessionDetailsCard
import com.woocommerce.android.ui.login.sessionreplace.SessionReplaceAccountDetails

@Composable
fun QrLoginConfirmStoreScreen(
    storeAddress: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onHelpClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LoginNoticeScreen(
        title = stringResource(id = R.string.login_qr_confirm_store_title),
        body = stringResource(id = R.string.login_qr_confirm_store_body),
        primaryButtonText = stringResource(id = R.string.magic_link_confirm_account_approve),
        onPrimaryClick = onConfirm,
        modifier = modifier,
        supportingContent = { SessionDetailsCard(SessionReplaceAccountDetails(incomingTarget = storeAddress)) },
        secondaryButtonText = stringResource(id = R.string.cancel),
        onSecondaryClick = onCancel,
        onBack = onCancel,
        topBar = { LoginHelpTopBar(onHelpClicked = onHelpClicked) },
    )
}

@LightDarkThemePreviews
@Composable
private fun QrLoginConfirmStoreScreenPreview() {
    LegacyWooThemeWithBackground {
        QrLoginConfirmStoreScreen(
            storeAddress = "store.example.com/shop",
            onConfirm = {},
            onCancel = {},
            onHelpClicked = {},
        )
    }
}
