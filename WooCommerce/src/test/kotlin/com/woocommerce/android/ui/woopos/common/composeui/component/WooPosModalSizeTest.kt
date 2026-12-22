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
    fun `given free space, when arranging a fixed height modal, then the header stays on top and the body is centered`() {
        // Given
        val positions = IntArray(3)

        // When
        with(WooPosModalFixedHeightArrangement) {
            Density(1f).arrange(totalSize = 600, sizes = intArrayOf(60, 20, 300), outPositions = positions)
        }

        // Then
        assertThat(positions).containsExactly(0, 60, 190)
    }

    @Test
    fun `given no free space, when arranging a fixed height modal, then the body follows the header`() {
        // Given
        val positions = IntArray(2)

        // When
        with(WooPosModalFixedHeightArrangement) {
            Density(1f).arrange(totalSize = 300, sizes = intArrayOf(60, 400), outPositions = positions)
        }

        // Then
        assertThat(positions).containsExactly(0, 60)
    }
}
