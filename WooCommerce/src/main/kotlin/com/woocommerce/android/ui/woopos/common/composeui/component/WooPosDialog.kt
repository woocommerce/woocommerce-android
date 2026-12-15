package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity
import com.woocommerce.android.ui.woopos.root.LocalWooPosRecentsCover

@Suppress("WooPosUntrackedInputRule")
@Composable
internal fun WooPosDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean,
    content: @Composable () -> Unit,
) {
    if (!canShowWooPosWindow()) return

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(modifier = Modifier.reportWooPosUserActivity(), propagateMinConstraints = true) {
            content()
        }
    }
}

// Existing windows stay under the cover. Only a new window could appear above it.
@Composable
internal fun canShowWooPosWindow(): Boolean {
    var presented by remember { mutableStateOf(false) }
    if (presented) return true
    if (LocalWooPosRecentsCover.current?.isShowing == true) return false

    SideEffect { presented = true }
    return true
}
