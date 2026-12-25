package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

internal const val WOO_POS_MODAL_STEP_DURATION_MS = 150

@Composable
fun <S> WooPosModalStepTransition(
    step: S,
    label: String,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopCenter,
    stepKey: (S) -> Any? = { it },
    transitionSpec: AnimatedContentTransitionScope<S>.() -> ContentTransform = { modalStepFade() },
    content: @Composable (S) -> Unit,
) {
    AnimatedContent(
        targetState = step,
        modifier = modifier,
        transitionSpec = transitionSpec,
        contentAlignment = contentAlignment,
        label = label,
        contentKey = stepKey,
    ) { animatedStep ->
        val isLeaving = transition.targetState == EnterExitState.PostExit
        Box(
            modifier = Modifier.blockInteraction(isLeaving),
            propagateMinConstraints = true,
        ) {
            content(animatedStep)
        }
    }
}

private fun <S> AnimatedContentTransitionScope<S>.modalStepFade(): ContentTransform =
    fadeIn(tween(WOO_POS_MODAL_STEP_DURATION_MS)) togetherWith
        fadeOut(tween(WOO_POS_MODAL_STEP_DURATION_MS)) using
        SizeTransform(clip = false) { _, _ -> tween(WOO_POS_MODAL_STEP_DURATION_MS) }

@Composable
internal fun Modifier.blockInteraction(isBlocked: Boolean): Modifier = this
    .blockInput(isBlocked)
    .focusProperties { if (isBlocked) onEnter = { cancelFocusChange() } }
    .focusGroup()
    .then(if (isBlocked) Modifier.clearAndSetSemantics {} else Modifier)

@Composable
private fun Modifier.blockInput(isBlocked: Boolean): Modifier {
    val currentIsBlocked by rememberUpdatedState(isBlocked)
    return this
        .onPreviewKeyEvent { currentIsBlocked && it.key != Key.Back }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (currentIsBlocked) event.changes.forEach { it.consume() }
                }
            }
        }
}
