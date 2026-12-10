package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
fun WooPosErrorScreen(
    modifier: Modifier = Modifier,
    icon: ImageVector = WooPosIcons.ErrorX,
    iconContentDescription: String? = stringResource(id = R.string.woopos_error_icon_content_description),
    message: String,
    reason: String,
    iconSize: Dp,
    primaryButton: WooPosErrorScreenButtonState? = null,
    secondaryButton: WooPosErrorScreenButtonState? = null
) {
    val messageContent: @Composable ColumnScope.() -> Unit = {
        Icon(
            modifier = Modifier.size(iconSize),
            imageVector = icon,
            contentDescription = iconContentDescription,
            tint = WooPosTheme.colors.unspecified,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))

        WooPosText(
            text = message,
            style = WooPosTypography.Heading,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

        WooPosText(
            text = reason,
            style = WooPosTypography.BodyLarge,
            textAlign = TextAlign.Center,
        )
    }
    if (primaryButton == null && secondaryButton == null) {
        WooPosStatusScreenLayout(message = messageContent, modifier = modifier)
    } else {
        WooPosStatusScreenLayout(
            message = messageContent,
            buttons = {
                primaryButton?.let {
                    WooPosButton(
                        text = it.text,
                        onClick = it.click,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                secondaryButton?.let {
                    WooPosOutlinedButton(
                        text = it.text,
                        onClick = it.click,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            modifier = modifier,
        )
    }
}

data class WooPosErrorScreenButtonState(
    val text: String,
    val click: () -> Unit
)

@Composable
@WooPosPreview
fun WooPosErrorStatePreview() {
    WooPosTheme {
        WooPosErrorScreen(
            message = stringResource(R.string.woopos_totals_main_error_label),
            reason = "Reason",
            iconSize = WooPosStatusIconSize.FullScreen.value,
            primaryButton = WooPosErrorScreenButtonState(
                text = stringResource(R.string.retry),
                click = { }
            ),
            secondaryButton = WooPosErrorScreenButtonState(
                text = stringResource(R.string.cancel),
                click = { }
            )
        )
    }
}

@Composable
@WooPosPreview
fun WooPosErrorStateSingleButtonPreview() {
    WooPosTheme {
        WooPosErrorScreen(
            message = "Very long title Very long title Very long title Very long title Very long title ",
            reason = "Very loooong reason Very loooong reason Very loooong reason Very loooong reason ",
            iconSize = WooPosComponentSize.Small.value,
            primaryButton = WooPosErrorScreenButtonState(
                text = stringResource(R.string.retry),
                click = { }
            ),
        )
    }
}
