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

internal object WooPosModalActionsAtBottomArrangement : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        val actionsIndex = sizes.lastIndex
        var position = ((totalSize - sizes.sum()) / 2).coerceAtLeast(0)
        for (index in 0 until actionsIndex) {
            outPositions[index] = position
            position += sizes[index]
        }
        outPositions[actionsIndex] = maxOf(position, totalSize - sizes[actionsIndex])
    }
}
