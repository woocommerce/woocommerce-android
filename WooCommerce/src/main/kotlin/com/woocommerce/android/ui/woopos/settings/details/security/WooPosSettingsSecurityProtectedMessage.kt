package com.woocommerce.android.ui.woopos.settings.details.security

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.roles.WooPosLocalRole

@Composable
fun WooPosSettingsSecurityProtectedMessage(role: WooPosLocalRole, modifier: Modifier = Modifier) {
    val (title, message) = when (role) {
        WooPosLocalRole.ADMIN ->
            R.string.woopos_security_admin_pin_saved_title to R.string.woopos_security_admin_pin_saved_message
        WooPosLocalRole.CASHIER ->
            R.string.woopos_security_cashier_pin_saved_title to R.string.woopos_security_cashier_pin_saved_message
    }
    SecurityMessage(
        title = title,
        message = message,
        modifier = modifier,
    ) {
        Image(
            painter = painterResource(R.drawable.woopos_check_circle),
            contentDescription = null,
            modifier = Modifier.size(WooPosStatusIconSize.FullScreen.value),
        )
    }
}

@Composable
fun WooPosSettingsSecurityAppPinningOfferMessage(modifier: Modifier = Modifier) {
    SecurityMessage(
        title = R.string.woopos_app_pinning_offer_title,
        message = R.string.woopos_app_pinning_offer_while_pinned_message,
        modifier = modifier,
    ) {
        Image(
            painter = painterResource(R.drawable.woopos_access_control),
            contentDescription = null,
        )
    }
}

@Composable
private fun SecurityMessage(
    @StringRes title: Int,
    @StringRes message: Int,
    modifier: Modifier,
    image: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
    ) {
        Box(modifier = Modifier.padding(bottom = WooPosSpacing.Medium.value)) {
            image()
        }
        WooPosText(
            text = stringResource(title),
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        WooPosText(
            text = stringResource(message),
            style = WooPosTypography.BodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = MESSAGE_MAX_WIDTH),
        )
    }
}

private val MESSAGE_MAX_WIDTH = 470.dp
