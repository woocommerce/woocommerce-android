package com.woocommerce.android.ui.compose.component

import android.os.Build
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.TextAttribute
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

// Dialog windows and software keyboards can receive input without Activity.onUserInteraction.
internal fun interface UserInteractionListener {
    fun onUserInteraction()
}

@Composable
internal fun currentUserInteractionListener() = LocalActivity.current as? UserInteractionListener

@Composable
internal fun Modifier.reportDialogInput(listener: UserInteractionListener?): Modifier {
    if (listener == null) return this
    val currentListener by rememberUpdatedState(listener)
    return onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) currentListener.onUserInteraction()
        false
    }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            currentListener.onUserInteraction()
        }
    }
}

// Material's date field is private. Partial edits leave selectedDateMillis null.
@Composable
internal fun ReportDatePickerEdits(content: @Composable () -> Unit) {
    val listener = currentUserInteractionListener() ?: return content()
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            next.startInputMethod(
                PlatformTextInputMethodRequest { info ->
                    DateInputConnection(request.createInputConnection(info), listener)
                }
            )
        },
        content = content,
    )
}

private class DateInputConnection(
    target: InputConnection,
    private val listener: UserInteractionListener,
) : InputConnectionWrapper(target, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int) =
        super.commitText(text, newCursorPosition).reportIfAccepted()

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int) =
        super.setComposingText(text, newCursorPosition).reportIfAccepted()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun commitText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?) =
        super.commitText(text, newCursorPosition, textAttribute).reportIfAccepted()

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun setComposingText(text: CharSequence, newCursorPosition: Int, textAttribute: TextAttribute?) =
        super.setComposingText(text, newCursorPosition, textAttribute).reportIfAccepted()

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun replaceText(
        start: Int,
        end: Int,
        text: CharSequence,
        newCursorPosition: Int,
        textAttribute: TextAttribute?,
    ) = super.replaceText(start, end, text, newCursorPosition, textAttribute).reportIfAccepted()

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int) =
        super.deleteSurroundingText(beforeLength, afterLength).reportIfAccepted()

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int) =
        super.deleteSurroundingTextInCodePoints(beforeLength, afterLength).reportIfAccepted()

    override fun performEditorAction(editorAction: Int) =
        super.performEditorAction(editorAction).reportIfAccepted()

    private fun Boolean.reportIfAccepted(): Boolean {
        if (this) listener.onUserInteraction()
        return this
    }
}
