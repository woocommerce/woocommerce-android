package com.woocommerce.android.ui.orders.details.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.compose.animations.SkeletonView
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooTopAppBar
import com.woocommerce.android.ui.compose.designsystem.icons.AngleDown
import com.woocommerce.android.ui.compose.designsystem.icons.AngleUp
import com.woocommerce.android.ui.compose.designsystem.icons.ArrowLeft
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons
import com.woocommerce.android.ui.orders.details.OrderDetailToolbarUiState
import kotlinx.coroutines.delay

@Composable
internal fun OrderDetailTopAppBar(
    state: OrderDetailToolbarUiState,
    showNavigationIcon: Boolean,
    showDivider: Boolean,
    callbacks: OrderDetailToolbarCallbacks,
    modifier: Modifier = Modifier,
) {
    WooTopAppBar(
        title = state.title,
        modifier = modifier.testTag(OrderDetailTestTags.TOOLBAR),
        windowInsets = WindowInsets(0),
        navigationIcon = if (showNavigationIcon) WooIcons.Regular.ArrowLeft else null,
        navigationIconContentDescription = if (showNavigationIcon) stringResource(R.string.back) else null,
        onNavigationClick = if (showNavigationIcon) callbacks.onBackClicked else null,
        showDivider = showDivider,
        actions = {
            if (state.isOrderNavigationVisible) {
                IconAction(
                    imageVector = WooIcons.Regular.AngleUp,
                    contentDescription = stringResource(R.string.previous_order),
                    onClick = callbacks.onPreviousOrderClicked,
                    modifier = Modifier.testTag(OrderDetailTestTags.TOOLBAR_PREVIOUS_ORDER),
                    enabled = state.isPreviousOrderEnabled,
                )
                IconAction(
                    imageVector = WooIcons.Regular.AngleDown,
                    contentDescription = stringResource(R.string.next_order),
                    onClick = callbacks.onNextOrderClicked,
                    modifier = Modifier.testTag(OrderDetailTestTags.TOOLBAR_NEXT_ORDER),
                    enabled = state.isNextOrderEnabled,
                )
            }
            TextAction(
                text = stringResource(R.string.edit),
                onClick = callbacks.onEditClicked,
                modifier = Modifier.testTag(OrderDetailTestTags.TOOLBAR_EDIT),
                enabled = state.isEditEnabled,
            )
        },
    )
}

@Composable
internal fun OrderDetailLoadingState(modifier: Modifier = Modifier) {
    val inspectionMode = LocalInspectionMode.current
    var isVisible by remember { mutableStateOf(inspectionMode) }
    LaunchedEffect(inspectionMode) {
        if (!inspectionMode) {
            delay(LOADING_DELAY_MS)
            isVisible = true
        }
    }

    if (isVisible) {
        val loadingDescription = stringResource(R.string.loading)
        val skeletonShape = RoundedCornerShape(WooTheme.radius.medium)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(WooTheme.padding.padding7)
                .testTag(OrderDetailTestTags.LOADING)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = loadingDescription
                },
            verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space5),
        ) {
            SkeletonView(
                modifier = Modifier
                    .fillMaxWidth(SKELETON_TITLE_WIDTH)
                    .height(SKELETON_TITLE_HEIGHT)
                    .clip(skeletonShape),
            )
            SkeletonView(
                modifier = Modifier
                    .fillMaxWidth(SKELETON_SHORT_WIDTH)
                    .height(SKELETON_LINE_HEIGHT)
                    .clip(skeletonShape),
            )
            repeat(SKELETON_ROW_COUNT) {
                SkeletonView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SKELETON_ROW_HEIGHT)
                        .clip(skeletonShape),
                )
            }
        }
    }
}

@Composable
internal fun OrderDetailEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = WooTheme.padding.padding7, vertical = WooTheme.padding.padding8)
            .testTag(OrderDetailTestTags.EMPTY),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.empty_order_detail_title),
            style = WooTheme.text.titleLarge.emphasized,
            color = WooTheme.colors.background.onSection,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Image(
            painter = painterResource(R.drawable.img_empty_orders_no_orders),
            contentDescription = null,
            modifier = Modifier.padding(top = WooTheme.padding.padding8),
        )
        Text(
            text = stringResource(R.string.empty_order_detail_message),
            style = WooTheme.text.bodyLarge.regular,
            color = WooTheme.colors.background.onSectionVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = WooTheme.padding.padding8),
        )
    }
}

@Composable
internal fun OrderDetailNoOrderState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag(OrderDetailTestTags.NO_ORDER),
    )
}

private const val LOADING_DELAY_MS = 250L
private const val SKELETON_ROW_COUNT = 4
private const val SKELETON_TITLE_WIDTH = 0.55f
private const val SKELETON_SHORT_WIDTH = 0.35f
private val SKELETON_TITLE_HEIGHT = 24.dp
private val SKELETON_LINE_HEIGHT = 16.dp
private val SKELETON_ROW_HEIGHT = 64.dp
