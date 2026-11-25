package com.woocommerce.android.ui.woopos.common.composeui.component

import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.woocommerce.android.ui.woopos.root.LocalWooPosLocked

@Composable
internal fun WooPosDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties,
    content: @Composable () -> Unit,
) {
    val locked = LocalWooPosLocked.current
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // Keep financial content composed without letting its native window cover the PIN window.
            window?.decorView?.visibility = if (locked) View.INVISIBLE else View.VISIBLE
            val blockedInput = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            window?.setFlags(if (locked) blockedInput else 0, blockedInput)
        }
        content()
    }
}
