package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked

@Composable
fun WooPosDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val locked = LocalWooPosLocked.current
    LaunchedEffect(locked, expanded) { if (locked && expanded) onDismissRequest() }
    DropdownMenu(
        expanded = expanded && !locked,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        content = content,
    )
}
