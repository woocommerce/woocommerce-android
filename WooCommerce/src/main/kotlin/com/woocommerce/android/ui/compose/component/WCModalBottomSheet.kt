package com.woocommerce.android.ui.compose.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WCModalBottomSheet(
    sheetState: SheetState,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.modalWindowInsets },
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetHandle(modifier = Modifier.padding(vertical = 22.dp)) },
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.imePadding(),
        sheetState = sheetState,
        contentWindowInsets = contentWindowInsets,
        shape = shape,
        dragHandle = dragHandle,
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberWCModalBottomSheetState(skipPartiallyExpanded: Boolean = false): SheetState =
    rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = if (skipPartiallyExpanded) {
            setOf(SheetValue.Hidden, SheetValue.Expanded)
        } else {
            setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
        },
    )

@OptIn(ExperimentalMaterial3Api::class)
fun dismissWCModalBottomSheet(
    coroutineScope: CoroutineScope,
    modalSheetState: SheetState,
    invokeOnCompletion: () -> Unit
) {
    coroutineScope.launch { modalSheetState.hide() }.invokeOnCompletion {
        if (!modalSheetState.isVisible) {
            invokeOnCompletion()
        }
    }
}
