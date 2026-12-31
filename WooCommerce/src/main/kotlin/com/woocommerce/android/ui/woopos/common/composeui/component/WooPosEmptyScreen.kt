package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIcons
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosStatusIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
fun WooPosEmptyScreen(
    modifier: Modifier = Modifier,
    title: String,
    message: String,
    contentDescription: String?,
    icon: ImageVector = WooPosIcons.NotFound,
    iconSize: DpSize = DpSize(WooPosStatusIconSize.Pane.value, WooPosStatusIconSize.Pane.value),
) {
    WooPosItemsEmptyListInternal(
        modifier = modifier,
        title = title,
        message = message,
        contentDescription = contentDescription,
        icon = icon,
        iconSize = iconSize,
    )
}

@Composable
fun WooPosEmptyScreen(
    modifier: Modifier = Modifier,
    title: String,
    message: String,
    contentDescription: String?,
    icon: ImageVector = WooPosIcons.NotFound,
    iconSize: DpSize = DpSize(WooPosStatusIconSize.Pane.value, WooPosStatusIconSize.Pane.value),
    actionLabel: String,
    onActionClicked: () -> Unit,
) {
    WooPosEmptyScreen(
        modifier = modifier,
        title = title,
        message = AnnotatedString(message),
        contentDescription = contentDescription,
        icon = icon,
        iconSize = iconSize,
        actionLabel = actionLabel,
        onActionClicked = onActionClicked,
    )
}

@Composable
fun WooPosEmptyScreen(
    modifier: Modifier = Modifier,
    title: String,
    message: AnnotatedString,
    contentDescription: String?,
    icon: ImageVector = WooPosIcons.NotFound,
    iconSize: DpSize = DpSize(WooPosStatusIconSize.Pane.value, WooPosStatusIconSize.Pane.value),
    actionLabel: String,
    onActionClicked: () -> Unit,
) {
    WooPosStatusScreenLayout(
        modifier = modifier,
        message = {
            EmptyScreenMessage(
                title = title,
                message = message,
                contentDescription = contentDescription,
                icon = icon,
                iconSize = iconSize,
            )
        },
        buttons = {
            WooPosButton(
                text = actionLabel,
                onClick = onActionClicked,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

@Composable
private fun WooPosItemsEmptyListInternal(
    modifier: Modifier,
    title: String,
    message: String,
    contentDescription: String?,
    icon: ImageVector,
    iconSize: DpSize,
) {
    Box(
        modifier = modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            EmptyScreenMessage(
                title = title,
                message = AnnotatedString(message),
                contentDescription = contentDescription,
                icon = icon,
                iconSize = iconSize,
            )

            Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))
        }
    }
}

@Composable
private fun EmptyScreenMessage(
    title: String,
    message: AnnotatedString,
    contentDescription: String?,
    icon: ImageVector,
    iconSize: DpSize,
) {
    Image(
        modifier = Modifier.size(width = iconSize.width, height = iconSize.height),
        imageVector = icon,
        contentDescription = contentDescription,
    )

    Spacer(modifier = Modifier.height(WooPosSpacing.XLarge.value))

    WooPosText(
        text = title,
        modifier = Modifier.semantics { heading() },
        style = WooPosTypography.Heading,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))

    WooPosText(
        text = message,
        style = WooPosTypography.BodyLarge,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center
    )
}

@WooPosPreview
@Composable
fun WooPosEmptyScreenPreview() {
    WooPosTheme {
        WooPosEmptyScreen(
            modifier = Modifier.fillMaxSize(),
            title = "Empty List",
            message = "This list is empty",
            contentDescription = ""
        )
    }
}
