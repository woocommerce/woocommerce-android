package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.util.ext.isWooPosPhoneLayout

enum class WooPosListDetailPane { List, Detail }

sealed interface WooPosListDetailMode {
    data class SinglePane(val visiblePane: WooPosListDetailPane) : WooPosListDetailMode
    data object DualPane : WooPosListDetailMode
}

object WooPosListDetailTransitions {
    val forwardEnter: EnterTransition = slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth })
    val forwardExit: ExitTransition = slideOutHorizontally(targetOffsetX = { fullWidth -> -fullWidth })
    val backEnter: EnterTransition = slideInHorizontally(initialOffsetX = { fullWidth -> -fullWidth })
    val backExit: ExitTransition = slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth })
}

@Composable
fun wooPosListDetailMode(visiblePane: WooPosListDetailPane): WooPosListDetailMode =
    if (LocalContext.current.isWooPosPhoneLayout()) {
        WooPosListDetailMode.SinglePane(visiblePane)
    } else {
        WooPosListDetailMode.DualPane
    }

@Composable
fun WooPosListDetailLayout(
    mode: WooPosListDetailMode,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (mode) {
        is WooPosListDetailMode.SinglePane -> SinglePaneLayout(mode.visiblePane, list, detail, modifier)
        WooPosListDetailMode.DualPane -> DualPaneLayout(list, detail, modifier)
    }
}

@Composable
private fun SinglePaneLayout(
    visiblePane: WooPosListDetailPane,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier,
) {
    AnimatedContent(
        targetState = visiblePane,
        transitionSpec = {
            when (targetState) {
                WooPosListDetailPane.Detail ->
                    WooPosListDetailTransitions.forwardEnter togetherWith WooPosListDetailTransitions.forwardExit
                WooPosListDetailPane.List ->
                    WooPosListDetailTransitions.backEnter togetherWith WooPosListDetailTransitions.backExit
            }
        },
        label = "woo_pos_list_detail_transition",
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceBright),
    ) { pane ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (pane) {
                WooPosListDetailPane.List -> list()
                WooPosListDetailPane.Detail -> detail()
            }
        }
    }
}

@Composable
private fun DualPaneLayout(
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier,
) {
    Row(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(LIST_PANE_WEIGHT)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceBright)
        ) {
            list()
        }
        Box(
            modifier = Modifier
                .weight(DETAIL_PANE_WEIGHT)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            detail()
        }
    }
}

private const val LIST_PANE_WEIGHT = 0.3f
private const val DETAIL_PANE_WEIGHT = 0.7f

@Composable
private fun PreviewPaneText(text: String) {
    WooPosText(
        text = text,
        style = WooPosTypography.Heading,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(WooPosSpacing.Medium.value),
    )
}

@WooPosPreview
@Composable
fun WooPosListDetailLayoutDualPanePreview() {
    WooPosTheme {
        WooPosListDetailLayout(
            mode = WooPosListDetailMode.DualPane,
            list = { PreviewPaneText("Items") },
            detail = { PreviewPaneText("Item details") },
        )
    }
}

@WooPosPreview
@Composable
fun WooPosListDetailLayoutSinglePaneListPreview() {
    WooPosTheme {
        WooPosListDetailLayout(
            mode = WooPosListDetailMode.SinglePane(WooPosListDetailPane.List),
            list = { PreviewPaneText("Items") },
            detail = { PreviewPaneText("Item details") },
        )
    }
}

@WooPosPreview
@Composable
fun WooPosListDetailLayoutSinglePaneDetailPreview() {
    WooPosTheme {
        WooPosListDetailLayout(
            mode = WooPosListDetailMode.SinglePane(WooPosListDetailPane.Detail),
            list = { PreviewPaneText("Items") },
            detail = { PreviewPaneText("Item details") },
        )
    }
}
