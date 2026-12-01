package com.woocommerce.android.ui.woopos.settings.details.security.apppinning

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosBackButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosCloseButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosDialogWrapper
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosPhoneModalStyle
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import kotlin.math.abs

/** Shows the guide while [slide] is set. Closing, skipping or finishing it leaves the saved PINs as they are. */
@Composable
fun WooPosAppPinningGuideDialog(
    slide: WooPosAppPinningGuideSlide?,
    onSlideChange: (WooPosAppPinningGuideSlide) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val title = stringResource(R.string.woopos_security_set_up_app_pinning)
    val isPhone = currentWooPosBreakpoint() == WooPosBreakpoint.Phone
    // The closing animation keeps showing the last slide after the state clears it.
    var shownSlide by remember { mutableStateOf(WooPosAppPinningGuideSlide.SEARCH_SETTINGS) }
    if (slide != null) shownSlide = slide
    WooPosDialogWrapper(
        modifier = Modifier.widthIn(max = GUIDE_MAX_WIDTH),
        widthFraction = 1f,
        isVisible = slide != null,
        dialogBackgroundContentDescription = title,
        phoneStyle = WooPosPhoneModalStyle.FullScreen(title),
        // The full-screen modal of phones has its own title and close button.
        onCloseClick = onDismissRequest.takeIf { isPhone },
        onDismissRequest = onDismissRequest,
    ) {
        GuideContent(
            slide = shownSlide,
            title = title,
            isPhone = isPhone,
            onSlideChange = { if (slide != null) onSlideChange(it) },
            onClose = onDismissRequest,
        )
    }
}

@Composable
private fun GuideContent(
    slide: WooPosAppPinningGuideSlide,
    title: String,
    isPhone: Boolean,
    onSlideChange: (WooPosAppPinningGuideSlide) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // Spacing tokens are halved on phones, so a larger one keeps the same room around the page dots there.
    val slideSpacing = if (isPhone) WooPosSpacing.Huge.value else WooPosSpacing.XXLarge.value
    Column(
        modifier = if (isPhone) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Large.value),
    ) {
        if (!isPhone) GuideHeader(title, onClose)
        Column(
            modifier = Modifier
                .weight(1f, fill = isPhone)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .swipeBetween(slide, onSlideChange),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(slideSpacing, Alignment.CenterVertically),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SlideArrow(target = slide.previous, isForward = false, onSlideChange = onSlideChange)
                WooPosAppPinningIllustration(
                    slide = slide,
                    isPhone = isPhone,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = if (isPhone) PHONE_ILLUSTRATION_MAX_WIDTH else TABLET_ILLUSTRATION_MAX_WIDTH),
                )
                SlideArrow(target = slide.next, isForward = true, onSlideChange = onSlideChange)
            }
            PageIndicator(slide)
            SlideCaption(slide)
        }
        if (slide.next == null) {
            WooPosButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.done),
                onClick = onClose,
            )
        } else {
            WooPosOutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.woopos_app_pinning_guide_open_settings),
                onClick = { context.openDeviceSettings() },
            )
        }
    }
}

/** Swiping toward the start of the reading direction shows the next slide, as on a page. */
@Composable
private fun Modifier.swipeBetween(
    slide: WooPosAppPinningGuideSlide,
    onSlideChange: (WooPosAppPinningGuideSlide) -> Unit,
): Modifier {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSlide by rememberUpdatedState(slide)
    val showSlide by rememberUpdatedState(onSlideChange)
    return pointerInput(isRtl) {
        val threshold = SWIPE_DISTANCE.toPx()
        var travel = 0f
        detectHorizontalDragGestures(
            onDragStart = { travel = 0f },
            onDragEnd = {
                if (abs(travel) >= threshold) {
                    val movesForward = (travel < 0) != isRtl
                    (if (movesForward) currentSlide.next else currentSlide.previous)?.let(showSlide)
                }
            },
        ) { _, dragAmount -> travel += dragAmount }
    }
}

/** Settings opens in its own task, so Recents can show POS as a separate app to pin. */
private fun Context.openDeviceSettings() {
    val opened = try {
        startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
    if (!opened) Toast.makeText(this, R.string.woopos_app_pinning_guide_settings_unavailable, Toast.LENGTH_LONG).show()
}

@Composable
private fun GuideHeader(title: String, onClose: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        WooPosText(
            text = title,
            style = WooPosTypography.Heading,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = WooPosSpacing.XXXLarge.value)
                .semantics { heading() },
        )
        WooPosCloseButton(
            contentDescription = stringResource(R.string.close),
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

/** Both arrows always take their place, so the illustration stays where it is on the first and last slides. */
@Composable
private fun SlideArrow(
    target: WooPosAppPinningGuideSlide?,
    isForward: Boolean,
    onSlideChange: (WooPosAppPinningGuideSlide) -> Unit,
) {
    val label = if (isForward) R.string.woopos_app_pinning_guide_next else R.string.woopos_app_pinning_guide_previous
    WooPosBackButton(
        modifier = if (target != null) Modifier else Modifier.alpha(0f).clearAndSetSemantics { },
        contentDescription = stringResource(label),
        iconModifier = Modifier
            .size(WooPosIconSize.Small.value)
            .rotate(if (isForward) HALF_TURN_DEGREES else 0f),
        enabled = target != null,
        onClick = { target?.let(onSlideChange) },
    )
}

@Composable
private fun PageIndicator(slide: WooPosAppPinningGuideSlide) {
    val slides = WooPosAppPinningGuideSlide.entries
    val step = stringResource(R.string.woopos_app_pinning_guide_step, slide.ordinal + 1, slides.size)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = step },
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slides.forEach { page ->
            val isCurrent = page == slide
            val width by animateDpAsState(if (isCurrent) CURRENT_DOT_WIDTH else DOT_SIZE, label = "pageDot")
            Box(
                Modifier
                    .width(width)
                    .height(DOT_SIZE)
                    .then(
                        if (isCurrent) {
                            Modifier.background(WooPosTheme.colors.onSurfaceVariantHighest, CircleShape)
                        } else {
                            Modifier.border(DOT_BORDER, WooPosTheme.colors.outline, CircleShape)
                        }
                    )
            )
        }
    }
}

/** Every caption takes its place, so the guide keeps its height between slides. */
@Composable
private fun SlideCaption(slide: WooPosAppPinningGuideSlide) {
    Box(contentAlignment = Alignment.Center) {
        WooPosAppPinningGuideSlide.entries.forEach { page ->
            WooPosText(
                text = stringResource(page.caption),
                style = WooPosTypography.BodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = if (page == slide) Modifier else Modifier.alpha(0f).clearAndSetSemantics { },
            )
        }
    }
}

private val WooPosAppPinningGuideSlide.caption: Int
    @StringRes get() = when (this) {
        WooPosAppPinningGuideSlide.SEARCH_SETTINGS -> R.string.woopos_app_pinning_guide_search_caption
        WooPosAppPinningGuideSlide.TURN_ON -> R.string.woopos_app_pinning_guide_turn_on_caption
        WooPosAppPinningGuideSlide.PIN_APP -> R.string.woopos_app_pinning_guide_pin_caption
    }

private const val HALF_TURN_DEGREES = 180f
private val GUIDE_MAX_WIDTH = 720.dp
private val TABLET_ILLUSTRATION_MAX_WIDTH = 336.dp
private val PHONE_ILLUSTRATION_MAX_WIDTH = 200.dp
private val SWIPE_DISTANCE = 24.dp

private val DOT_SIZE = 8.dp
private val CURRENT_DOT_WIDTH = 40.dp
private val DOT_BORDER = 1.dp

@WooPosPreview
@Composable
fun WooPosAppPinningGuideDialogPreview() {
    WooPosTheme {
        WooPosAppPinningGuideDialog(
            slide = WooPosAppPinningGuideSlide.TURN_ON,
            onSlideChange = {},
            onDismissRequest = {},
        )
    }
}
