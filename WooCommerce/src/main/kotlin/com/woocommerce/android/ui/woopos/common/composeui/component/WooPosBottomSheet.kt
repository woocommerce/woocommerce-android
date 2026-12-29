package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WooPosBottomSheet(
    isVisible: Boolean,
    canDismiss: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.(isClosing: () -> Boolean) -> Unit,
) {
    val locked = LocalWooPosLocked.current
    LaunchedEffect(locked, isVisible) { if (locked && isVisible) onDismissRequest() }
    val currentIsVisible by rememberUpdatedState(isVisible)
    val currentCanDismiss by rememberUpdatedState(canDismiss)
    val isDismissAllowed = { currentCanDismiss || !currentIsVisible }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { it != SheetValue.Hidden || isDismissAllowed() },
    )
    val isClosing = { !currentIsVisible || sheetState.targetValue == SheetValue.Hidden }
    var isSheetShown by remember { mutableStateOf(isVisible) }
    LaunchedEffect(isVisible) {
        if (isVisible) {
            if (isSheetShown) sheetState.show() else isSheetShown = true
        } else if (isSheetShown) {
            sheetState.hide()
            isSheetShown = false
        }
    }
    LaunchedEffect(canDismiss) {
        if (isSheetShown && !isDismissAllowed()) sheetState.show()
    }

    if (isSheetShown && !locked) {
        ModalBottomSheet(
            onDismissRequest = {
                if (isDismissAllowed()) {
                    isSheetShown = false
                    onDismissRequest()
                }
            },
            modifier = modifier,
            sheetState = sheetState,
            // A touch during the hide animation would cancel it and leave the sheet open.
            sheetGesturesEnabled = isVisible,
            shape = RoundedCornerShape(
                topStart = WooPosCornerRadius.Large.value,
                topEnd = WooPosCornerRadius.Large.value,
            ),
            containerColor = MaterialTheme.colorScheme.surfaceBright,
            dragHandle = { BottomSheetDefaults.DragHandle(modifier = Modifier.reportWooPosUserActivity()) },
        ) {
            AnimatedVisibility(
                visible = true,
                modifier = Modifier
                    .reportWooPosUserActivity()
                    .ignoreNewTouchesWhen(isClosing),
                enter = EnterTransition.None,
                exit = ExitTransition.None,
            ) {
                content(isClosing)
            }
        }
    }
}

// Only new touches are consumed, so a drag that started on the content can still move the sheet.
private fun Modifier.ignoreNewTouchesWhen(isClosing: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (isClosing()) event.changes.filter { it.changedToDown() }.forEach { it.consume() }
        }
    }
}

@Composable
@WooPosPreview
fun WooPosBottomSheetPreview() {
    WooPosTheme {
        WooPosBottomSheet(
            isVisible = true,
            canDismiss = true,
            onDismissRequest = {},
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(WooPosSpacing.XLarge.value),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WooPosText(
                    text = "Bottom sheet title",
                    style = WooPosTypography.Heading,
                    fontWeight = FontWeight.Bold,
                )
                WooPosText(
                    text = "As tall as its content.",
                    style = WooPosTypography.BodyLarge,
                )
            }
        }
    }
}
