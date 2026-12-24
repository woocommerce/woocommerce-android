package com.woocommerce.android.ui.woopos.roles.lock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class WooPosLockScreenLayoutTest {
    private val tablet = WooPosLockScreenLayout.Metrics(
        contentMaxWidth = 420.dp,
        footerSpacing = 32.dp,
        preferredKeySize = 90.dp,
        horizontalPadding = 40.dp,
        verticalPadding = 40.dp,
        reducedVerticalPadding = 16.dp,
        sectionSpacing = 32.dp,
        keySpacing = 8.dp,
        illustrationSize = 88.dp,
    )
    private val phone = WooPosLockScreenLayout.Metrics(
        contentMaxWidth = 420.dp,
        footerSpacing = 16.dp,
        preferredKeySize = 72.dp,
        horizontalPadding = 20.dp,
        verticalPadding = 20.dp,
        reducedVerticalPadding = 8.dp,
        sectionSpacing = 16.dp,
        keySpacing = 4.dp,
        illustrationSize = 88.dp,
    )

    @Test
    fun `given a tall tablet, when laid out, then it keeps the illustration and padding`() {
        // WHEN
        val layout = calculate(DpSize(800.dp, 1200.dp), tablet)

        // THEN
        assertThat(layout).isEqualTo(
            WooPosLockScreenLayout(
                40.dp,
                showsIllustration = true,
                statusHeight = 48.dp,
                titleHeight = 32.dp,
                showsFooterBesideKeypad = false,
            )
        )
    }

    @Test
    fun `given slightly short height, when laid out, then it reduces padding before hiding the illustration`() {
        // WHEN
        val layout = calculate(DpSize(600.dp, 700.dp), tablet)

        // THEN
        assertThat(layout).isEqualTo(
            WooPosLockScreenLayout(
                16.dp,
                showsIllustration = true,
                statusHeight = 48.dp,
                titleHeight = 32.dp,
                showsFooterBesideKeypad = false,
            )
        )
    }

    @Test
    fun `given large text in a short window, when laid out, then it hides the illustration`() {
        // WHEN
        val layout = calculate(
            DpSize(400.dp, 600.dp),
            phone,
            titleHeight = 128.dp,
            statusHeight = 96.dp,
        )

        // THEN
        assertThat(layout).isEqualTo(
            WooPosLockScreenLayout(
                8.dp,
                showsIllustration = false,
                statusHeight = 96.dp,
                titleHeight = 128.dp,
                showsFooterBesideKeypad = false,
            )
        )
    }

    @Test
    fun `given a phone, when the illustration would need keys below 60 dp, then it hides the illustration`() {
        // WHEN
        val fits = calculate(DpSize(400.dp, 484.dp), phone)
        val tooShort = calculate(DpSize(400.dp, 483.dp), phone)

        // THEN
        assertThat(fits.showsIllustration).isTrue()
        assertThat(tooShort.showsIllustration).isFalse()
    }

    @Test
    fun `given a landscape phone, when laid out in one column, then Forgot PIN sits beside the keys`() {
        // WHEN
        val layout = calculate(DpSize(800.dp, 360.dp), phone, isCompactHeight = true)

        // THEN
        assertThat(layout.showsIllustration).isFalse()
        assertThat(layout.showsFooterBesideKeypad).isTrue()
    }

    @Test
    fun `given a tiny window, when laid out, then Forgot PIN stays below the keys`() {
        // WHEN
        val layout = calculate(DpSize(320.dp, 320.dp), phone, isCompactHeight = true)

        // THEN
        assertThat(layout.verticalPadding).isEqualTo(0.dp)
        assertThat(layout.showsFooterBesideKeypad).isFalse()
        assertThat(layout.showsIllustration).isFalse()
    }

    @Test
    fun `given Forgot PIN below the keys, when height is short, then padding shrinks before the keys`() {
        // WHEN
        val withoutFooter = calculate(DpSize(600.dp, 760.dp), tablet)
        val withFooter = calculate(DpSize(600.dp, 760.dp), tablet, footerHeight = 56.dp)

        // THEN
        assertThat(withoutFooter.verticalPadding).isEqualTo(40.dp)
        assertThat(withFooter.verticalPadding).isEqualTo(16.dp)
        assertThat(withFooter.showsIllustration).isTrue()
    }

    @Test
    fun `given Forgot PIN below the keys, when a tall tablet is laid out, then regular padding stays`() {
        // WHEN
        val layout = calculate(DpSize(800.dp, 1200.dp), tablet, footerHeight = 56.dp)

        // THEN
        assertThat(layout.verticalPadding).isEqualTo(tablet.verticalPadding)
        assertThat(layout.showsIllustration).isTrue()
    }

    @Suppress("LongParameterList")
    private fun calculate(
        viewport: DpSize,
        metrics: WooPosLockScreenLayout.Metrics,
        titleHeight: Dp = 32.dp,
        statusHeight: Dp = 48.dp,
        footerHeight: Dp = 0.dp,
        isCompactHeight: Boolean = false,
    ) = WooPosLockScreenLayout.calculate(
        viewport,
        titleHeight,
        statusHeight,
        DpSize(width = 100.dp, height = footerHeight),
        isCompactHeight,
        metrics,
    )
}
