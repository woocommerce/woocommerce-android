package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WooPosModalSize(private val width: Dp) {
    Small(520.dp),
    Medium(660.dp),
    Large(896.dp);

    fun maxWidth(fontScale: Float): Dp = width * fontScale.coerceAtLeast(1f)
}

enum class WooPosModalHeight {
    Fixed,
    Hug,
}

internal val WOO_POS_MODAL_FIXED_HEIGHT = 656.dp

internal object WooPosModalFixedHeightArrangement : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var top = 0
        sizes.forEachIndexed { index, size ->
            outPositions[index] = if (index == sizes.lastIndex) {
                top + ((totalSize - top - size) / 2).coerceAtLeast(0)
            } else {
                top
            }
            top += size
        }
    }
}
