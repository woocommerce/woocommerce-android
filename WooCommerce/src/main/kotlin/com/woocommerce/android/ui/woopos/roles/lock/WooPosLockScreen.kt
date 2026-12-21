package com.woocommerce.android.ui.woopos.roles.lock

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosLoadingScreen
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.pin.PIN_PAD_PHONE_KEY_SIZE
import com.woocommerce.android.ui.woopos.common.pin.PIN_PAD_TABLET_KEY_SIZE
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINEntryFeedback
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPad
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPadLayout
import com.woocommerce.android.ui.woopos.common.pin.WooPosPINPadStyle
import com.woocommerce.android.ui.woopos.common.pin.measureWooPosPINStatusHeight
import com.woocommerce.android.ui.woopos.roles.pin.WooPosPINEntryStatus
import com.woocommerce.android.ui.woopos.root.WooPosActivity

@Composable
fun WooPosLockScreenDialog(
    state: WooPosLockScreenState,
    modifier: Modifier = Modifier,
    animateIntro: Boolean = true,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
) {
    if (state.isLocked) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            val transition = (LocalActivity.current as? WooPosActivity)?.lockTransition
            DisposableEffect(window, transition) {
                val decor = window?.decorView
                if (decor != null) transition?.attach(decor)
                onDispose { if (decor != null) transition?.detach(decor) }
            }
            SideEffect {
                window?.setWindowAnimations(0)
                window?.setDimAmount(0f)
            }
            WooPosLockScreen(
                state = state,
                onUIEvent = onUIEvent,
                modifier = modifier,
                animateIntro = remember { animateIntro },
            )
        }
    }
}

@Composable
fun WooPosLockScreen(
    state: WooPosLockScreenState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
    modifier: Modifier = Modifier,
    animateIntro: Boolean = true,
) {
    if (state.status == WooPosPINEntryStatus.Initializing) {
        WooPosLoadingScreen(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surface)
                .safeDrawingPadding(),
        )
    } else {
        val keyFilter = remember { WooPosLockKeyFilter() }
        UnfocusedTypingEffect(keyFilter)
        Box(
            modifier = modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyFilter.onKeyEvent(it.nativeKeyEvent) }
                .background(MaterialTheme.colorScheme.surfaceBright),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                LockContent(state, onUIEvent, animateIntro)
            }
            WooPosForgotPINDialog(state.forgotPIN, onUIEvent)
        }
    }
}

// Compose sends no key events to the lock while nothing has focus, for example after a wrong PIN.
@Composable
private fun UnfocusedTypingEffect(keyFilter: WooPosLockKeyFilter) {
    val view = LocalView.current
    DisposableEffect(view, keyFilter) {
        val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            keyFilter.onUnhandledKeyEvent(event)
        }
        ViewCompat.addOnUnhandledKeyEventListener(view, listener)
        onDispose { ViewCompat.removeOnUnhandledKeyEventListener(view, listener) }
    }
}

@Composable
private fun BoxWithConstraintsScope.LockContent(
    state: WooPosLockScreenState,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
    animateIntro: Boolean,
) {
    val isCompactHeight = maxHeight < COMPACT_HEIGHT
    val metrics = lockMetrics(isCompactHeight)
    val layout = calculateLockLayout(metrics, isCompactHeight)
    val intro = rememberLockIntro(animates = animateIntro && layout.showsIllustration)
    val showsBlockedPINPad = state.isLocked && state.status.showsBlockedPINPad
    val contentModifier = Modifier.graphicsLayer {
        alpha = intro.contentAlpha
        translationY = intro.travel().y
    }

    val title = stringResource(R.string.woopos_lock_enter_pin)
    val forgotPINEnabled = !intro.isActive && state.canUseForgotPIN
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { intro.animation.viewport = it }
            .then(if (intro.isActive) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(horizontal = metrics.horizontalPadding, vertical = layout.verticalPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WooPosPINPadLayout(
                preferredKeySize = metrics.preferredKeySize,
                preferredSpacing = metrics.sectionSpacing,
                modifier = Modifier.weight(1f, fill = false),
                messageHeight = { _, spacing -> layout.messageHeight(spacing, metrics.illustrationSize) },
                message = { spacing ->
                    val statusHeight = min(layout.statusHeight, maxHeight)
                    val overflows = layout.messageHeight(spacing, metrics.illustrationSize) > maxHeight
                    val messageScroll = if (overflows) {
                        val scroll = rememberScrollState()
                        LaunchedEffect(state.enteredDigits, state.status::class) { scroll.scrollTo(0) }
                        Modifier.verticalScroll(scroll, reverseScrolling = true)
                    } else {
                        Modifier
                    }
                    Column(
                        Modifier.widthIn(max = metrics.contentMaxWidth).then(messageScroll),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing),
                    ) {
                        if (layout.showsIllustration) {
                            Box(
                                Modifier.size(metrics.illustrationSize)
                                    .onGloballyPositioned { intro.animation.slot = it },
                            )
                        }
                        WooPosText(
                            text = title,
                            style = WooPosTypography.BodyXLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = contentModifier.semantics { heading() },
                        )
                        Box(contentModifier) {
                            WooPosPINEntryFeedback(state.status, state.enteredDigits, statusHeight)
                        }
                    }
                },
                keypad = { keySize ->
                    LockKeypad(
                        state = state,
                        enabled = state.canEnterPIN && !intro.isActive,
                        blocked = showsBlockedPINPad,
                        keySize = keySize,
                        onUIEvent = onUIEvent,
                        modifier = contentModifier,
                    )
                },
            )
            if (!layout.showsFooterBesideKeypad) {
                ForgotPINButton(
                    enabled = forgotPINEnabled,
                    onClick = { onUIEvent(WooPosLockScreenUIEvent.ForgotPINTapped) },
                    modifier = contentModifier.padding(top = metrics.footerSpacing),
                )
            }
        }
        if (layout.showsFooterBesideKeypad) {
            ForgotPINButton(
                enabled = forgotPINEnabled,
                onClick = { onUIEvent(WooPosLockScreenUIEvent.ForgotPINTapped) },
                modifier = contentModifier.align(Alignment.BottomEnd)
                    .padding(end = metrics.horizontalPadding, bottom = layout.verticalPadding),
            )
        }
        if (layout.showsIllustration) {
            Box(
                Modifier.size(metrics.illustrationSize).graphicsLayer {
                    val position = intro.illustrationPosition()
                    alpha = if (position == null) 0f else 1f
                    translationX = position?.x ?: 0f
                    translationY = position?.y ?: 0f
                },
                contentAlignment = Alignment.Center,
            ) {
                LockIllustration(shackleAngle = { intro.shackleAngle })
            }
        }
    }
}

@Composable
private fun lockMetrics(isCompactHeight: Boolean) = WooPosLockScreenLayout.Metrics(
    contentMaxWidth = if (isCompactHeight) Dp.Infinity else CONTENT_MAX_WIDTH,
    footerSpacing = if (isCompactHeight) WooPosSpacing.None.value else WooPosSpacing.XLarge.value,
    horizontalPadding = if (isCompactHeight) WooPosSpacing.Small.value else WooPosSpacing.XXLarge.value,
    verticalPadding = if (isCompactHeight) WooPosSpacing.Small.value else WooPosSpacing.XXLarge.value,
    reducedVerticalPadding = if (isCompactHeight) WooPosSpacing.Small.value else WooPosSpacing.Medium.value,
    sectionSpacing = if (isCompactHeight) WooPosSpacing.Medium.value else WooPosSpacing.XLarge.value,
    keySpacing = WooPosSpacing.Small.value,
    illustrationSize = ILLUSTRATION_SIZE,
    preferredKeySize = if (currentWooPosBreakpoint() == WooPosBreakpoint.Phone) {
        PIN_PAD_PHONE_KEY_SIZE
    } else {
        PIN_PAD_TABLET_KEY_SIZE
    },
)

@Composable
private fun BoxWithConstraintsScope.calculateLockLayout(
    metrics: WooPosLockScreenLayout.Metrics,
    isCompactHeight: Boolean,
): WooPosLockScreenLayout {
    val density = LocalDensity.current
    val title = stringResource(R.string.woopos_lock_enter_pin)
    val titleStyle = WooPosTypography.BodyXLarge.style.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val contentWidth = maxWidth - metrics.horizontalPadding * 2
    val textWidth = min(metrics.contentMaxWidth, contentWidth)
    val textConstraints = Constraints(maxWidth = with(density) { textWidth.roundToPx() }.coerceAtLeast(0))
    val titleHeight = with(density) {
        textMeasurer.measure(title, titleStyle, constraints = textConstraints).size.height.toDp()
    }
    // Reserves the longest status message so the keys keep their size when it replaces the dots.
    val statusHeight = measureWooPosPINStatusHeight(textMeasurer, textConstraints.maxWidth, STATUS_ROW_HEIGHT)
    val footerSize = with(density) {
        val horizontalPadding = WooPosSpacing.Small.value * 2
        val labelSize = textMeasurer.measure(
            stringResource(R.string.woopos_lock_forgot_pin),
            FORGOT_PIN_STYLE.style.copy(fontWeight = FontWeight.Normal),
            constraints = Constraints(maxWidth = (contentWidth - horizontalPadding).roundToPx().coerceAtLeast(0)),
        ).size
        DpSize(
            width = max(ButtonDefaults.MinWidth, labelSize.width.toDp() + horizontalPadding),
            height = metrics.footerSpacing + max(FORGOT_PIN_MIN_HEIGHT, labelSize.height.toDp()),
        )
    }
    return WooPosLockScreenLayout.calculate(
        viewport = DpSize(maxWidth, maxHeight),
        titleHeight = titleHeight,
        statusHeight = statusHeight,
        footerSize = footerSize,
        isCompactHeight = isCompactHeight,
        metrics = metrics,
    )
}

@Composable
private fun LockKeypad(
    state: WooPosLockScreenState,
    enabled: Boolean,
    blocked: Boolean,
    keySize: Dp,
    onUIEvent: (WooPosLockScreenUIEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.status == WooPosPINEntryStatus.StorageUnavailable) {
        val isDialogHidden = state.forgotPIN == WooPosForgotPINState.HIDDEN
        WooPosButton(
            modifier = modifier,
            text = stringResource(R.string.retry),
            state = if (isDialogHidden) WooPosButtonState.ENABLED else WooPosButtonState.DISABLED,
        ) {
            onUIEvent(WooPosLockScreenUIEvent.RetryStorage)
        }
    } else {
        WooPosPINPad(
            enteredDigits = state.enteredDigits,
            enabled = enabled,
            onDigit = { onUIEvent(WooPosLockScreenUIEvent.DigitTapped(it)) },
            onDelete = { onUIEvent(WooPosLockScreenUIEvent.DeleteTapped) },
            keySize = keySize,
            style = if (blocked) WooPosPINPadStyle.BLOCKED else WooPosPINPadStyle.STANDARD,
            modifier = modifier,
        )
    }
}

@Composable
private fun ForgotPINButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = WooPosSpacing.Small.value),
        modifier = modifier.heightIn(min = FORGOT_PIN_MIN_HEIGHT),
    ) {
        WooPosText(
            text = stringResource(R.string.woopos_lock_forgot_pin),
            style = FORGOT_PIN_STYLE,
            color = WooPosTheme.colors.onSurfaceVariantHighest,
            fontWeight = FontWeight.Normal,
            textDecoration = TextDecoration.Underline,
            textAlign = TextAlign.Center,
        )
    }
}

@Stable
private class WooPosLockIntroAnimation {
    val shackle = Animatable(LOCK_OPEN_ANGLE)
    val reveal = Animatable(0f)
    var viewport: LayoutCoordinates? by mutableStateOf(null)
    var slot: LayoutCoordinates? by mutableStateOf(null)
}

private class WooPosLockIntro(val isActive: Boolean, val animation: WooPosLockIntroAnimation) {
    val shackleAngle: Float get() = if (isActive) animation.shackle.value else 0f
    val contentAlpha: Float get() = if (isActive) animation.reveal.value else 1f

    fun travel(): Offset = if (isActive) (slotTravel() ?: Offset.Zero) * (1f - animation.reveal.value) else Offset.Zero

    fun illustrationPosition(): Offset? {
        val viewport = animation.viewport?.takeIf { it.isAttached } ?: return null
        val slot = animation.slot?.takeIf { it.isAttached } ?: return null
        return viewport.localPositionOf(slot, Offset.Zero) + travel()
    }

    private fun slotTravel(): Offset? {
        val viewport = animation.viewport?.takeIf { it.isAttached } ?: return null
        val slot = animation.slot?.takeIf { it.isAttached } ?: return null
        val viewportCenter = Offset(viewport.size.width / 2f, viewport.size.height / 2f)
        return viewportCenter - viewport.localPositionOf(slot, Offset(slot.size.width / 2f, slot.size.height / 2f))
    }
}

private enum class WooPosLockIntroProgress { PENDING, RUNNING, DONE }

@Composable
private fun rememberLockIntro(animates: Boolean): WooPosLockIntro {
    val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val canAnimate = animates && !LocalInspectionMode.current && motionScale > 0f
    var progress by rememberSaveable {
        mutableStateOf(if (canAnimate) WooPosLockIntroProgress.PENDING else WooPosLockIntroProgress.DONE)
    }
    // A recreated screen, for example after rotation, does not replay an interrupted intro.
    val wasInterrupted = remember { progress == WooPosLockIntroProgress.RUNNING }
    val isActive = canAnimate && !wasInterrupted && progress != WooPosLockIntroProgress.DONE
    SideEffect { if (!isActive) progress = WooPosLockIntroProgress.DONE }
    val animation = remember { WooPosLockIntroAnimation() }
    LaunchedEffect(isActive) {
        if (!isActive) return@LaunchedEffect
        progress = WooPosLockIntroProgress.RUNNING
        animation.shackle.animateTo(0f, tween(INTRO_CLOSE_MILLIS, delayMillis = INTRO_HOLD_MILLIS))
        animation.reveal.animateTo(1f, tween(INTRO_REVEAL_MILLIS, easing = FastOutSlowInEasing))
        progress = WooPosLockIntroProgress.DONE
    }
    return remember(isActive) { WooPosLockIntro(isActive, animation) }
}

@Composable
private fun LockIllustration(shackleAngle: () -> Float, modifier: Modifier = Modifier) {
    Box(modifier.size(LOCK_ARTWORK_WIDTH, LOCK_ARTWORK_HEIGHT)) {
        Image(
            painter = painterResource(R.drawable.woopos_lock_shackle),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = shackleAngle()
                    transformOrigin = LOCK_HINGE
                },
        )
        Image(
            painter = painterResource(R.drawable.woopos_lock_body),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@WooPosPreview
@Composable
fun WooPosLockScreenPreview() {
    WooPosTheme {
        WooPosLockScreen(state = WooPosLockScreenState(isLocked = true, enteredDigits = 2), onUIEvent = {})
    }
}

@WooPosPreview
@Composable
fun WooPosLockScreenIncorrectPreview() {
    WooPosTheme {
        WooPosLockScreen(
            state = WooPosLockScreenState(isLocked = true, status = WooPosPINEntryStatus.Incorrect),
            onUIEvent = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosLockScreenWaitPreview() {
    WooPosTheme {
        WooPosLockScreen(
            state = WooPosLockScreenState(isLocked = true, status = WooPosPINEntryStatus.Wait(30)),
            onUIEvent = {},
        )
    }
}

@WooPosPreview
@Composable
fun WooPosLockScreenUnavailablePreview() {
    WooPosTheme {
        WooPosLockScreen(
            state = WooPosLockScreenState(isLocked = true, status = WooPosPINEntryStatus.StorageUnavailable),
            onUIEvent = {},
        )
    }
}

private const val INTRO_HOLD_MILLIS = 400
private const val INTRO_CLOSE_MILLIS = 200
private const val INTRO_REVEAL_MILLIS = 280
private const val LOCK_OPEN_ANGLE = 30f

private val LOCK_ARTWORK_WIDTH = 60.456.dp
private val LOCK_ARTWORK_HEIGHT = 80.dp
private val LOCK_HINGE = TransformOrigin(pivotFractionX = 45.7003f / 60.456f, pivotFractionY = 27.785f / 80f)
private val ILLUSTRATION_SIZE = 88.dp
private val CONTENT_MAX_WIDTH = 420.dp
private val COMPACT_HEIGHT = 480.dp
private val STATUS_ROW_HEIGHT = 24.dp
private val FORGOT_PIN_MIN_HEIGHT = 48.dp
private val FORGOT_PIN_STYLE = WooPosTypography.BodySmall
