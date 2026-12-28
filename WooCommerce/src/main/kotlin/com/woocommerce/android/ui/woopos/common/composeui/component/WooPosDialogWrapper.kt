package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosElevation
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked

internal val LocalWooPosModalStyle = staticCompositionLocalOf<WooPosPhoneModalStyle> { WooPosPhoneModalStyle.Dialog }

private const val PHONE_WIDTH_FRACTION = 0.95f
private const val PHONE_MAX_HEIGHT_FRACTION = 0.9f
internal const val WOO_POS_DIALOG_DURATION_MS = 300

// Root prompts must receive Back and keyboard input above other POS windows.
@Composable
internal fun WooPosDialogWindow(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            dismissOnBackPress = dismissOnBackPress,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        Box(Modifier.fillMaxSize().reportWooPosUserActivity()) { content() }
    }
}

@Composable
fun WooPosDialogWrapper(
    modifier: Modifier = Modifier,
    isVisible: Boolean,
    dialogBackgroundContentDescription: String,
    size: WooPosModalSize,
    height: WooPosModalHeight,
    phoneStyle: WooPosPhoneModalStyle = WooPosPhoneModalStyle.Dialog,
    header: WooPosModalHeader,
    onDismissRequest: () -> Unit,
    keepBehindLock: Boolean = false,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    val breakpoint = currentWooPosBreakpoint()
    val style = phoneStyle.resolveFor(breakpoint)
    val locked = LocalWooPosLocked.current
    val dismissOnLock = !keepBehindLock && style != WooPosPhoneModalStyle.BottomSheet
    LaunchedEffect(locked, isVisible, dismissOnLock) {
        if (locked && isVisible && dismissOnLock) onDismissRequest()
    }
    CompositionLocalProvider(LocalWooPosModalStyle provides style) {
        when (style) {
            WooPosPhoneModalStyle.Dialog -> WooPosCenterDialog(
                modifier = modifier,
                isVisible = isVisible,
                breakpoint = breakpoint,
                dialogBackgroundContentDescription = dialogBackgroundContentDescription,
                size = size,
                height = height,
                header = header,
                onDismissRequest = onDismissRequest,
                content = content,
            )

            WooPosPhoneModalStyle.BottomSheet -> WooPosBottomSheet(
                modifier = modifier,
                isVisible = isVisible,
                canDismiss = true,
                onDismissRequest = onDismissRequest,
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = WooPosSpacing.XLarge.value,
                        end = WooPosSpacing.XLarge.value,
                        bottom = WooPosSpacing.XLarge.value,
                    )
                ) {
                    CenterDialogHeader(header)

                    content()
                }
            }

            is WooPosPhoneModalStyle.FullScreen -> WooPosFullScreenModal(
                modifier = modifier,
                isVisible = isVisible,
                header = header,
                onDismissRequest = onDismissRequest,
                content = content,
            )
        }
    }
}

@Composable
private fun WooPosCenterDialog(
    modifier: Modifier,
    isVisible: Boolean,
    breakpoint: WooPosBreakpoint,
    dialogBackgroundContentDescription: String,
    size: WooPosModalSize,
    height: WooPosModalHeight,
    header: WooPosModalHeader,
    onDismissRequest: () -> Unit,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    val density = LocalDensity.current
    val cardSize = when (breakpoint) {
        WooPosBreakpoint.Phone -> {
            val containerHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
            Modifier
                .fillMaxWidth(PHONE_WIDTH_FRACTION)
                .heightIn(max = containerHeight * PHONE_MAX_HEIGHT_FRACTION)
        }

        WooPosBreakpoint.SmallTablet,
        WooPosBreakpoint.Tablet ->
            Modifier
                .padding(WooPosSpacing.Large.value)
                .widthIn(max = size.maxWidth(density.fontScale))
                .fillMaxWidth()
    }
    val minHeight = if (breakpoint != WooPosBreakpoint.Phone && height == WooPosModalHeight.Fixed) {
        Modifier.heightIn(min = WOO_POS_MODAL_FIXED_HEIGHT)
    } else {
        Modifier
    }

    BackHandler(enabled = isVisible) { header.onSystemBack(onDismissRequest) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        WooPosBackgroundOverlay(
            modifier = Modifier
                .semantics {
                    contentDescription = dialogBackgroundContentDescription
                },
            isVisible = isVisible,
            onClick = onDismissRequest
        )
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(WOO_POS_DIALOG_DURATION_MS)) + slideInVertically(
                initialOffsetY = { it / 8 },
                animationSpec = tween(WOO_POS_DIALOG_DURATION_MS)
            ),
            exit = fadeOut(animationSpec = tween(WOO_POS_DIALOG_DURATION_MS)) + slideOutVertically(
                targetOffsetY = { it / 8 },
                animationSpec = tween(WOO_POS_DIALOG_DURATION_MS)
            ),
        ) {
            val isFullyVisible =
                transition.currentState == EnterExitState.Visible &&
                    transition.targetState == EnterExitState.Visible

            WooPosCard(
                shape = RoundedCornerShape(WooPosCornerRadius.Large.value),
                backgroundColor = MaterialTheme.colorScheme.surfaceBright,
                elevation = if (isFullyVisible) WooPosElevation.Medium else WooPosElevation.None,
                modifier = modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .then(cardSize),
            ) {
                HeaderWithFillingBody(
                    modifier = minHeight.padding(WooPosSpacing.XLarge.value),
                    header = { CenterDialogHeader(header) },
                    body = {
                        when (height) {
                            WooPosModalHeight.Hug -> Column { content() }
                            WooPosModalHeight.Fixed -> Box(propagateMinConstraints = true) { content() }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HeaderWithFillingBody(
    modifier: Modifier,
    header: @Composable () -> Unit,
    body: @Composable () -> Unit,
) {
    Layout(
        contents = listOf({ Column { header() } }, body),
        modifier = modifier,
    ) { (headerMeasurables, bodyMeasurables), constraints ->
        val headerPlaceable = headerMeasurables.single().measure(constraints.copy(minHeight = 0))
        val bodyPlaceable = bodyMeasurables.single().measure(constraints.offset(vertical = -headerPlaceable.height))
        layout(
            width = maxOf(headerPlaceable.width, bodyPlaceable.width),
            height = headerPlaceable.height + bodyPlaceable.height,
        ) {
            headerPlaceable.placeRelative(0, 0)
            bodyPlaceable.placeRelative(0, headerPlaceable.height)
        }
    }
}

@Composable
private fun CenterDialogHeader(header: WooPosModalHeader) {
    when (header) {
        WooPosModalHeader.None,
        WooPosModalHeader.InContent -> Unit
        is WooPosModalHeader.Title,
        is WooPosModalHeader.Close,
        is WooPosModalHeader.Back,
        is WooPosModalHeader.BackAndClose -> {
            WooPosModalHeaderRow(header)

            Spacer(modifier = Modifier.size(WooPosSpacing.Large.value))
        }
    }
}
