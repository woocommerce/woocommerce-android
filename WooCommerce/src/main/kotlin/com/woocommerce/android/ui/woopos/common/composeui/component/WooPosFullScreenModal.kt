package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography

private const val ANIMATION_DURATION_MS = 300

@Composable
fun WooPosFullScreenModal(
    isVisible: Boolean,
    title: String?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    onCloseClick: (() -> Unit)? = null,
    closeButtonEnabled: Boolean = true,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    BackHandler(enabled = isVisible) { (onBackClick ?: onDismissRequest)() }
    AnimatedVisibility(
        visible = isVisible,
        modifier = Modifier.fillMaxSize(),
        enter = EnterTransition.None,
        exit = ExitTransition.None,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {},
            )
            Surface(
                modifier = modifier
                    .fillMaxSize()
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = tween(ANIMATION_DURATION_MS),
                            initialOffsetY = { it },
                        ),
                        exit = slideOutVertically(
                            animationSpec = tween(ANIMATION_DURATION_MS),
                            targetOffsetY = { it },
                        ),
                    ),
                color = MaterialTheme.colorScheme.surfaceBright,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    FullScreenModalHeader(
                        title = title,
                        onBackClick = onBackClick,
                        onCloseClick = onCloseClick,
                        closeButtonEnabled = closeButtonEnabled,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(
                                start = WooPosSpacing.XLarge.value,
                                end = WooPosSpacing.XLarge.value,
                                bottom = WooPosSpacing.XLarge.value,
                            ),
                        propagateMinConstraints = true,
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

internal data class WooPosFullScreenModalHeaderButtons(
    val leading: Button?,
    val trailing: Button?,
) {
    sealed interface Button {
        data class Back(val onClick: () -> Unit) : Button
        data class Close(val onClick: () -> Unit) : Button
    }

    companion object {
        fun of(
            onBackClick: (() -> Unit)?,
            onCloseClick: (() -> Unit)?,
        ): WooPosFullScreenModalHeaderButtons {
            val back = onBackClick?.let { Button.Back(it) }
            val close = onCloseClick?.let { Button.Close(it) }
            return when (back != null) {
                true -> WooPosFullScreenModalHeaderButtons(leading = back, trailing = close)
                false -> WooPosFullScreenModalHeaderButtons(leading = close, trailing = null)
            }
        }
    }
}

@Composable
private fun FullScreenModalHeader(
    title: String?,
    onBackClick: (() -> Unit)?,
    onCloseClick: (() -> Unit)?,
    closeButtonEnabled: Boolean,
) {
    val buttons = WooPosFullScreenModalHeaderButtons.of(
        onBackClick = onBackClick,
        onCloseClick = onCloseClick,
    )
    val headerButton: @Composable (WooPosFullScreenModalHeaderButtons.Button) -> Unit = { button ->
        when (button) {
            is WooPosFullScreenModalHeaderButtons.Button.Back -> WooPosBackButton(
                contentDescription = stringResource(R.string.back),
                onClick = button.onClick,
            )
            is WooPosFullScreenModalHeaderButtons.Button.Close -> WooPosCloseButton(
                contentDescription = stringResource(R.string.close),
                onClick = button.onClick,
                enabled = closeButtonEnabled,
            )
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = WooPosIconSize.XLarge.value)
            .padding(
                start = if (buttons.leading != null) WooPosSpacing.Small.value else WooPosSpacing.XLarge.value,
                end = WooPosSpacing.Small.value,
                top = WooPosSpacing.Small.value,
                bottom = WooPosSpacing.Small.value,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
    ) {
        buttons.leading?.let { headerButton(it) }
        when (title) {
            null -> Spacer(modifier = Modifier.weight(1f))
            else -> WooPosText(
                text = title,
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
        }
        buttons.trailing?.let { headerButton(it) }
    }
}

@Composable
@WooPosPreview
fun WooPosFullScreenModalPreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            title = "Set up barcode scanner",
            onDismissRequest = {},
            onBackClick = {},
            onCloseClick = {},
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WooPosText(
                    text = "Content in the center, buttons at the bottom.",
                    style = WooPosTypography.BodyLarge,
                )
            }
        }
    }
}

@Composable
@WooPosPreview
fun WooPosFullScreenModalCloseBeforeTitlePreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            title = "Barcode scanner",
            onDismissRequest = {},
            onCloseClick = {},
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WooPosText(
                    text = "Content in the center, buttons at the bottom.",
                    style = WooPosTypography.BodyLarge,
                )
            }
        }
    }
}

@Composable
@WooPosPreview
fun WooPosFullScreenModalNoTitlePreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            title = null,
            onDismissRequest = {},
            onCloseClick = {},
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WooPosText(
                    text = "Content in the center, buttons at the bottom.",
                    style = WooPosTypography.BodyLarge,
                )
            }
        }
    }
}
