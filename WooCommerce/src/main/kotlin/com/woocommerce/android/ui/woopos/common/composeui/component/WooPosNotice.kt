package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosElevation
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

/** The design system notice, like `POSNoticeView` on iOS: an icon, a title, an optional message and dismiss button. */
@Composable
fun WooPosNotice(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    message: String? = null,
    style: WooPosNoticeStyle = WooPosNoticeStyle.NEUTRAL,
    onDismiss: (() -> Unit)? = null,
    dismissContentDescription: String = stringResource(R.string.dismiss),
) {
    val colors = style.colors()
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isCompact = maxWidth < COMPACT_MAX_WIDTH
        WooPosCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(WooPosCornerRadius.Medium.value),
            backgroundColor = colors.background,
            contentColor = colors.foreground,
            elevation = WooPosElevation.Medium,
            shadowType = ShadowType.Soft,
        ) {
            val dismiss: (@Composable (Modifier) -> Unit)? = onDismiss?.let { onClick ->
                @Composable { buttonModifier: Modifier ->
                    DismissButton(onClick, dismissContentDescription, colors.dismissIcon, buttonModifier)
                }
            }
            if (isCompact) {
                CompactContent(title, message, icon, colors.foreground, dismiss)
            } else {
                RegularContent(title, message, icon, colors.foreground, dismiss)
            }
        }
    }
}

@Composable
private fun RegularContent(
    title: String,
    message: String?,
    icon: ImageVector,
    color: Color,
    dismiss: (@Composable (Modifier) -> Unit)?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
        modifier = Modifier
            .fillMaxWidth()
            .padding(WooPosSpacing.Medium.value),
    ) {
        Icon(
            imageVector = icon,
            tint = color,
            contentDescription = null,
            modifier = Modifier
                .size(WooPosIconSize.XLarge.value)
                .align(Alignment.CenterVertically)
        )
        NoticeText(
            title = title,
            message = message,
            color = color,
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
        )
        dismiss?.invoke(
            Modifier
                .align(Alignment.Top)
                .offset(y = -DISMISS_BUTTON_OFFSET)
        )
    }
}

// A narrow container, such as the cart on a portrait tablet, puts the text below the icon so it gets the full width.
@Composable
private fun CompactContent(
    title: String,
    message: String?,
    icon: ImageVector,
    color: Color,
    dismiss: (@Composable (Modifier) -> Unit)?,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        modifier = Modifier
            .fillMaxWidth()
            .padding(WooPosSpacing.Medium.value),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                tint = color,
                contentDescription = null,
                modifier = Modifier.size(WooPosIconSize.Medium.value),
            )
            Spacer(modifier = Modifier.weight(1f))
            dismiss?.invoke(Modifier.offset(x = DISMISS_BUTTON_OFFSET))
        }
        NoticeText(title = title, message = message, color = color)
    }
}

@Composable
private fun NoticeText(title: String, message: String?, color: Color, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        horizontalAlignment = Alignment.Start,
        modifier = modifier,
    ) {
        WooPosText(
            text = title,
            style = WooPosTypography.BodyLarge,
            color = color,
            fontWeight = FontWeight.Bold,
        )
        message?.let {
            WooPosText(
                text = it,
                style = WooPosTypography.BodySmall,
                color = color,
            )
        }
    }
}

@Composable
private fun DismissButton(onDismiss: () -> Unit, contentDescription: String, tint: Color, modifier: Modifier) {
    IconButton(onClick = onDismiss, modifier = modifier) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_close_24dp),
            contentDescription = contentDescription,
            modifier = Modifier.size(WooPosIconSize.Medium.value),
            tint = tint,
        )
    }
}

private val COMPACT_MAX_WIDTH = 360.dp
private val DISMISS_BUTTON_OFFSET = 12.dp

private data class WooPosNoticeColors(val background: Color, val foreground: Color, val dismissIcon: Color)

@Composable
private fun WooPosNoticeStyle.colors() = when (this) {
    WooPosNoticeStyle.NEUTRAL -> WooPosNoticeColors(
        background = MaterialTheme.colorScheme.surfaceContainerLow,
        foreground = MaterialTheme.colorScheme.onSurface,
        dismissIcon = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
    )
    WooPosNoticeStyle.ALERT_LOWEST -> WooPosNoticeColors(
        background = WooPosTheme.colors.alertLowest,
        foreground = WooPosTheme.colors.onAlertLowest,
        dismissIcon = WooPosTheme.colors.onAlertLowest,
    )
}

@WooPosPreview
@Composable
fun WooPosNoticePreview() {
    WooPosTheme {
        Column(
            modifier = Modifier.padding(WooPosSpacing.Medium.value),
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            WooPosNotice(
                title = "Heads up",
                message = "This is an informational notice.",
                icon = ImageVector.vectorResource(R.drawable.ic_woo_pos_info_banner),
                onDismiss = {},
            )
            WooPosNotice(
                title = "This cart was already resumed or deleted elsewhere.",
                icon = ImageVector.vectorResource(R.drawable.ic_woo_pos_warning_banner),
                style = WooPosNoticeStyle.ALERT_LOWEST,
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "Narrow, as in the cart on a portrait tablet", widthDp = 280)
@Composable
fun WooPosNoticeNarrowPreview() {
    WooPosTheme {
        WooPosNotice(
            title = "This cart may still show in Saved carts.",
            icon = ImageVector.vectorResource(R.drawable.ic_woo_pos_warning_banner),
            style = WooPosNoticeStyle.ALERT_LOWEST,
            onDismiss = {},
        )
    }
}
