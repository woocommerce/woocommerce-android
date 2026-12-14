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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosElevation
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked

internal val LocalWooPosModalStyle = staticCompositionLocalOf<WooPosPhoneModalStyle> { WooPosPhoneModalStyle.Dialog }

private const val DEFAULT_WIDTH_FRACTION = 0.75f
private const val PHONE_WIDTH_FRACTION = 0.95f
private const val PHONE_MAX_HEIGHT_FRACTION = 0.9f
private const val ENTER_EXIT_DURATION_MS = 300

@Composable
fun WooPosDialogWrapper(
    modifier: Modifier = Modifier,
    isVisible: Boolean,
    dialogBackgroundContentDescription: String,
    widthFraction: Float = DEFAULT_WIDTH_FRACTION,
    phoneStyle: WooPosPhoneModalStyle = WooPosPhoneModalStyle.Dialog,
    onCloseClick: (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
    keepBehindLock: Boolean = false,
    closeButtonEnabled: Boolean = true,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    val breakpoint = currentWooPosBreakpoint()
    val header = modalHeader(phoneStyle, onCloseClick, closeButtonEnabled)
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
                widthFraction = widthFraction,
                header = header,
                onDismissRequest = onDismissRequest,
                content = content,
            )

            WooPosPhoneModalStyle.BottomSheet -> WooPosBottomSheet(
                modifier = modifier,
                isVisible = isVisible,
                onDismissRequest = onDismissRequest,
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = WooPosSpacing.XLarge.value,
                        end = WooPosSpacing.XLarge.value,
                        bottom = WooPosSpacing.XLarge.value,
                    )
                ) {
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
    widthFraction: Float,
    header: WooPosModalHeader,
    onDismissRequest: () -> Unit,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    val adaptiveWidthFraction = when (breakpoint) {
        WooPosBreakpoint.Phone -> PHONE_WIDTH_FRACTION
        WooPosBreakpoint.SmallTablet,
        WooPosBreakpoint.Tablet -> widthFraction
    }
    val phoneMaxHeight = if (breakpoint == WooPosBreakpoint.Phone) {
        val density = LocalDensity.current
        val containerHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
        containerHeight * PHONE_MAX_HEIGHT_FRACTION
    } else {
        null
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
            enter = fadeIn(animationSpec = tween(ENTER_EXIT_DURATION_MS)) + slideInVertically(
                initialOffsetY = { it / 8 },
                animationSpec = tween(ENTER_EXIT_DURATION_MS)
            ),
            exit = fadeOut(animationSpec = tween(ENTER_EXIT_DURATION_MS)) + slideOutVertically(
                targetOffsetY = { it / 8 },
                animationSpec = tween(ENTER_EXIT_DURATION_MS)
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
                    .fillMaxWidth(adaptiveWidthFraction)
                    .then(
                        if (phoneMaxHeight != null) {
                            Modifier.heightIn(max = phoneMaxHeight)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(WooPosSpacing.XLarge.value)
                ) {
                    when (header) {
                        WooPosModalHeader.None -> Unit
                        is WooPosModalHeader.Shown -> {
                            WooPosModalHeaderRow(header = header)
                            Spacer(modifier = Modifier.size(WooPosSpacing.Large.value))
                        }
                    }

                    content()
                }
            }
        }
    }
}

private fun modalHeader(
    phoneStyle: WooPosPhoneModalStyle,
    onCloseClick: (() -> Unit)?,
    closeButtonEnabled: Boolean,
): WooPosModalHeader {
    val fullScreen = phoneStyle as? WooPosPhoneModalStyle.FullScreen
    val close = onCloseClick?.let { WooPosModalHeader.Action(it, closeButtonEnabled) }
    val back = fullScreen?.onBackClick?.let { WooPosModalHeader.Action(it) }
    return when {
        fullScreen == null && close == null -> WooPosModalHeader.None
        else -> WooPosModalHeader.Shown(title = fullScreen?.title, close = close, back = back)
    }
}
