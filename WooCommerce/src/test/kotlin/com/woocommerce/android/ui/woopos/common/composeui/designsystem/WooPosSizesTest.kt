package com.woocommerce.android.ui.woopos.common.composeui.designsystem

import androidx.compose.ui.unit.dp
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosSizesTest {

    @Test
    fun `given a phone, when resolving spacing, then compact spacing is used`() {
        // WHEN
        val values = WooPosSpacing.entries.map { it.resolveFor(WooPosBreakpoint.Phone) }

        // THEN
        assertThat(values).containsExactly(0.dp, 2.dp, 4.dp, 8.dp, 12.dp, 16.dp, 20.dp, 24.dp, 28.dp, 40.dp, 52.dp)
    }

    @Test
    fun `given a phone, when resolving icon sizes, then compact sizes are used`() {
        // WHEN
        val values = WooPosIconSize.entries.map { it.resolveFor(WooPosBreakpoint.Phone) }

        // THEN
        assertThat(values).containsExactly(16.dp, 24.dp, 32.dp, 36.dp, 44.dp)
    }

    @Test
    fun `given a small tablet, when resolving spacing, then the spacing scale is preserved`() {
        // WHEN
        val values = WooPosSpacing.entries.map { it.resolveFor(WooPosBreakpoint.SmallTablet) }

        // THEN
        assertThat(values).containsExactly(0.dp, 4.dp, 4.dp, 8.dp, 12.dp, 20.dp, 24.dp, 32.dp, 36.dp, 60.dp, 80.dp)
    }

    @Test
    fun `given a small tablet, when resolving icon sizes, then base sizes are preserved`() {
        // WHEN
        val values = WooPosIconSize.entries.map { it.resolveFor(WooPosBreakpoint.SmallTablet) }

        // THEN
        assertThat(values).containsExactly(16.dp, 24.dp, 32.dp, 40.dp, 48.dp)
    }

    @Test
    fun `given a tablet, when resolving spacing, then the spacing scale is preserved`() {
        // WHEN
        val values = WooPosSpacing.entries.map { it.resolveFor(WooPosBreakpoint.Tablet) }

        // THEN
        assertThat(values).containsExactly(0.dp, 2.dp, 4.dp, 8.dp, 16.dp, 24.dp, 32.dp, 40.dp, 48.dp, 80.dp, 104.dp)
    }

    @Test
    fun `given a tablet, when resolving icon sizes, then base sizes are preserved`() {
        // WHEN
        val values = WooPosIconSize.entries.map { it.resolveFor(WooPosBreakpoint.Tablet) }

        // THEN
        assertThat(values).containsExactly(16.dp, 24.dp, 32.dp, 40.dp, 48.dp)
    }

    @Test
    fun `given a phone, when resolving status icon sizes, then panes use the full screen size`() {
        // WHEN
        val values = WooPosStatusIconSize.entries.map { it.resolveFor(WooPosBreakpoint.Phone) }

        // THEN
        assertThat(values).containsExactly(60.dp, 120.dp, 120.dp)
    }

    @Test
    fun `given a small tablet, when resolving status icon sizes, then panes use a smaller size`() {
        // WHEN
        val values = WooPosStatusIconSize.entries.map { it.resolveFor(WooPosBreakpoint.SmallTablet) }

        // THEN
        assertThat(values).containsExactly(80.dp, 72.dp, 160.dp)
    }

    @Test
    fun `given a tablet, when resolving status icon sizes, then tablet sizes are used`() {
        // WHEN
        val values = WooPosStatusIconSize.entries.map { it.resolveFor(WooPosBreakpoint.Tablet) }

        // THEN
        assertThat(values).containsExactly(80.dp, 80.dp, 160.dp)
    }
}
