package com.woocommerce.android.ui.woopos.onboarding

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosOutlinedButton
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosPageIndicator
import com.woocommerce.android.ui.woopos.common.composeui.component.WooPosText
import com.woocommerce.android.ui.woopos.common.composeui.component.wooPosFullScreenActionButton
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import kotlinx.coroutines.launch

@Composable
fun WooPosOnboardingGuideScreen(
    onStartPos: () -> Unit,
    onExitPos: () -> Unit,
    viewModel: WooPosOnboardingGuideViewModel = hiltViewModel(),
) {
    val currentOnStartPos by rememberUpdatedState(onStartPos)
    val currentOnExitPos by rememberUpdatedState(onExitPos)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                WooPosOnboardingGuideEvent.StartPos -> currentOnStartPos()
                WooPosOnboardingGuideEvent.ExitPos -> currentOnExitPos()
            }
        }
    }

    BackHandler { viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked) }

    WooPosOnboardingGuideScreen(
        onStartSellingClicked = { viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StartSellingClicked) },
        onExitPosClicked = { viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.ExitPosClicked) },
        onLearnMoreClicked = { viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.LearnMoreClicked) },
        onStepViewed = { step -> viewModel.onUIEvent(WooPosOnboardingGuideUIEvent.StepViewed(step)) },
    )
}

/**
 * Full-screen POS onboarding guide. It has no close button: the merchant either starts selling or exits POS.
 */
@Composable
internal fun WooPosOnboardingGuideScreen(
    onStartSellingClicked: () -> Unit,
    onExitPosClicked: () -> Unit,
    onLearnMoreClicked: () -> Unit,
    onStepViewed: (WooPosOnboardingGuideStep) -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
) {
    val steps = WooPosOnboardingGuideStep.entries
    val stepTitles = steps.map { stringResource(it.title) }
    val pagerState = rememberPagerState(initialPage = initialPage) { steps.size }
    val coroutineScope = rememberCoroutineScope()
    val breakpoint = currentWooPosBreakpoint()
    // Picked once per guide, so resizing the window (split screen, a foldable) doesn't swap the player mid-video.
    val video = remember { WooPosOnboardingVideo.forBreakpoint(breakpoint) }
    val videoPlayer = rememberWooPosOnboardingVideoPlayer(video)
    var isShowingVideo by rememberSaveable { mutableStateOf(false) }
    val sizes = OnboardingGuideSizes(isPhone = breakpoint == WooPosBreakpoint.Phone)

    // From step 2, so merchants who leave on step 1 never load YouTube, and it's ready by the last step.
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage > 0) videoPlayer.preload()
    }

    if (isShowingVideo) {
        WooPosOnboardingVideoDialog(player = videoPlayer, onDismiss = { isShowingVideo = false })
    }

    val currentOnStepViewed by rememberUpdatedState(onStepViewed)
    LaunchedEffect(pagerState) {
        // The settled page, so a swipe that's let go halfway doesn't count as a view.
        snapshotFlow { pagerState.settledPage }.collect { page -> currentOnStepViewed(steps[page]) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceBright)
            .statusBarsPadding(),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            OnboardingGuideStep(
                step = steps[page],
                sizes = sizes,
                // Only the last step links to the video of a sale.
                onLearnMoreClicked = {
                    onLearnMoreClicked()
                    isShowingVideo = true
                }.takeIf { page == steps.lastIndex },
            )
        }

        WooPosPageIndicator(
            pageCount = steps.size,
            currentPage = pagerState.currentPage,
            onPageSelected = { page -> coroutineScope.launch { pagerState.animateScrollToPage(page) } },
            pageName = { page -> stepTitles[page] },
            // The top gap keeps scrolled text from running into the dots.
            modifier = Modifier.padding(top = WooPosSpacing.Medium.value, bottom = sizes.bottomSpacing.value),
        )

        OnboardingGuideButtons(
            onStartSellingClicked = onStartSellingClicked,
            onExitPosClicked = onExitPosClicked,
            bottomPadding = sizes.bottomSpacing.value,
        )
    }
}

@Composable
private fun OnboardingGuideStep(
    step: WooPosOnboardingGuideStep,
    sizes: OnboardingGuideSizes,
    onLearnMoreClicked: (() -> Unit)?,
) {
    // Keeps the illustrations at the same height on every step, whatever the length of the text.
    val textMinHeight = with(LocalDensity.current) { sizes.textMinHeightSp.sp.toDp() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(sizes.illustrationSpacing.value, Alignment.CenterVertically),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .padding(horizontal = WooPosSpacing.XXLarge.value, vertical = WooPosSpacing.Medium.value),
        ) {
            Image(
                painter = painterResource(step.illustration),
                contentDescription = null,
                modifier = Modifier.height(sizes.illustrationHeight),
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(sizes.textSpacing.value),
                modifier = Modifier.heightIn(min = textMinHeight),
            ) {
                WooPosText(
                    text = stringResource(step.title),
                    style = sizes.titleStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                WooPosText(
                    text = stringResource(step.message),
                    style = sizes.messageStyle,
                    color = WooPosTheme.colors.onSurfaceVariantHighest,
                    textAlign = TextAlign.Center,
                )
                if (onLearnMoreClicked != null) {
                    LearnMoreButton(sizes = sizes, onClick = onLearnMoreClicked)
                }
            }
        }
    }
}

@Composable
private fun LearnMoreButton(sizes: OnboardingGuideSizes, onClick: () -> Unit) {
    val contentDescription = stringResource(R.string.woopos_onboarding_guide_learn_more_content_description)
    // Scales with the font size, like the text next to it.
    val iconSize = with(LocalDensity.current) { sizes.learnMoreIconSizeSp.sp.toDp() }
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = LEARN_MORE_MIN_HEIGHT)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_woopos_play),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(iconSize),
        )
        WooPosText(
            text = stringResource(R.string.woopos_onboarding_guide_learn_more),
            style = sizes.learnMoreStyle,
            fontWeight = sizes.learnMoreFontWeight,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = WooPosSpacing.Small.value)
                .clearAndSetSemantics {},
        )
    }
}

@Composable
private fun OnboardingGuideButtons(
    onStartSellingClicked: () -> Unit,
    onExitPosClicked: () -> Unit,
    bottomPadding: Dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooPosSpacing.XLarge.value,
                end = WooPosSpacing.XLarge.value,
                bottom = bottomPadding,
            ),
    ) {
        WooPosButton(
            text = stringResource(R.string.woopos_onboarding_guide_start_selling_button),
            onClick = onStartSellingClicked,
            modifier = Modifier.wooPosFullScreenActionButton(),
        )
        WooPosOutlinedButton(
            text = stringResource(R.string.woopos_onboarding_guide_exit_button),
            onClick = onExitPosClicked,
            modifier = Modifier.wooPosFullScreenActionButton(),
        )
    }
}

/** Phones and tablets use different Figma text styles and sizes, not just the scaled-down tablet ones. */
private class OnboardingGuideSizes(isPhone: Boolean) {
    val titleStyle = if (isPhone) WooPosTypography.BodyLarge else WooPosTypography.Heading
    val messageStyle = if (isPhone) WooPosTypography.BodyMedium else WooPosTypography.BodyLarge
    val learnMoreStyle = if (isPhone) WooPosTypography.BodyMedium else WooPosTypography.BodySmall
    val learnMoreFontWeight = if (isPhone) null else FontWeight.Bold
    val learnMoreIconSizeSp = if (isPhone) 16 else 20
    val illustrationHeight = if (isPhone) 120.dp else 154.dp
    val illustrationSpacing = if (isPhone) WooPosSpacing.XXLarge else WooPosSpacing.XLarge
    val textSpacing = if (isPhone) WooPosSpacing.Large else WooPosSpacing.Small
    val textMinHeightSp = if (isPhone) 144 else 152
    val bottomSpacing = if (isPhone) WooPosSpacing.XLarge else WooPosSpacing.XXLarge
}

private val LEARN_MORE_MIN_HEIGHT = 48.dp

@Composable
private fun OnboardingGuidePreview(page: Int) {
    WooPosTheme {
        WooPosOnboardingGuideScreen(
            onStartSellingClicked = {},
            onExitPosClicked = {},
            onLearnMoreClicked = {},
            onStepViewed = {},
            initialPage = page,
        )
    }
}

@Preview(name = "Step 1, small phone", device = SMALL_PHONE)
@Composable
private fun WooPosOnboardingGuideStep1Preview() = OnboardingGuidePreview(page = 0)

@Preview(name = "Step 2, large phone", device = LARGE_PHONE)
@Composable
private fun WooPosOnboardingGuideStep2Preview() = OnboardingGuidePreview(page = 1)

@Preview(name = "Step 3, dark", device = LARGE_PHONE, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WooPosOnboardingGuideStep3DarkPreview() = OnboardingGuidePreview(page = 2)

@Preview(name = "Step 3, largest font", device = SMALL_PHONE, fontScale = 2f)
@Composable
private fun WooPosOnboardingGuideLargestFontPreview() = OnboardingGuidePreview(page = 2)

@Preview(name = "Step 1, tablet", device = TABLET)
@Composable
private fun WooPosOnboardingGuideTabletStep1Preview() = OnboardingGuidePreview(page = 0)

@Preview(name = "Step 2, small tablet", device = SMALL_TABLET)
@Composable
private fun WooPosOnboardingGuideSmallTabletStep2Preview() = OnboardingGuidePreview(page = 1)

@Preview(name = "Step 3, tablet, dark", device = TABLET, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WooPosOnboardingGuideTabletStep3DarkPreview() = OnboardingGuidePreview(page = 2)

@Preview(name = "Step 3, tablet, largest font", device = TABLET, fontScale = 2f)
@Composable
private fun WooPosOnboardingGuideTabletLargestFontPreview() = OnboardingGuidePreview(page = 2)

private const val SMALL_PHONE = "spec:width=360dp,height=640dp,dpi=420"
private const val LARGE_PHONE = "spec:width=411dp,height=891dp,dpi=420"
private const val SMALL_TABLET = "spec:width=1024dp,height=600dp,dpi=240"
private const val TABLET = "spec:width=1280dp,height=800dp,dpi=240"
