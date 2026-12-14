package com.woocommerce.android.ui.dashboard.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.woocommerce.android.model.DashboardWidget
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.component.WooDivider
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.dashboard.DashboardSkeleton
import com.woocommerce.android.ui.dashboard.DashboardViewModel.DashboardWidgetMenu
import com.woocommerce.android.ui.dashboard.WidgetCard
import com.woocommerce.android.ui.dashboard.defaultHideMenuEntry
import com.woocommerce.android.ui.dashboard.topperformers.TopPerformerSkeletonItem

@Composable
internal fun DashboardPerformanceSkeletonCard(
    onHideClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SkeletonWidgetCard(
        type = DashboardWidget.Type.STATS,
        onHideClicked = onHideClicked,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = WooTheme.padding.padding5,
                    end = WooTheme.padding.padding5,
                    bottom = WooTheme.padding.padding5,
                ),
        ) {
            DashboardSkeleton(width = 120.dp, height = 14.dp)
            Spacer(modifier = Modifier.height(WooTheme.padding.padding4))
            DashboardSkeleton(width = 160.dp, height = 28.dp)
            Spacer(modifier = Modifier.height(WooTheme.padding.padding5))
            DashboardSkeleton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
            )
        }
    }
}

@Composable
internal fun DashboardTopPerformersSkeletonCard(
    onHideClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SkeletonWidgetCard(
        type = DashboardWidget.Type.POPULAR_PRODUCTS,
        onHideClicked = onHideClicked,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = WooTheme.padding.padding5)) {
            repeat(TOP_PERFORMERS_SKELETON_ROWS) {
                TopPerformerSkeletonItem()
                if (it < TOP_PERFORMERS_SKELETON_ROWS - 1) {
                    WooDivider()
                }
            }
        }
    }
}

@Composable
private fun SkeletonWidgetCard(
    type: DashboardWidget.Type,
    onHideClicked: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    WidgetCard(
        titleResource = type.titleResource,
        menu = DashboardWidgetMenu(listOf(type.defaultHideMenuEntry(onHideClicked))),
        isError = false,
        modifier = modifier,
        content = content,
    )
}

private const val TOP_PERFORMERS_SKELETON_ROWS = 3

@PreviewLightDark
@Composable
private fun DashboardPerformanceSkeletonCardPreview() {
    WooDesignSystemThemeWithBackground {
        DashboardPerformanceSkeletonCard(onHideClicked = {})
    }
}

@PreviewLightDark
@Composable
private fun DashboardTopPerformersSkeletonCardPreview() {
    WooDesignSystemThemeWithBackground {
        DashboardTopPerformersSkeletonCard(onHideClicked = {})
    }
}
