package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A stylized tablet or phone that walks through pinning POS to the screen. Each slide of the guide plays that step
 * in a loop, with a ring showing where to tap. The drawing keeps the coordinates of its design frames.
 *
 * The loop runs only while the window has focus, so it stops behind the lock screen. With animations turned off on
 * the device, each slide shows its last frame instead.
 */
@Composable
fun WooPosAppPinningIllustration(
    slide: WooPosAppPinningGuideSlide,
    isPhone: Boolean,
    modifier: Modifier = Modifier,
) {
    val layout = if (isPhone) PhoneLayout else TabletLayout
    val state = remember(layout) { AppPinningIllustrationState(slide.openingFrame, layout) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isPlaying = LocalWindowInfo.current.isWindowFocused && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    LaunchedEffect(slide, isPlaying, scale) {
        when {
            scale == 0f -> state.rest(slide.restFrame)
            isPlaying -> state.play(slide, scale)
        }
    }
    AppPinningIllustrationCanvas(state, layout, modifier)
}

@Composable
private fun AppPinningIllustrationCanvas(
    state: AppPinningIllustrationState,
    layout: Layout,
    modifier: Modifier = Modifier,
) {
    val device = remember(layout) {
        Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, layout.artboard), CornerRadius(layout.radius))) }
    }
    val easel = Easel(
        layout = layout,
        inks = rememberInks(),
        copy = Copy.entries.associateWith { if (it.res != null) stringResource(it.res) else BRAND },
        measurer = rememberTextMeasurer(cacheSize = TEXT_LAYOUT_CACHE_SIZE),
    )
    Canvas(
        modifier
            .aspectRatio(layout.artboard.width / layout.artboard.height)
            .clearAndSetSemantics { }
    ) {
        val unit = size.width / layout.artboard.width
        withTransform({
            scale(unit, unit, pivot = Offset.Zero)
            clipPath(device)
        }) {
            with(easel) {
                settingsScene(state)
                recentsScene(state)
                touch(state)
            }
        }
    }
}

@Composable
private fun rememberInks(): Map<Ink, Color> {
    val scheme = MaterialTheme.colorScheme
    val custom = WooPosTheme.colors
    val isDark = isSystemInDarkTheme()
    return remember(scheme, custom, isDark) {
        mapOf(
            Ink.Surface to scheme.surface,
            Ink.Panel to scheme.surfaceBright,
            // The light scheme has no dim surface that stays visible on its white panels.
            Ink.Skeleton to if (isDark) scheme.surfaceContainerLow else custom.outlineVariant,
            Ink.Raised to if (isDark) scheme.surfaceContainerLowest else custom.outlineVariant,
            Ink.Strong to if (isDark) scheme.surfaceContainerLowest else custom.onDisabledContainer,
            Ink.Border to if (isDark) custom.outlineVariant else custom.outline,
            Ink.Status to custom.outline,
            Ink.SecondaryText to custom.secondaryText,
            Ink.Text to scheme.onSurface,
            Ink.Primary to scheme.primary,
            Ink.OnPrimary to scheme.onPrimary,
            Ink.Focus to custom.textLink,
            Ink.Track to custom.onSurfaceVariantLowest,
            Ink.On to custom.success,
            Ink.Shade to scheme.scrim.copy(alpha = 0.6f),
            Ink.OnWallpaper to custom.default,
            Ink.Wallpaper to Wallpaper,
            Ink.BrowserCard to BrowserCard,
            Ink.BrowserDetail to BrowserDetail,
            Ink.BrowserGlyph to BrowserGlyph,
        )
    }
}

/**
 * How far each part of the drawing has moved, from 0 to 1. The scripts below animate these values and the canvas
 * only reads them while drawing.
 */
@Stable
private class AppPinningIllustrationState(frame: Frame, private val layout: Layout) {
    val scene = Animatable(frame.scene)
    val searchFocus = Animatable(frame.searchFocus)
    val typed = Animatable(frame.typed)
    val results = Animatable(frame.results)
    val resultHighlight = Animatable(frame.resultHighlight)
    val securityPage = Animatable(frame.securityPage)
    val scroll = Animatable(frame.scroll)
    val rowBlink = Animatable(frame.rowBlink)
    val appPinningPage = Animatable(frame.appPinningPage)
    val toggle = Animatable(frame.toggle)
    val overview = Animatable(frame.overview)
    val carousel = Animatable(frame.carousel)
    val menu = Animatable(frame.menu)
    val pinHighlight = Animatable(frame.pinHighlight)
    val pinned = Animatable(frame.pinned)

    val touch = Animatable(Offset.Zero, Offset.VectorConverter)
    val touchAlpha = Animatable(0f)
    val touchRadius = Animatable(layout.touchRadius)
    val touchPress = Animatable(0f)

    private var timeScale = 1f

    private val channels = listOf(
        scene to Frame::scene,
        searchFocus to Frame::searchFocus,
        typed to Frame::typed,
        results to Frame::results,
        resultHighlight to Frame::resultHighlight,
        securityPage to Frame::securityPage,
        scroll to Frame::scroll,
        rowBlink to Frame::rowBlink,
        appPinningPage to Frame::appPinningPage,
        toggle to Frame::toggle,
        overview to Frame::overview,
        carousel to Frame::carousel,
        menu to Frame::menu,
        pinHighlight to Frame::pinHighlight,
        pinned to Frame::pinned,
    )

    /** Shows a still frame, without the ring, for devices with animations turned off. */
    suspend fun rest(frame: Frame) {
        touchAlpha.snapTo(0f)
        snapTo(frame)
    }

    private suspend fun snapTo(frame: Frame) {
        channels.forEach { (channel, level) -> channel.snapTo(level(frame)) }
    }

    /** Plays [slide] in a loop. Pauses follow [timeScale], the device animation scale that tweens already follow. */
    suspend fun play(slide: WooPosAppPinningGuideSlide, timeScale: Float) {
        this.timeScale = timeScale
        lift()
        when (slide) {
            WooPosAppPinningGuideSlide.SEARCH_SETTINGS -> playSearch()
            WooPosAppPinningGuideSlide.TURN_ON -> playTurnOn()
            WooPosAppPinningGuideSlide.PIN_APP -> playPin()
        }
    }

    /** Types the name of the setting and outlines its result. Coming back from a later slide starts on the result. */
    private suspend fun playSearch() {
        if (results.value > 0f) moveTo(Frame.SEARCH_RESULTS, Timing.SCENE)
        while (true) {
            if (results.value < 1f) {
                pause(Timing.START)
                tap(layout.searchFieldTarget)
                searchFocus.animateTo(1f, tween(Timing.QUICK))
                park()
                typed.animateTo(1f, tween(Timing.TYPING, easing = LinearEasing))
                pause(Timing.BEAT)
                results.animateTo(1f, tween(Timing.REVEAL))
                pause(Timing.BEAT)
                resultHighlight.animateTo(1f, tween(Timing.QUICK))
            }
            pause(Timing.HOLD)
            moveTo(Frame.SETTINGS_IDLE, Timing.REWIND)
        }
    }

    /** Opens the result. Settings scrolls to App pinning at the end of its list and blinks it; then it is turned on. */
    private suspend fun playTurnOn() {
        moveTo(Frame.SEARCH_RESULTS, Timing.SCENE)
        while (true) {
            pause(Timing.START)
            tap(layout.resultTarget)
            securityPage.animateTo(1f, tween(Timing.PUSH))
            lift()
            pause(Timing.BEAT)
            scroll.animateTo(1f, tween(Timing.SCROLL))
            repeat(BLINKS) {
                rowBlink.animateTo(1f, tween(Timing.QUICK))
                rowBlink.animateTo(0f, tween(Timing.REVEAL))
            }
            pause(Timing.BEAT)
            tap(layout.appPinningRowTarget)
            appPinningPage.animateTo(1f, tween(Timing.PUSH))
            lift()
            pause(Timing.START)
            tap(layout.toggleTarget)
            toggle.animateTo(1f, tween(Timing.QUICK))
            lift()
            pause(Timing.SHORT_HOLD)
            moveTo(Frame.SEARCH_RESULTS, Timing.REWIND)
            pause(Timing.BEAT)
        }
    }

    /**
     * Settings is still in front, so Recents opens on it. A swipe brings POS, the app before it, to the middle,
     * where its icon opens the menu with Pin. POS then fills the whole screen, pinned.
     */
    private suspend fun playPin() {
        moveTo(Frame.SETTINGS_IN_FRONT, Timing.SCENE)
        while (true) {
            pause(Timing.LONG_START)
            tap(layout.recentsTarget)
            overview.animateTo(1f, tween(Timing.OVERVIEW))
            lift()
            pause(Timing.START)
            tap(layout.swipeStart)
            coroutineScope {
                launch { carousel.animateTo(1f, tween(Timing.SCROLL)) }
                launch { touch.animateTo(layout.swipeEnd, tween(Timing.SCROLL)) }
            }
            lift()
            pause(Timing.BEAT)
            tap(layout.appIconTarget, radius = layout.appIconTouchRadius)
            menu.animateTo(1f, tween(Timing.QUICK))
            lift()
            pause(Timing.MENU_READ)
            tap(layout.pinTarget)
            pinHighlight.animateTo(1f, tween(Timing.QUICK))
            lift()
            pause(Timing.START)
            coroutineScope {
                launch { moveTo(Frame.PINNED, Timing.OVERVIEW) }
                launch { park() }
            }
            pause(Timing.PINNED_HOLD)
            // Settings fades back in underneath, then takes over where the loop starts.
            scene.animateTo(0f, tween(Timing.REWIND))
            snapTo(Frame.SETTINGS_IN_FRONT)
            scene.snapTo(0f)
            scene.animateTo(1f, tween(Timing.QUICK))
        }
    }

    private suspend fun moveTo(frame: Frame, duration: Int) = coroutineScope {
        channels.forEach { (channel, level) ->
            launch { channel.animateTo(level(frame), tween(duration)) }
        }
    }

    /** Brings the ring to a point and presses. It fades in for the first tap and glides to every tap after it. */
    private suspend fun tap(target: Offset, radius: Float = layout.touchRadius) {
        if (touchAlpha.value == 0f) {
            touch.snapTo(target)
            touchRadius.snapTo(radius)
            touchAlpha.animateTo(1f, tween(Timing.TOUCH_FADE))
        } else {
            coroutineScope {
                launch { touch.animateTo(target, tween(Timing.TOUCH_GLIDE)) }
                launch { touchRadius.animateTo(radius, tween(Timing.TOUCH_GLIDE)) }
            }
        }
        pause(Timing.TOUCH_LEAD_IN)
        touchPress.animateTo(1f, tween(Timing.TOUCH_PRESS))
        pause(Timing.TOUCH_HOLD)
    }

    /** Releases the press and moves the ring out of the way, to a corner where it covers no text. */
    private suspend fun park() {
        lift()
        coroutineScope {
            launch { touch.animateTo(layout.restPoint, tween(Timing.TOUCH_GLIDE)) }
            launch { touchRadius.animateTo(layout.touchRadius, tween(Timing.TOUCH_GLIDE)) }
        }
    }

    private suspend fun pause(millis: Long) = delay((millis * timeScale).toLong())

    /** Releases the press. The ring stays on screen and glides to the next tap, so it is never lost from view. */
    private suspend fun lift() {
        touchPress.animateTo(0f, tween(Timing.TOUCH_FADE))
    }
}

/** Draws the marks of the design frames in the colors, words and type of the running app. */
private class Easel(
    private val layout: Layout,
    private val inks: Map<Ink, Color>,
    private val copy: Map<Copy, String>,
    private val measurer: TextMeasurer,
) {
    private val windowClip = Path()

    fun DrawScope.settingsScene(state: AppPinningIllustrationState) {
        if (state.scene.value >= 1f) return
        drawRect(ink(Ink.Surface), size = layout.artboard)
        paint(layout.settingsTitle)
        val results = state.results.value
        paint(layout.settingsList, 1f - results)
        searchField(state)
        translate(top = (1f - results) * REVEAL_TRAVEL) {
            paint(layout.results, results)
            paint(layout.resultHighlight, results * state.resultHighlight.value)
        }
        pushed(state.securityPage.value) { securityPage(state) }
        pushed(state.appPinningPage.value) { appPinningPage(state) }
    }

    /** A page that slides in from the right edge, as Settings opens its screens. */
    private inline fun DrawScope.pushed(progress: Float, page: DrawScope.() -> Unit) {
        if (progress > 0f) translate(left = (1f - progress) * layout.artboard.width) { page() }
    }

    private fun DrawScope.searchField(state: AppPinningIllustrationState) {
        val focus = state.searchFocus.value
        paint(layout.searchField)
        paint(layout.searchFocus, focus)
        val query = copy.getValue(Copy.AppPinning)
        val shown = query.take((state.typed.value * query.length).roundToInt())
        if (shown.isEmpty()) paint(layout.searchPlaceholder) else word(layout.query, 1f, shown)
        val caretX = layout.query.x + if (shown.isEmpty()) 0f else caretOffset(layout.query, shown)
        bar(layout.caret.copy(x = caretX), focus)
    }

    /** The list is taller than the screen, so App pinning waits below its edge until Settings scrolls to it. */
    private fun DrawScope.securityPage(state: AppPinningIllustrationState) {
        drawRect(ink(Ink.Surface), size = layout.artboard)
        clipRect(0f, layout.securityListTop, layout.artboard.width, layout.artboard.height) {
            translate(top = -state.scroll.value * layout.securityScroll) {
                paint(layout.securityList)
                paint(layout.appPinningRowBlink, state.rowBlink.value * BLINK_STRENGTH)
                paint(layout.appPinningRow)
            }
        }
        paint(layout.securityHeader)
    }

    private fun DrawScope.appPinningPage(state: AppPinningIllustrationState) {
        val toggle = state.toggle.value
        paint(layout.appPinningPage)
        paint(layout.settingHighlight, toggle)
        word(layout.switchState, 1f, copy.getValue(if (toggle > SWITCH_HALFWAY) Copy.On else Copy.Off))
        val knobRadius = layout.switchTrack.h / 2
        val track = layout.switchTrack
        val knobX = lerp(track.x + knobRadius, track.x + track.w - knobRadius, toggle)
        drawCircle(
            color = lerp(ink(Ink.SecondaryText), ink(Ink.On), toggle),
            radius = lerp(knobRadius * KNOB_OFF_SCALE, knobRadius, toggle),
            center = Offset(knobX, layout.switchTrack.y + knobRadius),
        )
    }

    fun DrawScope.recentsScene(state: AppPinningIllustrationState) {
        val alpha = state.scene.value
        if (alpha <= 0f) return
        val overview = state.overview.value
        val pinned = state.pinned.value
        val settingsShift = state.carousel.value * layout.recentsPitch
        val posShift = settingsShift - layout.recentsPitch
        val cards = alpha * overview
        val wallpaper = lerp(ink(Ink.Surface), ink(Ink.Wallpaper), overview * (1f - pinned))
        drawRect(wallpaper.faded(alpha), size = layout.artboard)
        val olderCard = layout.posInOverview.translate(posShift - layout.recentsPitch, 0f)
        translate(left = olderCard.left, top = olderCard.top) { paint(layout.browserCard, cards) }

        val settingsCard = layout.posInOverview.translate(settingsShift, 0f)
        // Pinned POS covers Settings, which then stays out of the fade back to the start of the loop.
        if (pinned < 1f) {
            appWindow(lerp(layout.posPinned, settingsCard, overview), 1f - overview, alpha) { appPinningPage(state) }
        }
        val posCard = layout.posInOverview.translate(posShift, 0f)
        appWindow(lerp(posCard, layout.posPinned, pinned), pinned, cards) { paint(layout.posApp, cards) }

        // Only the card in the middle shows its icon, so no sliver of the next one sits on the edge of the screen.
        val carousel = state.carousel.value
        val iconRise = (1f - overview) * -REVEAL_TRAVEL
        translate(left = settingsShift, top = iconRise) { paint(layout.settingsIcon, cards * (1f - carousel)) }
        translate(left = posShift, top = iconRise) { paint(layout.appIcon, cards * carousel * (1f - pinned)) }
        paint(layout.navigationButtons, alpha * (1f - overview))
        paint(layout.gestureHandle, cards * (1f - pinned))
        val menu = state.menu.value
        if (menu > 0f) {
            scale(lerp(MENU_START_SCALE, 1f, menu), pivot = Offset(layout.menuPanel.x, layout.menuPanel.y)) {
                paint(layout.menu, alpha * menu)
                paint(layout.pinHighlight, alpha * menu * state.pinHighlight.value)
                paint(layout.pinRow, alpha * menu)
            }
        }
    }

    /**
     * An app drawn at its full size and scaled into a window. [expansion] goes from a card of Recents at 0 to the
     * whole screen at 1.
     */
    private inline fun DrawScope.appWindow(frame: Rect, expansion: Float, alpha: Float, app: DrawScope.() -> Unit) {
        if (alpha <= 0f) return
        val factor = frame.width / layout.artboard.width
        val radius = lerp(layout.posRadius, layout.radius, expansion)
        windowClip.rewind()
        windowClip.addRoundRect(RoundRect(layout.posPinned, CornerRadius(radius / factor)))
        withTransform({
            translate(frame.left, frame.top)
            scale(factor, factor, pivot = Offset.Zero)
            clipPath(windowClip)
        }) {
            drawRect(ink(Ink.Surface, alpha), size = layout.artboard)
            app()
        }
        outline(Outline(frame.left, frame.top, frame.width, frame.height, radius, Ink.Border), alpha * (1f - expansion))
    }

    fun DrawScope.touch(state: AppPinningIllustrationState) {
        val alpha = state.touchAlpha.value
        if (alpha <= 0f) return
        val press = state.touchPress.value
        val radius = state.touchRadius.value * lerp(1f, TOUCH_PRESSED_SCALE, press)
        val center = state.touch.value
        drawCircle(ink(Ink.Strong, alpha), radius + TOUCH_HALO_GAP, center, style = Stroke(TOUCH_HALO_WIDTH))
        drawCircle(ink(Ink.Focus, alpha * press * TOUCH_FILL), radius, center)
        drawCircle(ink(Ink.Focus, alpha), radius, center, style = Stroke(TOUCH_WIDTH))
    }

    fun DrawScope.paint(marks: List<Mark>, alpha: Float = 1f) {
        if (alpha <= 0f) return
        marks.forEach { mark ->
            when (mark) {
                is Bar -> bar(mark, alpha)
                is Outline -> outline(mark, alpha)
                is Ring -> ring(mark, alpha)
                is Word -> word(mark, alpha, copy.getValue(mark.copy))
                is Glyph -> glyph(mark, alpha)
            }
        }
    }

    private fun DrawScope.ring(mark: Ring, alpha: Float) {
        drawCircle(ink(mark.ink, alpha), mark.radius, Offset(mark.x, mark.y), style = Stroke(mark.width))
    }

    private fun DrawScope.bar(mark: Bar, alpha: Float) {
        if (alpha <= 0f) return
        drawRoundRect(ink(mark.ink, alpha), Offset(mark.x, mark.y), Size(mark.w, mark.h), CornerRadius(mark.radius))
    }

    private fun DrawScope.outline(mark: Outline, alpha: Float) {
        val inset = mark.width / 2
        drawRoundRect(
            color = ink(mark.ink, alpha),
            topLeft = Offset(mark.x + inset, mark.y + inset),
            size = Size(mark.w - mark.width, mark.h - mark.width),
            cornerRadius = CornerRadius(mark.radius - inset),
            style = Stroke(mark.width),
        )
    }

    private fun DrawScope.word(mark: Word, alpha: Float, text: String) {
        val layout = measure(mark, text)
        val x = if (mark.isCentered) mark.x - layout.size.width / 2f else mark.x
        drawText(layout, color = ink(mark.ink, alpha), topLeft = Offset(x, mark.y))
    }

    private fun caretOffset(mark: Word, text: String): Float {
        val measured = measure(mark, text)
        return if (measured.getParagraphDirection(0) == ResolvedTextDirection.Rtl) {
            measured.getCursorRect(text.length).left - CARET_GAP
        } else {
            measured.size.width + CARET_GAP
        }
    }

    private fun measure(mark: Word, text: String) = measurer.measure(
        text = text,
        style = TextStyle(fontSize = mark.size.sp, fontWeight = mark.weight),
        softWrap = false,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = mark.maxWidth),
        density = ARTBOARD_DENSITY,
    )

    private fun DrawScope.glyph(mark: Glyph, alpha: Float) {
        val factor = mark.size / mark.icon.viewport
        withTransform({
            translate(mark.x, mark.y)
            scale(factor, factor, pivot = Offset.Zero)
        }) {
            drawPath(mark.icon.path, ink(mark.ink, alpha))
        }
    }

    private fun ink(ink: Ink, alpha: Float = 1f): Color = inks.getValue(ink).faded(alpha)

    private fun Color.faded(alpha: Float): Color = copy(alpha = this.alpha * alpha)
}

private enum class Ink {
    Surface, Panel, Skeleton, Raised, Strong, Border, Status, SecondaryText, Text, Primary, OnPrimary, Focus, Track, On,
    Shade, OnWallpaper, Wallpaper, BrowserCard, BrowserDetail, BrowserGlyph,
}

private enum class Copy(@StringRes val res: Int?) {
    Settings(R.string.woopos_app_pinning_illustration_settings),
    AppPinning(R.string.woopos_app_pinning_illustration_app_pinning),
    SearchResults(R.string.woopos_app_pinning_illustration_search_results),
    MoreSecurity(R.string.woopos_app_pinning_illustration_more_security),
    UseAppPinning(R.string.woopos_app_pinning_illustration_use_app_pinning),
    On(R.string.woopos_app_pinning_illustration_on),
    Off(R.string.woopos_app_pinning_illustration_off),
    AppInfo(R.string.woopos_app_pinning_illustration_app_info),
    SplitScreen(R.string.woopos_app_pinning_illustration_split_screen),
    Pin(R.string.woopos_app_pinning_illustration_pin),
    Brand(null),
}

private enum class Icon(val viewport: Float, data: String) {
    Search(
        15f,
        "M9.6875 8.75H9.19375L9.01875 8.58125C9.65242 7.84626 10.0007 6.90793 10 5.9375C10 5.13401 9.76174 4.34857 " +
            "9.31535 3.6805C8.86895 3.01242 8.23448 2.49172 7.49215 2.18424C6.74983 1.87676 5.93299 1.79631 5.14495 " +
            "1.95306C4.3569 2.10981 3.63303 2.49673 3.06488 3.06488C2.49673 3.63303 2.10981 4.3569 1.95306 5.14495C" +
            "1.79631 5.93299 1.87676 6.74983 2.18424 7.49215C2.49172 8.23448 3.01242 8.86895 3.6805 9.31535C4.34857 " +
            "9.76174 5.13401 10 5.9375 10C6.94375 10 7.86875 9.63125 8.58125 9.01875L8.75 9.19375V9.6875L11.875 " +
            "12.8063L12.8063 11.875L9.6875 8.75ZM5.9375 8.75C5.56816 8.75 5.20243 8.67725 4.8612 8.53591C4.51997 " +
            "8.39457 4.20993 8.1874 3.94876 7.92624C3.6876 7.66507 3.48043 7.35503 3.33909 7.0138C3.19775 6.67257 " +
            "3.125 6.30684 3.125 5.9375C3.125 5.56816 3.19775 5.20243 3.33909 4.8612C3.48043 4.51997 3.6876 4.20993 " +
            "3.94876 3.94876C4.20993 3.6876 4.51997 3.48043 4.8612 3.33909C5.20243 3.19775 5.56816 3.125 5.9375 " +
            "3.125C6.68342 3.125 7.39879 3.42132 7.92624 3.94876C8.45368 4.47621 8.75 5.19158 8.75 5.9375C8.75 " +
            "6.68342 8.45368 7.39879 7.92624 7.92624C7.39879 8.45368 6.68342 8.75 5.9375 8.75Z"
    ),
    Shield(
        14f,
        "M7 0.583334L1.75 2.91667V6.41667C1.75 9.65417 3.99 12.6817 7 13.4167C10.01 12.6817 12.25 9.65417 12.25 " +
            "6.41667V2.91667L7 0.583334ZM5.83333 9.91667L3.5 7.58333L4.3225 6.76083L5.83333 8.26583L9.6775 4.42167" +
            "L10.5 5.25L5.83333 9.91667Z"
    ),
    Chevron(15f, "M5.36875 10.3688L8.23125 7.5L5.36875 4.63125L6.25 3.75L10 7.5L6.25 11.25L5.36875 10.3688Z"),
    Back(
        17f,
        "M14.1667 7.79167H5.54625L9.50583 3.83208L8.5 2.83333L2.83333 8.5L8.5 14.1667L9.50583 13.1679L5.54625 " +
            "9.20833H14.1667V7.79167Z"
    ),
    Info(
        12f,
        "M6 1C4.67392 1 3.40215 1.52678 2.46447 2.46447C1.52678 3.40215 1 4.67392 1 6C1 7.32608 1.52678 8.59785 " +
            "2.46447 9.53553C3.40215 10.4732 4.67392 11 6 11C7.32608 11 8.59785 10.4732 9.53553 9.53553C10.4732 " +
            "8.59785 11 7.32608 11 6C11 4.67392 10.4732 3.40215 9.53553 2.46447C8.59785 1.52678 7.32608 1 6 1Z " +
            "M6.5 8.5H5.5V5.5H6.5V8.5ZM6.5 4.5H5.5V3.5H6.5V4.5Z"
    ),
    SplitScreen(
        16f,
        "M2 2H14V14H2V2ZM3.33333 3.33333V8H12.6667V3.33333H3.33333Z" +
            "M3.33333 9.33333V12.6667H12.6667V9.33333H3.33333Z"
    ),
    Gear(
        24f,
        "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.9" +
            "2-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41" +
            "-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47" +
            " 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1" +
            ".58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.5" +
            "4c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.2" +
            "2.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-" +
            "3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"
    ),
    Pin(
        18f,
        "M12 6.75V3H12.75V1.5H5.25V3H6V6.75L4.5 8.25V9.75H8.25V15L9 15.75L9.75 15V9.75H13.5V8.25L12 6.75Z"
    );

    val path: Path by lazy {
        PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
    }
}

private sealed interface Mark

private data class Bar(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val radius: Float,
    val ink: Ink,
) : Mark

private data class Outline(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val radius: Float,
    val ink: Ink,
    val width: Float = 1f,
) : Mark

private data class Ring(val x: Float, val y: Float, val radius: Float, val ink: Ink, val width: Float) : Mark

private data class Word(
    val x: Float,
    val y: Float,
    val copy: Copy,
    val size: Float,
    val weight: FontWeight,
    val ink: Ink,
    val isCentered: Boolean = false,
    val maxWidth: Int = Constraints.Infinity,
) : Mark

private data class Glyph(val x: Float, val y: Float, val size: Float, val icon: Icon, val ink: Ink) : Mark

/** The named target of each animated part at the moments the scripts move between. */
private enum class Frame(
    val scene: Float = 0f,
    val searchFocus: Float = 0f,
    val typed: Float = 0f,
    val results: Float = 0f,
    val resultHighlight: Float = 0f,
    val securityPage: Float = 0f,
    val scroll: Float = 0f,
    val rowBlink: Float = 0f,
    val appPinningPage: Float = 0f,
    val toggle: Float = 0f,
    val overview: Float = 0f,
    val carousel: Float = 0f,
    val menu: Float = 0f,
    val pinHighlight: Float = 0f,
    val pinned: Float = 0f,
) {
    SETTINGS_IDLE(),
    SEARCH_RESULTS(searchFocus = 1f, typed = 1f, results = 1f, resultHighlight = 1f),
    SECURITY_LIST(
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
    ),
    APP_PINNING_ON(
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
    ),
    SETTINGS_IN_FRONT(
        scene = 1f,
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
    ),
    RECENTS(
        scene = 1f,
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
        overview = 1f,
    ),
    RECENTS_ON_POS(
        scene = 1f,
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
        overview = 1f,
        carousel = 1f,
    ),
    PIN_MENU(
        scene = 1f,
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
        overview = 1f,
        carousel = 1f,
        menu = 1f,
        pinHighlight = 1f,
    ),
    PINNED(
        scene = 1f,
        searchFocus = 1f,
        typed = 1f,
        results = 1f,
        resultHighlight = 1f,
        securityPage = 1f,
        scroll = 1f,
        appPinningPage = 1f,
        toggle = 1f,
        overview = 1f,
        carousel = 1f,
        pinned = 1f,
    ),
}

private val WooPosAppPinningGuideSlide.openingFrame: Frame
    get() = when (this) {
        WooPosAppPinningGuideSlide.SEARCH_SETTINGS -> Frame.SETTINGS_IDLE
        WooPosAppPinningGuideSlide.TURN_ON -> Frame.SEARCH_RESULTS
        WooPosAppPinningGuideSlide.PIN_APP -> Frame.SETTINGS_IN_FRONT
    }

/** What a slide shows when animations are turned off on the device. */
private val WooPosAppPinningGuideSlide.restFrame: Frame
    get() = when (this) {
        WooPosAppPinningGuideSlide.SEARCH_SETTINGS -> Frame.SEARCH_RESULTS
        WooPosAppPinningGuideSlide.TURN_ON -> Frame.APP_PINNING_ON
        WooPosAppPinningGuideSlide.PIN_APP -> Frame.PIN_MENU
    }

private object Timing {
    const val START = 600L
    const val LONG_START = 1000L
    const val BEAT = 300L
    const val MENU_READ = 900L
    const val HOLD = 4000L
    const val SHORT_HOLD = 2400L
    const val PINNED_HOLD = 3000L
    const val SCENE = 350
    const val REWIND = 350
    const val QUICK = 250
    const val REVEAL = 300
    const val PUSH = 350
    const val SCROLL = 700
    const val OVERVIEW = 400
    const val TYPING = 1000
    const val TOUCH_FADE = 200
    const val TOUCH_GLIDE = 300
    const val TOUCH_PRESS = 120
    const val TOUCH_LEAD_IN = 500L
    const val TOUCH_HOLD = 200L
}

private const val TEXT_LAYOUT_CACHE_SIZE = 32
private const val BRAND = "Woo"
private const val REVEAL_TRAVEL = 6f
private const val CARET_GAP = 2f
private const val BLINKS = 2
private const val BLINK_STRENGTH = 0.7f
private const val KNOB_OFF_SCALE = 0.7f
private const val SWITCH_HALFWAY = 0.5f
private const val MENU_START_SCALE = 0.92f
private const val TOUCH_PRESSED_SCALE = 0.85f
private const val TOUCH_HALO_GAP = 2.75f
private const val TOUCH_HALO_WIDTH = 4f
private const val TOUCH_WIDTH = 1.5f
private const val TOUCH_FILL = 0.25f

private val ARTBOARD_DENSITY = Density(density = 1f, fontScale = 1f)

// The palette has no tokens for the wallpaper and the older app of the Recents screen.
private val Wallpaper = Color(0xFF252738)
private val BrowserCard = Color(0xFF253B41)
private val BrowserDetail = Color(0xFF527477)
private val BrowserGlyph = Color(0xFF91BBBD)

/** The marks and measurements of the drawing for one kind of device, in the coordinates of its design frames. */
private sealed class Layout {
    abstract val artboard: Size
    abstract val radius: Float
    abstract val touchRadius: Float
    abstract val appIconTouchRadius: Float

    abstract val settingsTitle: List<Mark>
    abstract val searchField: List<Mark>
    abstract val searchFocus: List<Mark>
    abstract val searchPlaceholder: List<Mark>
    abstract val query: Word
    abstract val caret: Bar

    /** What the Settings screen lists before the search, in the places the results take. */
    abstract val settingsList: List<Mark>
    abstract val results: List<Mark>
    abstract val resultHighlight: List<Mark>

    abstract val securityHeader: List<Mark>
    abstract val securityListTop: Float
    abstract val securityScroll: Float
    abstract val securityList: List<Mark>
    abstract val appPinningRowBlink: List<Mark>
    abstract val appPinningRow: List<Mark>

    abstract val switchTrack: Bar
    abstract val switchState: Word
    abstract val appPinningPage: List<Mark>
    abstract val settingHighlight: List<Mark>

    /** POS on the whole screen. Apps keep these proportions in the cards of Recents. */
    abstract val posApp: List<Mark>
    abstract val posRadius: Float
    abstract val posInOverview: Rect
    val posPinned: Rect get() = Rect(Offset.Zero, artboard)

    /** The distance between the cards of Recents. The app in front is in the middle, older ones to its left. */
    abstract val recentsPitch: Float

    /** An older app, in the coordinates of its card. Its card is as large as the others and runs off the screen. */
    abstract val browserCard: List<Mark>
    abstract val settingsIcon: List<Mark>
    abstract val appIcon: List<Mark>
    abstract val navigationButtons: List<Mark>
    abstract val gestureHandle: List<Mark>

    abstract val menuPanel: Bar
    abstract val menu: List<Mark>
    abstract val pinHighlight: List<Mark>
    abstract val pinRow: List<Mark>

    /** Where the ring waits while text is typed or read: a corner that has no text on any screen. */
    abstract val restPoint: Offset
    abstract val searchFieldTarget: Offset
    abstract val resultTarget: Offset
    abstract val appPinningRowTarget: Offset
    abstract val toggleTarget: Offset
    abstract val recentsTarget: Offset
    abstract val swipeStart: Offset
    abstract val swipeEnd: Offset
    abstract val appIconTarget: Offset
    abstract val pinTarget: Offset
}

private data object TabletLayout : Layout() {
    override val artboard = Size(375f, 289f)
    override val radius = 16f
    override val touchRadius = 9.25f
    override val appIconTouchRadius = 21.25f

    override val settingsTitle = listOf<Mark>(
        Word(24f, 34f, Copy.Settings, 18f, FontWeight.Bold, Ink.Text, maxWidth = 327),
    )
    override val searchField = listOf<Mark>(
        Bar(24f, 62f, 327f, 40f, 20f, Ink.Panel),
        Outline(24f, 62f, 327f, 40f, 20f, Ink.Border),
        Glyph(40f, 74f, 16f, Icon.Search, Ink.Focus),
    )
    override val searchFocus = listOf<Mark>(Outline(24f, 62f, 327f, 40f, 20f, Ink.Focus, 1.4f))
    override val searchPlaceholder = listOf<Mark>(Bar(68f, 80f, 110f, 4f, 2f, Ink.Strong))
    override val query = Word(68f, 73f, Copy.AppPinning, 15f, FontWeight.Medium, Ink.Text, maxWidth = 268)
    override val caret = Bar(68f, 74f, 1.5f, 16f, 0.75f, Ink.Focus)

    override val settingsList = listOf(118f to 120f, 166f to 164f, 214f to 96f, 262f to 140f).flatMap { (y, width) ->
        listOf<Mark>(
            Bar(24f, y, 327f, 42f, 10f, Ink.Panel),
            Bar(36f, y + 11f, 20f, 20f, 6f, Ink.Skeleton),
            Bar(68f, y + 13f, width, 5f, 2.5f, Ink.Skeleton),
            Bar(68f, y + 23f, width * 0.7f, 4f, 2f, Ink.Skeleton),
        )
    }
    override val results = listOf<Mark>(
        Word(34f, 116f, Copy.SearchResults, 10f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 305),
        Bar(24f, 136f, 327f, 54f, 10f, Ink.Raised),
        Bar(36f, 151f, 24f, 24f, 7f, Ink.Primary),
        Glyph(41f, 156f, 14f, Icon.Shield, Ink.OnPrimary),
        Word(72f, 146f, Copy.AppPinning, 13f, FontWeight.Bold, Ink.Text, maxWidth = 244),
        Word(72f, 164f, Copy.MoreSecurity, 10f, FontWeight.Normal, Ink.SecondaryText, maxWidth = 244),
        Glyph(324f, 156f, 15f, Icon.Chevron, Ink.Focus),
        Bar(24f, 198f, 327f, 42f, 10f, Ink.Panel),
        Bar(36f, 209f, 20f, 20f, 6f, Ink.Skeleton),
        Bar(68f, 211f, 110f, 5f, 2.5f, Ink.Skeleton),
        Bar(68f, 221f, 150f, 4f, 2f, Ink.Skeleton),
        Bar(24f, 246f, 327f, 42f, 10f, Ink.Panel),
        Bar(36f, 257f, 20f, 20f, 6f, Ink.Skeleton),
        Bar(68f, 259f, 140f, 5f, 2.5f, Ink.Skeleton),
        Bar(68f, 269f, 118f, 4f, 2f, Ink.Skeleton),
    )
    override val resultHighlight = listOf<Mark>(Outline(24f, 136f, 327f, 54f, 10f, Ink.Focus))

    override val securityHeader = listOf<Mark>(
        Glyph(22f, 38f, 17f, Icon.Back, Ink.SecondaryText),
        Word(24f, 62f, Copy.MoreSecurity, 18f, FontWeight.Bold, Ink.Text, maxWidth = 327),
    )
    override val securityListTop = 92f
    override val securityScroll = 107f
    private val securityRows = listOf(98f to 96f, 146f to 132f, 194f to 84f, 242f to 150f, 290f to 110f)
    override val securityList = securityRows.flatMap { (y, width) ->
        listOf<Mark>(
            Bar(24f, y, 327f, 40f, 10f, Ink.Panel),
            Bar(38f, y + 12f, width, 5f, 2.5f, Ink.Skeleton),
            Bar(38f, y + 23f, width * 0.6f, 4f, 2f, Ink.Skeleton),
        )
    } + Bar(24f, 338f, 327f, 46f, 10f, Ink.Panel)
    override val appPinningRowBlink = listOf<Mark>(Bar(24f, 338f, 327f, 46f, 10f, Ink.Raised))
    override val appPinningRow = listOf<Mark>(
        Word(38f, 345f, Copy.AppPinning, 13f, FontWeight.Bold, Ink.Text, maxWidth = 299),
        Word(38f, 363f, Copy.Off, 10f, FontWeight.Normal, Ink.SecondaryText, maxWidth = 299),
    )

    override val switchTrack = Bar(286.5f, 114.5f, 52.5f, 28f, 14f, Ink.Track)
    override val switchState = Word(38f, 132f, Copy.On, 11f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 240)
    override val appPinningPage = listOf<Mark>(
        Bar(0f, 0f, 375f, 289f, 0f, Ink.Surface),
        Glyph(22f, 38f, 17f, Icon.Back, Ink.SecondaryText),
        Word(24f, 62f, Copy.AppPinning, 18f, FontWeight.Bold, Ink.Text, maxWidth = 327),
        Bar(24f, 98f, 327f, 61f, 12f, Ink.Panel),
        Word(38f, 112f, Copy.UseAppPinning, 13f, FontWeight.Bold, Ink.Text, maxWidth = 240),
        switchTrack,
        Bar(24f, 170f, 327f, 43f, 10f, Ink.Panel),
        Bar(38f, 184f, 108f, 5f, 2.5f, Ink.Skeleton),
        Bar(38f, 196f, 77f, 4f, 2f, Ink.Skeleton),
        Bar(27f, 232f, 18f, 18f, 9f, Ink.Skeleton),
        Glyph(30f, 235f, 12f, Icon.Info, Ink.SecondaryText),
        Bar(57f, 232f, 220f, 5f, 2.5f, Ink.Skeleton),
        Bar(57f, 245f, 160f, 5f, 2.5f, Ink.Skeleton),
    )
    override val settingHighlight = listOf<Mark>(Outline(24f, 98f, 327f, 61f, 12f, Ink.Focus))

    // The cart is a shade apart from the dialog behind the drawing, so full-screen POS keeps its right edge.
    override val posApp = listOf<Mark>(
        Bar(243f, 0f, 132f, 289f, 0f, Ink.Skeleton),
        Bar(20f, 14f, 48f, 16f, 8f, Ink.Status),
        Bar(75f, 14f, 48f, 16f, 8f, Ink.Skeleton),
        Bar(206f, 14f, 16f, 16f, 8f, Ink.Skeleton),
        Bar(255f, 14f, 48f, 16f, 8f, Ink.Status),
    ) + listOf(54f, 107f, 160f, 213f).flatMap { y ->
        listOf(
            Bar(20f, y, 209f, 47f, 8f, Ink.Panel),
            Bar(20f, y, 52f, 47f, 8f, Ink.Skeleton),
            Bar(46f, y, 26f, 47f, 0f, Ink.Skeleton),
            Bar(85f, y + 11f, 75f, 10f, 5f, Ink.Border),
            Bar(85f, y + 28f, 50f, 8f, 4f, Ink.Skeleton),
        )
    }
    override val posRadius = 13f
    override val posInOverview = Rect(89f, 72f, 286f, 223.8f)

    override val recentsPitch = 208f
    override val browserCard = listOf<Mark>(
        Bar(0f, 0f, 197f, 151.8f, 13f, Ink.BrowserCard),
        Bar(10f, 10f, 13f, 13f, 3f, Ink.BrowserDetail),
        Glyph(12f, 12f, 9f, Icon.Search, Ink.BrowserGlyph),
        Bar(30f, 12f, 157f, 9f, 4.5f, Ink.BrowserDetail),
        Bar(10f, 34f, 177f, 4f, 2f, Ink.BrowserDetail),
        Bar(10f, 46f, 140f, 4f, 2f, Ink.BrowserDetail),
        Bar(10f, 58f, 165f, 4f, 2f, Ink.BrowserDetail),
        Bar(10f, 74f, 177f, 58f, 6f, Ink.BrowserDetail),
    )
    override val settingsIcon = listOf<Mark>(
        Bar(170f, 25f, 35f, 35f, 8.75f, Ink.Strong),
        Glyph(177.5f, 32.5f, 20f, Icon.Gear, Ink.OnWallpaper),
    )
    override val appIcon = listOf<Mark>(
        Bar(170f, 25f, 35f, 35f, 8.75f, Ink.Primary),
        Word(187.5f, 34.45f, Copy.Brand, 12.95f, FontWeight.Bold, Ink.OnPrimary, isCentered = true),
    )
    override val navigationButtons = listOf<Mark>(
        Glyph(119f, 263f, 15f, Icon.Back, Ink.Text),
        Ring(187f, 270f, 4.75f, Ink.Text, 1.5f),
        Outline(240f, 265f, 10f, 10f, 2f, Ink.Text, 1.5f),
    )
    override val gestureHandle = listOf<Mark>(Bar(156f, 268f, 63f, 4f, 2f, Ink.OnWallpaper))

    override val menuPanel = Bar(157f, 61f, 168f, 142f, 13f, Ink.Panel)
    override val menu = listOf<Mark>(
        Bar(164f, 67f, 168f, 142f, 13f, Ink.Shade),
        menuPanel,
        Outline(157f, 61f, 168f, 142f, 13f, Ink.Border),
        Glyph(170f, 77f, 16f, Icon.Info, Ink.SecondaryText),
        Word(197f, 77f, Copy.AppInfo, 12f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 116),
        Glyph(170f, 111f, 16f, Icon.SplitScreen, Ink.SecondaryText),
        Word(197f, 112f, Copy.SplitScreen, 12f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 116),
    )
    override val pinHighlight = listOf<Mark>(
        Bar(163f, 142f, 156f, 46f, 10f, Ink.Raised),
        Outline(163f, 142f, 156f, 46f, 10f, Ink.Focus, 1.2f),
    )
    override val pinRow = listOf<Mark>(
        Glyph(172f, 156f, 18f, Icon.Pin, Ink.Focus),
        Word(198f, 158f, Copy.Pin, 14f, FontWeight.Bold, Ink.Text, maxWidth = 109),
    )

    override val restPoint = Offset(340f, 258f)
    override val searchFieldTarget = Offset(187.5f, 82f)
    override val resultTarget = Offset(187.5f, 163f)
    override val appPinningRowTarget = Offset(187.5f, 254f)
    override val toggleTarget = Offset(325f, 128.5f)
    override val recentsTarget = Offset(245f, 270f)
    override val swipeStart = Offset(150f, 150f)
    override val swipeEnd = Offset(306f, 150f)
    override val appIconTarget = Offset(187.5f, 42.5f)
    override val pinTarget = Offset(241f, 165f)
}

private data object PhoneLayout : Layout() {
    override val artboard = Size(184f, 345f)
    override val radius = 28f
    override val touchRadius = 8.5f
    override val appIconTouchRadius = 18.75f

    override val settingsTitle = listOf<Mark>(
        Word(13f, 38f, Copy.Settings, 18f, FontWeight.Bold, Ink.Text, maxWidth = 159),
    )
    override val searchField = listOf<Mark>(
        Bar(12f, 68f, 160f, 32f, 16f, Ink.Panel),
        Outline(12f, 68f, 160f, 32f, 16f, Ink.Border),
        Glyph(21f, 78f, 12f, Icon.Search, Ink.Focus),
    )
    override val searchFocus = listOf<Mark>(Outline(12f, 68f, 160f, 32f, 16f, Ink.Focus, 1.4f))
    override val searchPlaceholder = listOf<Mark>(Bar(42f, 82f, 60f, 4f, 2f, Ink.Strong))
    override val query = Word(42f, 76f, Copy.AppPinning, 12f, FontWeight.Medium, Ink.Text, maxWidth = 118)
    override val caret = Bar(42f, 77f, 1.5f, 13f, 0.75f, Ink.Focus)

    private val settingsRows = listOf(112f to 87f, 155f to 71f, 198f to 96f, 241f to 64f, 284f to 80f, 327f to 90f)
    override val settingsList = settingsRows.flatMap { (y, width) ->
        listOf<Mark>(
            Bar(12f, y, 160f, 35f, 8f, Ink.Panel),
            Bar(24f, y + 10f, width, 5f, 2.5f, Ink.Skeleton),
            Bar(24f, y + 22f, width * 0.7f, 4f, 2f, Ink.Skeleton),
        )
    }
    override val results = listOf<Mark>(
        Word(16f, 109f, Copy.SearchResults, 10f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 156),
        Bar(12f, 129f, 160f, 43f, 10f, Ink.Raised),
        Bar(20f, 138f, 24f, 24f, 7f, Ink.Primary),
        Glyph(25f, 143f, 14f, Icon.Shield, Ink.OnPrimary),
        Word(51f, 139f, Copy.AppPinning, 11f, FontWeight.Bold, Ink.Text, maxWidth = 97),
        Word(51f, 154f, Copy.MoreSecurity, 9f, FontWeight.Normal, Ink.SecondaryText, maxWidth = 97),
        Glyph(152f, 145f, 11f, Icon.Chevron, Ink.Focus),
        Bar(12f, 184f, 160f, 35f, 8f, Ink.Panel),
        Bar(24f, 194f, 87f, 5f, 2.5f, Ink.Skeleton),
        Bar(24f, 206f, 57f, 4f, 2f, Ink.Skeleton),
        Bar(12f, 227f, 160f, 35f, 8f, Ink.Panel),
        Bar(24f, 237f, 71f, 5f, 2.5f, Ink.Skeleton),
        Bar(24f, 249f, 69f, 4f, 2f, Ink.Skeleton),
        Bar(12f, 270f, 160f, 35f, 8f, Ink.Panel),
        Bar(24f, 280f, 80f, 5f, 2.5f, Ink.Skeleton),
        Bar(24f, 292f, 60f, 4f, 2f, Ink.Skeleton),
        Bar(12f, 313f, 160f, 35f, 8f, Ink.Panel),
        Bar(24f, 323f, 66f, 5f, 2.5f, Ink.Skeleton),
        Bar(24f, 335f, 84f, 4f, 2f, Ink.Skeleton),
    )
    override val resultHighlight = listOf<Mark>(Outline(12f, 129f, 160f, 43f, 10f, Ink.Focus))

    override val securityHeader = listOf<Mark>(
        Glyph(14f, 35f, 13f, Icon.Back, Ink.SecondaryText),
        Word(13f, 60f, Copy.MoreSecurity, 14f, FontWeight.Bold, Ink.Text, maxWidth = 159),
    )
    override val securityListTop = 86f
    override val securityScroll = 102f
    private val securityRows =
        listOf(92f to 74f, 135f to 98f, 178f to 62f, 221f to 88f, 264f to 70f, 307f to 94f, 350f to 80f)
    override val securityList = securityRows.flatMap { (y, width) ->
        listOf<Mark>(
            Bar(12f, y, 160f, 35f, 8f, Ink.Panel),
            Bar(22f, y + 10f, width, 5f, 2.5f, Ink.Skeleton),
            Bar(22f, y + 22f, width * 0.6f, 4f, 2f, Ink.Skeleton),
        )
    } + Bar(12f, 393f, 160f, 42f, 8f, Ink.Panel)
    override val appPinningRowBlink = listOf<Mark>(Bar(12f, 393f, 160f, 42f, 8f, Ink.Raised))
    override val appPinningRow = listOf<Mark>(
        Word(22f, 400f, Copy.AppPinning, 11f, FontWeight.Bold, Ink.Text, maxWidth = 140),
        Word(22f, 416f, Copy.Off, 9f, FontWeight.Normal, Ink.SecondaryText, maxWidth = 140),
    )

    override val switchTrack = Bar(127.5f, 111f, 31.875f, 17f, 8.5f, Ink.Track)
    override val switchState = Word(20f, 119f, Copy.On, 10f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 101)
    override val appPinningPage = listOf<Mark>(
        Bar(0f, 0f, 184f, 345f, 0f, Ink.Surface),
        Glyph(14f, 35f, 13f, Icon.Back, Ink.SecondaryText),
        Word(13f, 60f, Copy.AppPinning, 17f, FontWeight.Bold, Ink.Text, maxWidth = 159),
        Bar(12f, 93f, 160f, 50f, 10f, Ink.Panel),
        Word(20f, 101f, Copy.UseAppPinning, 11f, FontWeight.Bold, Ink.Text, maxWidth = 101),
        switchTrack,
        Bar(12f, 156f, 160f, 36f, 8f, Ink.Panel),
        Bar(22f, 167f, 74f, 5f, 2.5f, Ink.Skeleton),
        Bar(22f, 180f, 98f, 4f, 2f, Ink.Skeleton),
        Glyph(16f, 206f, 13f, Icon.Info, Ink.SecondaryText),
        Bar(37f, 210f, 113f, 5f, 2.5f, Ink.Skeleton),
        Bar(37f, 224f, 83f, 5f, 2.5f, Ink.Skeleton),
    )
    override val settingHighlight = listOf<Mark>(Outline(12f, 93f, 160f, 50f, 10f, Ink.Focus))

    override val posApp = listOf<Mark>(
        Bar(12f, 16f, 40f, 14f, 7f, Ink.Status),
        Bar(57f, 16f, 40f, 14f, 7f, Ink.Skeleton),
        Bar(138f, 16f, 14f, 14f, 7f, Ink.Skeleton),
        Bar(158f, 16f, 14f, 14f, 7f, Ink.Skeleton),
    ) + listOf(46f, 96f, 146f, 196f, 246f, 296f).flatMap { y ->
        listOf(
            Bar(12f, y, 160f, 42f, 8f, Ink.Panel),
            Bar(12f, y, 46f, 42f, 8f, Ink.Skeleton),
            Bar(35f, y, 23f, 42f, 0f, Ink.Skeleton),
            Bar(70f, y + 10f, 62f, 9f, 4.5f, Ink.Border),
            Bar(70f, y + 25f, 42f, 7f, 3.5f, Ink.Skeleton),
        )
    }
    override val posRadius = 9f
    override val posInOverview = Rect(43f, 84f, 141f, 267.75f)

    override val recentsPitch = 104f
    override val browserCard = listOf<Mark>(
        Bar(0f, 0f, 98f, 183.75f, 9f, Ink.BrowserCard),
        Bar(8f, 10f, 13f, 13f, 3f, Ink.BrowserDetail),
        Glyph(10f, 12f, 9f, Icon.Search, Ink.BrowserGlyph),
        Bar(26f, 12f, 64f, 9f, 4.5f, Ink.BrowserDetail),
        Bar(8f, 34f, 82f, 4f, 2f, Ink.BrowserDetail),
        Bar(8f, 46f, 66f, 4f, 2f, Ink.BrowserDetail),
        Bar(8f, 58f, 76f, 4f, 2f, Ink.BrowserDetail),
        Bar(8f, 74f, 82f, 70f, 6f, Ink.BrowserDetail),
    )
    override val settingsIcon = listOf<Mark>(
        Bar(78f, 46f, 28f, 28f, 7f, Ink.Strong),
        Glyph(84f, 52f, 16f, Icon.Gear, Ink.OnWallpaper),
    )
    override val appIcon = listOf<Mark>(
        Bar(78f, 46f, 28f, 28f, 7f, Ink.Primary),
        Word(92f, 53.56f, Copy.Brand, 10.36f, FontWeight.Bold, Ink.OnPrimary, isCentered = true),
    )
    override val navigationButtons = listOf<Mark>(
        Glyph(42f, 322f, 12f, Icon.Back, Ink.Text),
        Ring(92f, 328f, 3.4f, Ink.Text, 1.3f),
        Outline(133f, 324f, 8f, 8f, 1.5f, Ink.Text, 1.3f),
    )
    override val gestureHandle = listOf<Mark>(Bar(66f, 328f, 52f, 3f, 1.5f, Ink.OnWallpaper))

    override val menuPanel = Bar(31f, 91f, 128f, 114f, 11f, Ink.Panel)
    override val menu = listOf<Mark>(
        Bar(36f, 96f, 128f, 114f, 11f, Ink.Shade),
        menuPanel,
        Outline(31f, 91f, 128f, 114f, 11f, Ink.Border),
        Glyph(42f, 104f, 13f, Icon.Info, Ink.SecondaryText),
        Word(61f, 104f, Copy.AppInfo, 11f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 86),
        Glyph(42f, 132f, 13f, Icon.SplitScreen, Ink.SecondaryText),
        Word(61f, 131f, Copy.SplitScreen, 11f, FontWeight.Medium, Ink.SecondaryText, maxWidth = 86),
    )
    override val pinHighlight = listOf<Mark>(
        Bar(37f, 154f, 116f, 41f, 8f, Ink.Raised),
        Outline(37f, 154f, 116f, 41f, 8f, Ink.Focus, 1.2f),
    )
    override val pinRow = listOf<Mark>(
        Glyph(44f, 167f, 15f, Icon.Pin, Ink.Focus),
        Word(65f, 168f, Copy.Pin, 13f, FontWeight.Bold, Ink.Text, maxWidth = 82),
    )

    override val restPoint = Offset(156f, 318f)
    override val searchFieldTarget = Offset(92f, 84f)
    override val resultTarget = Offset(92f, 150.5f)
    override val appPinningRowTarget = Offset(92f, 312f)
    override val toggleTarget = Offset(150.9f, 119.5f)
    override val recentsTarget = Offset(137f, 328f)
    override val swipeStart = Offset(76f, 176f)
    override val swipeEnd = Offset(154f, 176f)
    override val appIconTarget = Offset(92f, 60f)
    override val pinTarget = Offset(95f, 174.5f)
}

@WooPosPreview
@Composable
fun WooPosAppPinningIllustrationFramesPreview() {
    WooPosTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceBright) {
            Column(
                modifier = Modifier.padding(WooPosSpacing.Medium.value),
                verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            ) {
                listOf(TabletLayout, PhoneLayout).forEach { layout ->
                    Row(horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value)) {
                        Frame.entries.forEach { frame ->
                            AppPinningIllustrationCanvas(
                                state = remember { AppPinningIllustrationState(frame, layout) },
                                layout = layout,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}
