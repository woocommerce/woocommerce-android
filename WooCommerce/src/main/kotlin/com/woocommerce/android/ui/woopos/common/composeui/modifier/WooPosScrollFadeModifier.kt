package com.woocommerce.android.ui.woopos.common.composeui.modifier

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

fun Modifier.verticalScrollFade(scrollState: ScrollState, fadeHeight: Dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val maxFade = fadeHeight.toPx()
        val topFade = scrollState.value.toFloat().coerceAtMost(maxFade)
        val bottomFade = (scrollState.maxValue - scrollState.value).toFloat().coerceAtMost(maxFade)
        if (topFade > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = topFade,
                ),
                size = Size(size.width, topFade),
                blendMode = BlendMode.DstIn,
            )
        }
        if (bottomFade > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = size.height - bottomFade,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - bottomFade),
                size = Size(size.width, bottomFade),
                blendMode = BlendMode.DstIn,
            )
        }
    }
