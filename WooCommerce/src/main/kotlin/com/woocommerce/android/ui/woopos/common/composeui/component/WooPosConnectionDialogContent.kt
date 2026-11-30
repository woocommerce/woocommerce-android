package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

@Composable
fun WooPosConnectionDialogContent(
    title: String,
    visual: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    supportingAction: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val fullScreen = LocalWooPosModalStyle.current is WooPosPhoneModalStyle.FullScreen
    WooPosConnectionStepLayout(
        modifier = modifier,
        actions = {
            actions()
            if (!fullScreen) supportingAction()
        },
    ) {
        if (fullScreen) {
            visual()
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
        }

        WooPosText(
            text = title,
            style = WooPosTypography.Heading,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = if (fullScreen) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (fullScreen) {
            Spacer(modifier = Modifier.height(WooPosSpacing.Medium.value))
        } else {
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
            visual()
            Spacer(modifier = Modifier.height(WooPosSpacing.Large.value))
        }
        content()
        if (fullScreen) supportingAction()
    }
}

@Composable
internal fun WooPosConnectionStepLayout(
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    if (LocalWooPosModalStyle.current is WooPosPhoneModalStyle.FullScreen) {
        Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                content()
            }
            actions()
        }
    } else {
        Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            actions()
        }
    }
}
