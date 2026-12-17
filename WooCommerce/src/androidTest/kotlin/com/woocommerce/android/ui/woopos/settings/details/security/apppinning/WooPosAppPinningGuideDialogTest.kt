package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.PIN_APP
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.SEARCH_SETTINGS
import com.woocommerce.android.ui.woopos.settings.details.security.apppinning.WooPosAppPinningGuideSlide.TURN_ON
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WooPosAppPinningGuideDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var slide by mutableStateOf<WooPosAppPinningGuideSlide?>(SEARCH_SETTINGS)
    private var closeCount = 0

    @Test
    fun arrowsMoveBetweenSlidesAndHideAtTheEnds() {
        setGuide(TABLET)
        composeTestRule.onNodeWithContentDescription(previous).assertDoesNotExist()

        // WHEN
        composeTestRule.onNodeWithContentDescription(next).performClick()
        composeTestRule.onNodeWithContentDescription(next).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(slide).isEqualTo(PIN_APP) }
        composeTestRule.onNodeWithContentDescription(next).assertDoesNotExist()

        // WHEN
        composeTestRule.onNodeWithContentDescription(previous).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(slide).isEqualTo(TURN_ON) }
    }

    @Test
    fun swipesMoveBetweenSlides() {
        setGuide(TABLET)

        // WHEN
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_search_names_caption))
            .performTouchInput { swipeLeft() }

        // THEN
        composeTestRule.runOnIdle { assertThat(slide).isEqualTo(TURN_ON) }

        // WHEN
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_device_lock_caption))
            .performTouchInput { swipeRight() }

        // THEN
        composeTestRule.runOnIdle { assertThat(slide).isEqualTo(SEARCH_SETTINGS) }
    }

    @Test
    fun onlyTheLastSlideFinishesTheGuide() {
        setGuide(TABLET)
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_open_settings))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.done)).assertDoesNotExist()

        // WHEN
        composeTestRule.runOnIdle { slide = PIN_APP }
        composeTestRule.onNodeWithText(context.getString(R.string.done)).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(closeCount).isEqualTo(1) }
    }

    @Test
    fun tabletCloseButtonClosesTheGuide() {
        setGuide(TABLET)

        // WHEN
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        // THEN
        composeTestRule.runOnIdle { assertThat(closeCount).isEqualTo(1) }
    }

    @Test
    fun closeStepsAndCaptionTopStayInPlaceBetweenSlides() {
        setGuide(TABLET)
        val close = composeTestRule.onNodeWithContentDescription(context.getString(R.string.close))
        val closeBounds = close.getUnclippedBoundsInRoot()
        val stepsBounds = composeTestRule.onNode(step(1)).getUnclippedBoundsInRoot()
        val captions = listOf(
            R.string.woopos_app_pinning_guide_search_names_caption,
            R.string.woopos_app_pinning_guide_device_lock_caption,
            R.string.woopos_app_pinning_guide_pin_woo_caption,
        )
        val captionTop = composeTestRule.onNodeWithText(context.getString(captions.first()))
            .getUnclippedBoundsInRoot().top
        val title = composeTestRule.onNodeWithText(context.getString(R.string.woopos_security_set_up_app_pinning))
        val titleBounds = title.getUnclippedBoundsInRoot()
        assertThat(titleBounds.top.value).isLessThan(closeBounds.bottom.value)
        assertThat(titleBounds.bottom.value).isGreaterThan(closeBounds.top.value)

        WooPosAppPinningGuideSlide.entries.drop(1).forEach { page ->
            // WHEN
            composeTestRule.runOnIdle { slide = page }

            // THEN
            assertThat(
                composeTestRule.onNodeWithText(context.getString(captions[page.ordinal]))
                    .getUnclippedBoundsInRoot().top
            ).isEqualTo(captionTop)
            assertThat(close.getUnclippedBoundsInRoot()).isEqualTo(closeBounds)
            assertThat(composeTestRule.onNode(step(page.ordinal + 1)).getUnclippedBoundsInRoot())
                .isEqualTo(stepsBounds)
        }
    }

    @Test
    fun shortPhoneWithLargeTextScrollsToEveryControl() {
        setGuide(DpSize(640.dp, 360.dp), fontScale = 2f)

        // THEN
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_device_lock_caption))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_search_names_caption))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.woopos_app_pinning_guide_open_settings))
            .assertIsDisplayed()
    }

    private val previous: String get() = context.getString(R.string.woopos_app_pinning_guide_previous)
    private val next: String get() = context.getString(R.string.woopos_app_pinning_guide_next)

    private fun step(number: Int) = SemanticsMatcher.expectValue(
        SemanticsProperties.StateDescription,
        context.getString(R.string.woopos_page_indicator_position, number, WooPosAppPinningGuideSlide.entries.size),
    )

    private fun setGuide(size: DpSize, fontScale: Float = 1f) {
        composeTestRule.setContent {
            val configuration = DeviceConfigurationOverride.ForcedSize(size) then
                DeviceConfigurationOverride.WindowSize(size) then
                DeviceConfigurationOverride.WindowInsets(WindowInsetsCompat.CONSUMED) then
                DeviceConfigurationOverride.FontScale(fontScale)
            DeviceConfigurationOverride(configuration) {
                val density = LocalDensity.current
                val hostWindow = LocalWindowInfo.current
                val pixels = with(density) { IntSize(size.width.roundToPx(), size.height.roundToPx()) }
                val window = remember(hostWindow, pixels) {
                    object : WindowInfo by hostWindow {
                        override val containerSize = pixels
                        override val containerDpSize = size
                    }
                }
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    WooPosTheme {
                        WooPosAppPinningGuideDialog(
                            slide = slide,
                            onSlideChange = { slide = it },
                            onDismissRequest = { closeCount++ },
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val TABLET = DpSize(1280.dp, 800.dp)
    }
}
