package com.woocommerce.android.ui.woopos.home.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring.StiffnessMedium
import androidx.compose.animation.core.Spring.StiffnessMediumLow
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButtonState
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.component.wooPosPhoneBottomButtonPadding
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosComponentSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosCornerRadius
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.util.WooPosTestTags
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

@Composable
internal fun WooPosHomePhonePersistentButton(
    state: WooPosHomePhonePersistentButtonState,
    onOpenCartClick: () -> Unit,
    onCheckoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shownState by remember { mutableStateOf(state) }
    if (state != WooPosHomePhonePersistentButtonState.Hidden) shownState = state

    AnimatedVisibility(
        visible = state != WooPosHomePhonePersistentButtonState.Hidden,
        enter = slideInVertically(tween(300)) { it } + fadeIn(tween(300)),
        exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceBright,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = shownState,
                contentKey = { it::class },
                transitionSpec = { (fadeIn(tween()) togetherWith fadeOut(tween())).using(null) },
                label = "phone_cart_button",
            ) { shown ->
                val buttonModifier = Modifier
                    .fillMaxWidth()
                    .padding(top = WooPosSpacing.Medium.value)
                    .wooPosPhoneBottomButtonPadding()
                    .navigationBarsPadding()
                when (shown) {
                    is WooPosHomePhonePersistentButtonState.OpenCart -> WooPosPhoneCartButton(
                        itemCount = shown.itemCount,
                        onClick = onOpenCartClick,
                        modifier = buttonModifier,
                    )
                    is WooPosHomePhonePersistentButtonState.Checkout -> WooPosButton(
                        text = stringResource(R.string.woopos_checkout_button),
                        state = when (shown.isEnabled) {
                            true -> WooPosButtonState.ENABLED
                            false -> WooPosButtonState.DISABLED
                        },
                        onClick = onCheckoutClick,
                        modifier = buttonModifier.testTag(WooPosTestTags.CHECKOUT_BUTTON),
                    )
                    WooPosHomePhonePersistentButtonState.Hidden -> error("Unexpected hidden cart button")
                }
            }
        }
    }
}

@Suppress("WooPosDesignSystemButtonUsageRule")
@Composable
private fun WooPosPhoneCartButton(
    itemCount: Int,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scale = rememberItemAddedPulseScale(itemCount)
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(WooPosCornerRadius.Medium.value),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = WooPosSpacing.None.value,
            pressedElevation = WooPosSpacing.None.value,
            disabledElevation = WooPosSpacing.None.value,
            hoveredElevation = WooPosSpacing.None.value,
            focusedElevation = WooPosSpacing.None.value,
        ),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .heightIn(min = WooPosComponentSize.Small.value),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        ) {
            WooPosText(
                text = stringResource(R.string.woopos_cart_title),
                style = WooPosTypography.BodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            WooPosPhoneCartItemCountChip(itemCount = itemCount)
        }
    }
}

@Composable
private fun rememberItemAddedPulseScale(itemCount: Int): Animatable<Float, AnimationVector1D> {
    val scale = remember { Animatable(1f) }
    var previousItemCount by remember { mutableIntStateOf(itemCount) }
    LaunchedEffect(itemCount) {
        val wasItemAdded = itemCount > previousItemCount
        previousItemCount = itemCount
        when (wasItemAdded) {
            true -> {
                withTimeoutOrNull(ITEM_ADDED_PULSE_UP_MILLIS) {
                    scale.animateTo(ITEM_ADDED_PULSE_SCALE, spring(dampingRatio = 0.5f, stiffness = StiffnessMedium))
                }
                scale.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = StiffnessMediumLow))
            }
            false -> Unit
        }
    }
    return scale
}

@Composable
private fun WooPosPhoneCartItemCountChip(itemCount: Int) {
    AnimatedContent(
        targetState = itemCount,
        transitionSpec = {
            val direction = when (targetState > initialState) {
                true -> 1
                false -> -1
            }
            (slideInVertically { height -> direction * height } + fadeIn()) togetherWith
                (slideOutVertically { height -> -direction * height } + fadeOut())
        },
        contentAlignment = Alignment.Center,
        label = "phone_cart_item_count",
        modifier = Modifier
            .clip(CircleShape)
            .background(LocalContentColor.current.copy(alpha = CART_ITEM_COUNT_CHIP_ALPHA))
            .atLeastAsWideAsTall()
            .padding(horizontal = WooPosSpacing.Small.value, vertical = WooPosSpacing.XSmall.value),
    ) { count ->
        WooPosText(
            text = count.toString(),
            style = WooPosTypography.BodyLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

private fun Modifier.atLeastAsWideAsTall() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val width = max(placeable.width, placeable.height)
    layout(width, placeable.height) {
        placeable.placeRelative((width - placeable.width) / 2, 0)
    }
}

private const val CART_ITEM_COUNT_CHIP_ALPHA = 0.2f
private const val ITEM_ADDED_PULSE_SCALE = 1.04f
private const val ITEM_ADDED_PULSE_UP_MILLIS = 180L
