package com.woocommerce.android.ui.compose.component

import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

// Dialog windows and software keyboards can receive input without Activity.onUserInteraction.
internal interface UserInteractionListener {
    fun onUserInteraction()
}

@Composable
internal fun currentUserInteractionListener() = LocalActivity.current as? UserInteractionListener

@Composable
internal fun Modifier.reportDialogInput(): Modifier {
    val listener = currentUserInteractionListener() ?: return this
    return onPreviewKeyEvent {
        val editsDate = it.utf16CodePoint != 0 || it.key == Key.Backspace || it.key == Key.Delete || it.key == Key.Enter
        if (it.type == KeyEventType.KeyDown && editsDate) listener.onUserInteraction()
        false
    }.pointerInput(listener) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            listener.onUserInteraction()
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
