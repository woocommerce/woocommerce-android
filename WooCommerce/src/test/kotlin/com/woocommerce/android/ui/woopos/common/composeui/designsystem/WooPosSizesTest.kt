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
    fun `given a physical phone with a wide window, when resolving breakpoint, then it is Phone`() {
        // WHEN
        val breakpoint = resolveWooPosBreakpoint(isPhone = true, windowShortSide = 850.dp)

        // THEN
        assertThat(breakpoint).isEqualTo(WooPosBreakpoint.Phone)
    }

    @Test
    fun `given a physical tablet with a split screen window, when resolving breakpoint, then it is SmallTablet`() {
        // WHEN
        val breakpoint = resolveWooPosBreakpoint(isPhone = false, windowShortSide = 400.dp)

        // THEN
        assertThat(breakpoint).isEqualTo(WooPosBreakpoint.SmallTablet)
    }

    @Test
    fun `given a physical tablet with a 700dp window, when resolving breakpoint, then it is SmallTablet`() {
        // WHEN
        val breakpoint = resolveWooPosBreakpoint(isPhone = false, windowShortSide = 700.dp)

        // THEN
        assertThat(breakpoint).isEqualTo(WooPosBreakpoint.SmallTablet)
    }

    @Test
    fun `given a physical tablet at the 800dp boundary, when resolving breakpoint, then it is Tablet`() {
        // WHEN
        val breakpoint = resolveWooPosBreakpoint(isPhone = false, windowShortSide = 800.dp)

        // THEN
        assertThat(breakpoint).isEqualTo(WooPosBreakpoint.Tablet)
    }

    @Test
    fun `given a physical tablet above the 800dp boundary, when resolving breakpoint, then it is Tablet`() {
        // WHEN
        val breakpoint = resolveWooPosBreakpoint(isPhone = false, windowShortSide = 900.dp)

        // THEN
        assertThat(breakpoint).isEqualTo(WooPosBreakpoint.Tablet)
    }
}
