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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint

private const val ANIMATION_DURATION_MS = 300

@Composable
fun WooPosFullScreenModal(
    isVisible: Boolean,
    header: WooPosModalHeader,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    BackHandler(enabled = isVisible) { header.onSystemBack(onDismissRequest) }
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
                    FullScreenModalHeader(header)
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
    val leading: Button.Back?,
    val trailing: Button.Close?,
) {
    sealed interface Button {
        val action: WooPosModalHeader.Action

        data class Back(override val action: WooPosModalHeader.Action) : Button
        data class Close(override val action: WooPosModalHeader.Action) : Button
    }

    companion object {
        fun of(
            header: WooPosModalHeader.Shown
        ): WooPosFullScreenModalHeaderButtons = when (val buttons = header.buttons) {
            WooPosModalHeader.Buttons.None -> WooPosFullScreenModalHeaderButtons(leading = null, trailing = null)
            is WooPosModalHeader.Buttons.Close ->
                WooPosFullScreenModalHeaderButtons(leading = null, trailing = Button.Close(buttons.close))
            is WooPosModalHeader.Buttons.BackAndClose -> WooPosFullScreenModalHeaderButtons(
                leading = Button.Back(buttons.back),
                trailing = Button.Close(buttons.close),
            )
        }
    }
}

@Composable
private fun FullScreenModalHeader(header: WooPosModalHeader) {
    when (header) {
        WooPosModalHeader.None -> Spacer(modifier = Modifier.statusBarsPadding())
        is WooPosModalHeader.Shown -> WooPosModalHeaderRow(
            header = header,
            modifier = Modifier
                .statusBarsPadding()
                .padding(
                    start = when (WooPosFullScreenModalHeaderButtons.of(header).leading) {
                        null -> WooPosSpacing.XLarge.value
                        else -> WooPosSpacing.Small.value
                    },
                    end = WooPosSpacing.Small.value,
                    top = WooPosSpacing.Small.value,
                    bottom = WooPosSpacing.Small.value,
                ),
        )
    }
}

@Composable
internal fun WooPosModalHeaderRow(
    header: WooPosModalHeader.Shown,
    modifier: Modifier = Modifier,
) {
    when {
        header.reserveSpaceFor.isEmpty() -> HeaderRow(header, modifier)
        else -> Box(modifier) {
            Box(Modifier.alpha(0f).clearAndSetSemantics {}) {
                header.reserveSpaceFor.forEach { HeaderRow(it.asSizingHeader()) }
            }
            HeaderRow(header)
        }
    }
}

private fun WooPosModalHeader.Reserved.asSizingHeader(): WooPosModalHeader.Shown {
    val disabled = WooPosModalHeader.Action(onClick = {}, enabled = false)
    return when (buttons) {
        WooPosModalHeader.ReservedButtons.CLOSE -> WooPosModalHeader.Shown(
            title = title,
            buttons = WooPosModalHeader.Buttons.Close(disabled),
        )
        WooPosModalHeader.ReservedButtons.BACK_AND_CLOSE ->
            WooPosModalHeader.Shown(
                title = title,
                buttons = WooPosModalHeader.Buttons.BackAndClose(back = disabled, close = disabled),
            )
    }
}

@Composable
private fun HeaderRow(
    header: WooPosModalHeader.Shown,
    modifier: Modifier = Modifier,
) {
    val buttons = WooPosFullScreenModalHeaderButtons.of(header)
    val breakpoint = currentWooPosBreakpoint()
    val headerButton: @Composable (WooPosFullScreenModalHeaderButtons.Button) -> Unit = { button ->
        when (button) {
            is WooPosFullScreenModalHeaderButtons.Button.Back -> WooPosBackButton(
                contentDescription = stringResource(R.string.back),
                onClick = button.action.onClick,
                enabled = button.action.enabled,
            )
            is WooPosFullScreenModalHeaderButtons.Button.Close -> WooPosCloseButton(
                contentDescription = stringResource(R.string.close),
                onClick = button.action.onClick,
                enabled = button.action.enabled,
            )
        }
    }
    // Equal slots on both sides keep a tablet title centered whichever buttons show.
    val buttonSlot: @Composable RowScope.(WooPosFullScreenModalHeaderButtons.Button?) -> Unit = { button ->
        when (breakpoint) {
            WooPosBreakpoint.Phone -> button?.let { Box(Modifier.align(Alignment.Top)) { headerButton(it) } }
            WooPosBreakpoint.SmallTablet,
            WooPosBreakpoint.Tablet -> Box(
                Modifier.align(Alignment.Top).size(WooPosIconSize.XLarge.value),
                Alignment.Center,
            ) {
                button?.let { headerButton(it) }
            }
        }
    }
    val titleScroll = key(header.title) { rememberScrollState() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = WooPosIconSize.XLarge.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
    ) {
        buttonSlot(buttons.leading)
        when (header.title) {
            null -> Spacer(modifier = Modifier.weight(1f))
            else -> WooPosText(
                text = header.title,
                style = WooPosTypography.Heading,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = when (breakpoint) {
                    WooPosBreakpoint.Phone -> TextAlign.Start
                    WooPosBreakpoint.SmallTablet,
                    WooPosBreakpoint.Tablet -> TextAlign.Center
                },
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(titleScroll)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
        buttonSlot(buttons.trailing)
    }
}

@Composable
@WooPosPreview
fun WooPosFullScreenModalPreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            header = WooPosModalHeader.Shown(
                title = "Set up barcode scanner",
                buttons = WooPosModalHeader.Buttons.BackAndClose(
                    back = WooPosModalHeader.Action(onClick = {}),
                    close = WooPosModalHeader.Action(onClick = {})
                ),
            ),
            onDismissRequest = {},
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
fun WooPosFullScreenModalCloseOnlyPreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            header = WooPosModalHeader.Shown(
                title = "Barcode scanner",
                buttons = WooPosModalHeader.Buttons.Close(WooPosModalHeader.Action(onClick = {})),
            ),
            onDismissRequest = {},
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
            header = WooPosModalHeader.Shown(
                title = null,
                buttons = WooPosModalHeader.Buttons.Close(WooPosModalHeader.Action(onClick = {})),
            ),
            onDismissRequest = {},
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
