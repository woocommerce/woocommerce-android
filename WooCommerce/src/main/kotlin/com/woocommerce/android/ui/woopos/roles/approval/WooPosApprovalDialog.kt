package com.woocommerce.android.ui.woopos.roles.approval

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBottomSheet
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWindow
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeader
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeaderRow
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalHeight
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosModalSize
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.rememberRetained
import com.woocommerce.android.ui.woopos.common.pin.PIN_PAD_PHONE_KEY_SIZE
import com.woocommerce.android.ui.woopos.common.pin.PIN_PAD_TABLET_KEY_SIZE
import com.woocommerce.android.ui.woopos.common.pin.PIN_PHONE_COMPACT_BODY_HEIGHT
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINEntryFeedback
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPad
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPadLayout
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPadStyle
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPhoneLayout
import com.woocommerce.android.ui.woopos.common.pin.measureWooPosPINStatusHeight
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus

internal val LocalWooPosRequestApproval =
    staticCompositionLocalOf<(WooPosApprovalAction, () -> Unit) -> Unit> {
        error("POS approval requires a POS root")
    }

@Composable
internal fun WooPosApprovalDialog(
    state: WooPosApprovalState?,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
) {
    val onDismiss = {
        if (state?.canDismiss == true) onUIEvent(WooPosApprovalUIEvent.DismissRequested)
    }
    val phone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    if (phone && hasRoomForSheet()) {
        WooPosApprovalSheet(state, onUIEvent, onDismiss)
        return
    }
    if (state == null) return
    WooPosDialogWindow(onDismiss, dismissOnBackPress = state.canDismiss) {
        if (phone) {
            WooPosApprovalPhoneContent(state, onUIEvent, onDismiss)
        } else {
            WooPosApprovalTabletContent(state, onUIEvent, onDismiss)
        }
    }
}

@Composable
private fun hasRoomForSheet(): Boolean {
    val density = LocalDensity.current
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val safeHeight = LocalWindowInfo.current.containerSize.height -
        insets.getTop(density) - insets.getBottom(density)
    return with(density) { safeHeight.toDp() } >= SHEET_MIN_WINDOW_HEIGHT
}

@Composable
private fun WooPosApprovalSheet(
    state: WooPosApprovalState?,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val shownState = rememberRetained(state) ?: return
    WooPosBottomSheet(
        isVisible = state != null,
        canDismiss = shownState.canDismiss,
        onDismissRequest = onDismiss,
    ) { isClosing ->
        WooPosApprovalSheetContent(
            shownState,
            onUIEvent = { if (!isClosing()) onUIEvent(it) },
            onDismiss = { if (!isClosing()) onDismiss() },
        )
    }
}

@Composable
internal fun WooPosApprovalSheetContent(
    state: WooPosApprovalState,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = stringResource(state.action.title)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = WooPosSpacing.XLarge.value)) {
        val headerMinHeight = SHEET_HEADER_MIN_HEIGHT * LocalDensity.current.fontScale.coerceAtLeast(1f)
        when (maxHeight < headerMinHeight) {
            true -> ApprovalCompactContent(state, onUIEvent, onDismiss, title, SHEET_KEY_SIZE)
            false -> Column(Modifier.padding(horizontal = WooPosSpacing.XLarge.value)) {
                ApprovalHeader(onDismiss, state.canDismiss, title)
                Spacer(Modifier.height(WooPosSpacing.Large.value))
                ApprovalBody(
                    state,
                    onUIEvent,
                    keySize = SHEET_KEY_SIZE,
                    bodyTitle = null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ApprovalCompactContent(
    state: WooPosApprovalState,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    onDismiss: () -> Unit,
    title: String,
    keySize: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        ApprovalBody(
            state,
            onUIEvent,
            keySize = keySize,
            bodyTitle = title,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = WooPosIconSize.XLarge.value),
        )
        ApprovalHeader(onDismiss, state.canDismiss, headerTitle = null)
    }
}

@Composable
internal fun WooPosApprovalPhoneContent(
    state: WooPosApprovalState,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceBright,
    ) {
        val title = stringResource(state.action.title)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (maxHeight < PIN_PHONE_COMPACT_BODY_HEIGHT) {
                true -> ApprovalCompactContent(
                    state,
                    onUIEvent,
                    onDismiss,
                    title,
                    PIN_PAD_PHONE_KEY_SIZE,
                    Modifier.fillMaxSize(),
                )
                false -> WooPosPINPhoneLayout(header = { ApprovalHeader(onDismiss, state.canDismiss, title) }) {
                    ApprovalBody(
                        state,
                        onUIEvent,
                        keySize = PIN_PAD_PHONE_KEY_SIZE,
                        bodyTitle = null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun WooPosApprovalTabletContent(
    state: WooPosApprovalState?,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val isVisible = state != null
    val shownState = rememberRetained(state)
    WooPosDialogWrapper(
        size = WooPosModalSize.Small,
        height = WooPosModalHeight.Hug,
        isVisible = isVisible,
        dialogBackgroundContentDescription = stringResource(R.string.dismiss),
        header = WooPosModalHeader.None,
        onDismissRequest = { if (isVisible) onDismiss() },
    ) {
        if (shownState == null) return@WooPosDialogWrapper
        Column(verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value)) {
            ApprovalHeader(
                { if (isVisible) onDismiss() },
                isVisible && shownState.canDismiss,
                stringResource(shownState.action.title),
            )
            ApprovalBody(
                shownState,
                onUIEvent = { if (isVisible) onUIEvent(it) },
                keySize = PIN_PAD_TABLET_KEY_SIZE,
                bodyTitle = null,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ApprovalHeader(onDismiss: () -> Unit, enabled: Boolean, headerTitle: String?) {
    WooPosModalHeaderRow(
        WooPosModalHeader.Close(
            close = WooPosModalHeader.Action(onClick = onDismiss, enabled = enabled),
            title = headerTitle,
        ),
    )
}

@Composable
private fun ApprovalBody(
    state: WooPosApprovalState,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
    keySize: Dp,
    bodyTitle: String?,
    modifier: Modifier = Modifier,
) {
    val reason = when (val action = state.action) {
        is WooPosApprovalAction.IssueRefund -> stringResource(action.reason, action.orderNumber)
        else -> stringResource(action.reason)
    }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val titleStyle = WooPosTypography.Heading.style.copy(fontWeight = FontWeight.Bold)
    WooPosPINPadLayout(
        preferredKeySize = keySize,
        preferredSpacing = WooPosSpacing.Medium.value,
        modifier = modifier,
        messageHeight = { width, spacing ->
            val textConstraints = Constraints(maxWidth = with(density) { width.roundToPx() })
            val titleHeight = when (bodyTitle) {
                null -> 0.dp
                else -> with(density) {
                    measurer.measure(bodyTitle, titleStyle, constraints = textConstraints).size.height.toDp()
                } + spacing
            }
            val reasonHeight =
                measurer.measure(reason, WooPosTypography.BodyMedium.style, constraints = textConstraints)
                    .size.height
            titleHeight + with(density) { reasonHeight.toDp() } + spacing +
                measureWooPosPINStatusHeight(measurer, textConstraints.maxWidth, APPROVAL_STATUS_MIN_HEIGHT)
        },
        message = { spacing ->
            val statusHeight = measureWooPosPINStatusHeight(measurer, constraints.maxWidth, APPROVAL_STATUS_MIN_HEIGHT)
            ApprovalMessage(bodyTitle, reason, state, statusHeight, spacing, Modifier.heightIn(max = maxHeight))
        },
        keypad = { ApprovalKeypad(state, it, onUIEvent) },
    )
}

@Composable
private fun ApprovalMessage(
    bodyTitle: String?,
    reason: String,
    state: WooPosApprovalState,
    statusHeight: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            bodyTitle?.let {
                WooPosText(
                    text = it,
                    modifier = Modifier.semantics { heading() },
                    style = WooPosTypography.Heading,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
            WooPosText(
                text = reason,
                style = WooPosTypography.BodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        WooPosPINEntryFeedback(state.status, state.enteredDigits, statusHeight)
    }
}

@Composable
private fun ApprovalKeypad(
    state: WooPosApprovalState,
    keySize: Dp,
    onUIEvent: (WooPosApprovalUIEvent) -> Unit,
) {
    WooPosPINPad(
        enteredDigits = state.enteredDigits,
        enabled = state.status.canEnterPIN,
        onDigit = { onUIEvent(WooPosApprovalUIEvent.DigitTapped(it)) },
        onDelete = { onUIEvent(WooPosApprovalUIEvent.DeleteTapped) },
        keySize = keySize,
        style = if (state.status.showsBlockedPINPad) WooPosPINPadStyle.BLOCKED else WooPosPINPadStyle.STANDARD,
    )
}

@WooPosPreview
@Composable
private fun WooPosApprovalPreview() {
    WooPosTheme {
        WooPosApprovalTabletContent(
            WooPosApprovalState(WooPosApprovalAction.CreateCoupon, WooPosPINEntryStatus.Idle),
            onUIEvent = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
private fun WooPosApprovalWaitPreview() {
    WooPosTheme {
        WooPosApprovalPhoneContent(
            WooPosApprovalState(WooPosApprovalAction.IssueRefund("#1043"), WooPosPINEntryStatus.Wait(30)),
            onUIEvent = {},
            onDismiss = {},
        )
    }
}

@WooPosPreview
@Composable
private fun WooPosApprovalSheetPreview() {
    WooPosTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceBright) {
            WooPosApprovalSheetContent(
                WooPosApprovalState(WooPosApprovalAction.DisablePINProtection, WooPosPINEntryStatus.Idle, 2),
                onUIEvent = {},
                onDismiss = {},
            )
        }
    }
}

private val APPROVAL_STATUS_MIN_HEIGHT = 44.dp
private val SHEET_KEY_SIZE = 84.dp
private val SHEET_MIN_WINDOW_HEIGHT = 480.dp
private val SHEET_HEADER_MIN_HEIGHT = 420.dp
