package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * Press feedback drawn as a translucent overlay that fades in and out.
 * Cheaper than the platform ripple, which redraws a sparkle shader over the whole card on every frame.
 */
class WooPosPressIndication(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressIndicationNode(interactionSource, color)

    override fun equals(other: Any?): Boolean = other is WooPosPressIndication && other.color == color

    override fun hashCode(): Int = color.hashCode()
}

private class PressIndicationNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
) : Modifier.Node(), DrawModifierNode {
    private val alpha = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> launch { animateTo(PRESSED_ALPHA, PRESS_MS) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { animateTo(0f, RELEASE_MS) }
                }
            }
        }
    }

    private suspend fun animateTo(target: Float, durationMs: Int) {
        alpha.animateTo(target, tween(durationMs)) { invalidateDraw() }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val value = alpha.value
        if (value > 0f) drawRect(color.copy(alpha = color.alpha * value))
    }

    private companion object {
        const val PRESSED_ALPHA = 1f
        const val PRESS_MS = 90
        const val RELEASE_MS = 150
    }
}
