package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosModalSizeTest {

    @Test
    fun `given default font scale, when getting the max width, then the design system widths are used`() {
        // Then
        assertThat(WooPosModalSize.Small.maxWidth(fontScale = 1f)).isEqualTo(520.dp)
        assertThat(WooPosModalSize.Medium.maxWidth(fontScale = 1f)).isEqualTo(660.dp)
        assertThat(WooPosModalSize.Large.maxWidth(fontScale = 1f)).isEqualTo(896.dp)
    }

    @Test
    fun `given a larger font scale, when getting the max width, then the width grows with it`() {
        // When
        val result = WooPosModalSize.Small.maxWidth(fontScale = 1.5f)

        // Then
        assertThat(result).isEqualTo(780.dp)
    }

    @Test
    fun `given a smaller font scale, when getting the max width, then the width does not shrink`() {
        // When
        val result = WooPosModalSize.Medium.maxWidth(fontScale = 0.85f)

        // Then
        assertThat(result).isEqualTo(660.dp)
    }

    @Test
    fun `given free space, when arranging modal content, then the actions are at the bottom and the rest is centered`() {
        // Given
        val positions = IntArray(3)

        // When
        with(WooPosModalActionsAtBottomArrangement) {
            Density(1f).arrange(totalSize = 600, sizes = intArrayOf(200, 100, 100), outPositions = positions)
        }

        // Then
        assertThat(positions).containsExactly(100, 300, 500)
    }

    @Test
    fun `given no free space, when arranging modal content, then the actions follow the content`() {
        // Given
        val positions = IntArray(2)

        // When
        with(WooPosModalActionsAtBottomArrangement) {
            Density(1f).arrange(totalSize = 300, sizes = intArrayOf(260, 100), outPositions = positions)
        }

        // Then
        assertThat(positions).containsExactly(0, 260)
    }
}
