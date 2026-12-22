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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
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
                    WooPosModalHeaderRow(
                        header = header,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(WooPosSpacing.Small.value),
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

internal sealed interface WooPosFullScreenModalHeaderButtons {
    data object None : WooPosFullScreenModalHeaderButtons

    data class Slots(val leading: Button?, val trailing: Button?) : WooPosFullScreenModalHeaderButtons

    sealed interface Button {
        data class Back(val action: WooPosModalHeader.Action) : Button
        data class Close(val action: WooPosModalHeader.Action) : Button
    }

    companion object {
        fun of(header: WooPosModalHeader): WooPosFullScreenModalHeaderButtons = when (header) {
            is WooPosModalHeader.Title -> None
            is WooPosModalHeader.StepTitle -> Slots(leading = null, trailing = null)
            is WooPosModalHeader.Close -> Slots(
                leading = null,
                trailing = Button.Close(header.close),
            )
            is WooPosModalHeader.Back -> Slots(
                leading = Button.Back(header.back),
                trailing = null,
            )
            is WooPosModalHeader.BackAndClose -> Slots(
                leading = Button.Back(header.back),
                trailing = Button.Close(header.close),
            )
        }
    }
}

@Composable
internal fun WooPosModalHeaderButton(button: WooPosFullScreenModalHeaderButtons.Button) {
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

@Composable
internal fun WooPosModalHeaderRow(
    header: WooPosModalHeader,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val buttons = WooPosFullScreenModalHeaderButtons.of(header)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = WooPosIconSize.XLarge.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
    ) {
        if (buttons is WooPosFullScreenModalHeaderButtons.Slots) HeaderButtonSlot(buttons.leading)
        HeaderTitle(header, titleColor)
        if (buttons is WooPosFullScreenModalHeaderButtons.Slots) HeaderButtonSlot(buttons.trailing)
    }
}

@Composable
private fun RowScope.HeaderTitle(header: WooPosModalHeader, color: Color) {
    WooPosModalStepTransition(
        step = header.title,
        modifier = Modifier
            .weight(1f)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
        label = "modal_header_title",
    ) { title ->
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            WooPosText(
                text = AnnotatedString(title, paragraphStyle = headerTitleParagraphStyle(title, constraints.maxWidth)),
                style = WooPosTypography.BodyXLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )
        }
    }
}

@Composable
private fun headerTitleParagraphStyle(title: String, maxWidth: Int): ParagraphStyle {
    val style = WooPosTypography.BodyXLarge.style.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val longestWordWidth = remember(measurer, title, style) {
        measurer.measure(title, style).multiParagraph.minIntrinsicWidth
    }
    val hyphens = if (longestWordWidth > maxWidth) Hyphens.Auto else Hyphens.None
    return ParagraphStyle(lineBreak = LineBreak.Heading, hyphens = hyphens)
}

@Composable
private fun HeaderButtonSlot(button: WooPosFullScreenModalHeaderButtons.Button?) {
    WooPosModalStepTransition(
        step = button,
        modifier = Modifier.size(WooPosIconSize.XLarge.value),
        contentAlignment = Alignment.Center,
        stepKey = { it?.let { button -> button::class } },
        label = "modal_header_button",
    ) { slotButton ->
        slotButton?.let { WooPosModalHeaderButton(it) }
    }
}

@Composable
@WooPosPreview
fun WooPosFullScreenModalPreview() {
    WooPosTheme {
        WooPosFullScreenModal(
            isVisible = true,
            header = WooPosModalHeader.BackAndClose(
                back = WooPosModalHeader.Action(onClick = {}),
                close = WooPosModalHeader.Action(onClick = {}),
                title = "Set up barcode scanner",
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
            header = WooPosModalHeader.Close(WooPosModalHeader.Action(onClick = {}), title = "Barcode scanner"),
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
            header = WooPosModalHeader.Close(WooPosModalHeader.Action(onClick = {}), title = "Scanner set up!"),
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
