package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint

val LocalWooPosFloatingControlsHeight = compositionLocalOf { 0.dp }

@Composable
fun WooPosStatusScreenLayout(
    message: @Composable ColumnScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusScreenLayout(message = message, buttons = buttons, modifier = modifier)
}

@Composable
fun WooPosStatusScreenLayout(
    message: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusScreenLayout(message = message, buttons = null, modifier = modifier)
}

@Composable
private fun StatusScreenLayout(
    message: @Composable ColumnScope.() -> Unit,
    buttons: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier,
) {
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    val horizontalPadding = if (isPhone) WooPosSpacing.Large.value else WooPosSpacing.XLarge.value
    val floatingControlsHeight = LocalWooPosFloatingControlsHeight.current
    val bottomInsetModifier = if (floatingControlsHeight > 0.dp) {
        val keyboardHeight = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        Modifier.padding(bottom = (floatingControlsHeight - keyboardHeight).coerceAtLeast(0.dp))
    } else {
        Modifier.navigationBarsPadding()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(bottomInsetModifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(vertical = WooPosSpacing.Large.value),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                content = message,
            )
        }
        if (buttons != null) {
            val buttonsPaddingModifier = if (isPhone) {
                Modifier.wooPosPhoneBottomButtonPadding()
            } else {
                Modifier
                    .padding(horizontal = horizontalPadding)
                    .padding(bottom = WooPosSpacing.Large.value)
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(buttonsPaddingModifier),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.wooPosStatusButtonsWidth(paneWidth = maxWidth + horizontalPadding * 2),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
                    content = buttons,
                )
            }
        }
    }
}

@Composable
private fun Modifier.wooPosStatusButtonsWidth(paneWidth: Dp): Modifier = when (currentWooPosBreakpoint()) {
    WooPosBreakpoint.Phone -> fillMaxWidth()
    WooPosBreakpoint.SmallTablet,
    WooPosBreakpoint.Tablet -> {
        val buttonsWidth = paneWidth * TABLET_BUTTONS_PANE_WIDTH_FRACTION
        widthIn(max = buttonsWidth.coerceIn(TABLET_BUTTONS_MIN_WIDTH, TABLET_BUTTONS_MAX_WIDTH)).fillMaxWidth()
    }
}

private const val TABLET_BUTTONS_PANE_WIDTH_FRACTION = 0.55f
private val TABLET_BUTTONS_MIN_WIDTH: Dp = 400.dp
private val TABLET_BUTTONS_MAX_WIDTH: Dp = 720.dp

@WooPosPreview
@Composable
fun WooPosStatusScreenLayoutPreview() {
    WooPosTheme {
        WooPosStatusScreenLayout(
            message = {
                WooPosText(
                    text = stringResource(R.string.woopos_totals_main_error_label),
                    style = WooPosTypography.Heading,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            },
            buttons = {
                WooPosButton(text = stringResource(R.string.retry), onClick = {}, modifier = Modifier.fillMaxWidth())
                WooPosOutlinedButton(
                    text = stringResource(R.string.cancel),
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }
}
