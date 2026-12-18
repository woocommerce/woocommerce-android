package com.woocommerce.android.ui.dashboard.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.woocommerce.android.model.DashboardWidget
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemThemeWithBackground
import com.woocommerce.android.ui.dashboard.DashboardSkeleton
import com.woocommerce.android.ui.dashboard.DashboardViewModel.DashboardWidgetMenu
import com.woocommerce.android.ui.dashboard.WidgetCard
import com.woocommerce.android.ui.dashboard.defaultHideMenuEntry

@Composable
internal fun DashboardPerformanceSkeletonCard(
    onHideClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SkeletonWidgetCard(
        type = DashboardWidget.Type.STATS,
        onHideClicked = onHideClicked,
        modifier = modifier,
    )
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
    )
}

@Composable
private fun SkeletonWidgetCard(
    type: DashboardWidget.Type,
    onHideClicked: () -> Unit,
    modifier: Modifier,
) {
    WidgetCard(
        titleResource = type.titleResource,
        menu = DashboardWidgetMenu(listOf(type.defaultHideMenuEntry(onHideClicked))),
        isError = false,
        modifier = modifier,
    ) {
        SkeletonCardBody()
    }
}

@Composable
private fun SkeletonCardBody() {
    Column(
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = WooTheme.padding.padding5,
                end = WooTheme.padding.padding5,
                bottom = WooTheme.padding.padding7,
            ),
    ) {
        repeat(SKELETON_LINE_COUNT) {
            DashboardSkeleton(width = 100.dp, height = 20.dp)
        }
    }
}

private const val SKELETON_LINE_COUNT = 3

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
