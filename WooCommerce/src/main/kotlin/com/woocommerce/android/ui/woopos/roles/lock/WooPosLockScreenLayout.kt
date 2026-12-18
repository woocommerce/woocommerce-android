package com.woocommerce.android.ui.woopos.roles.lock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

internal data class WooPosLockScreenLayout(
    val verticalPadding: Dp,
    val showsIllustration: Boolean,
    val statusHeight: Dp,
    val titleHeight: Dp,
    val showsFooterBesideKeypad: Boolean,
) {
    fun messageHeight(spacing: Dp, illustrationSize: Dp) = titleHeight + spacing + statusHeight +
        if (showsIllustration) illustrationSize + spacing else 0.dp

    data class Metrics(
        val contentMaxWidth: Dp,
        val footerSpacing: Dp,
        val horizontalPadding: Dp,
        val verticalPadding: Dp,
        val reducedVerticalPadding: Dp,
        val sectionSpacing: Dp,
        val keySpacing: Dp,
        val illustrationSize: Dp,
        val preferredKeySize: Dp,
    )

    companion object {
        private const val COLUMNS = 3
        private const val ROWS = 4
        private const val MINIMUM_KEY_SCALE = 0.8f
        private val MINIMUM_KEY_SIZE_WITH_ILLUSTRATION = 60.dp

        @Suppress("LongParameterList")
        fun calculate(
            viewport: DpSize,
            titleHeight: Dp,
            statusHeight: Dp,
            footerSize: DpSize,
            isCompactHeight: Boolean,
            metrics: Metrics,
        ): WooPosLockScreenLayout = with(metrics) {
            val contentWidth = viewport.width - horizontalPadding * 2
            val illustratedHeaderHeight = titleHeight + illustrationSize + sectionSpacing
            val keypadWidth = preferredKeySize * COLUMNS + keySpacing * (COLUMNS - 1)
            val sideSpace = (contentWidth - keypadWidth) / 2
            val showsFooterBesideKeypad = isCompactHeight && sideSpace >= footerSize.width + keySpacing
            val footerHeight = if (showsFooterBesideKeypad) 0.dp else footerSize.height

            fun contentHeight(keySize: Dp, headerHeight: Dp): Dp {
                val entryHeight = statusHeight + sectionSpacing + keypadHeight(keySize) + footerHeight
                return headerHeight + sectionSpacing + entryHeight
            }

            val preferredHeaderHeight = if (isCompactHeight) titleHeight else illustratedHeaderHeight
            val fitsPreferred = contentHeight(preferredKeySize, preferredHeaderHeight) + verticalPadding * 2 <=
                viewport.height
            val padding = when {
                fitsPreferred -> verticalPadding
                isCompactHeight && !showsFooterBesideKeypad -> 0.dp
                else -> reducedVerticalPadding
            }
            val availableHeight = viewport.height - padding * 2

            val minimumIllustratedKeySize = max(
                MINIMUM_KEY_SIZE_WITH_ILLUSTRATION,
                preferredKeySize * MINIMUM_KEY_SCALE,
            )
            val showsIllustration = !isCompactHeight &&
                contentHeight(minimumIllustratedKeySize, illustratedHeaderHeight) <= availableHeight

            WooPosLockScreenLayout(
                verticalPadding = padding,
                showsIllustration = showsIllustration,
                statusHeight = statusHeight,
                titleHeight = titleHeight,
                showsFooterBesideKeypad = showsFooterBesideKeypad,
            )
        }

        private fun Metrics.keypadHeight(keySize: Dp): Dp = keySize * ROWS + keySpacing * (ROWS - 1)
    }
}
