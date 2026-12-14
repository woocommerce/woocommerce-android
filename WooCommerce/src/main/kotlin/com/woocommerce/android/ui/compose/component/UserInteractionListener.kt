package com.woocommerce.android.ui.compose.component

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

// Dialog windows and software keyboards can receive input without Activity.onUserInteraction.
internal interface UserInteractionListener {
    fun onUserInteraction()
}

@Composable
internal fun currentUserInteractionListener() = LocalActivity.current as? UserInteractionListener

@Composable
internal fun Modifier.reportDialogTouches(): Modifier {
    val listener = currentUserInteractionListener() ?: return this
    return pointerInput(listener) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            listener.onUserInteraction()
        }
    }
}
