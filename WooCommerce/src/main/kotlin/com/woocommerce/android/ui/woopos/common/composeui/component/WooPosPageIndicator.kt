package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.WooPosPreview
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTheme

/**
 * Page dots for paged content. TalkBack users can change the page by adjusting the indicator like a slider
 * (swipe up or down).
 *
 * @param pageName read by TalkBack with the page number, e.g. the page title.
 */
@Composable
fun WooPosPageIndicator(
    pageCount: Int,
    currentPage: Int,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pageName: ((Int) -> String)? = null,
    style: WooPosPageIndicatorStyle = WooPosPageIndicatorStyle.FilledDots,
) {
    val label = stringResource(R.string.woopos_page_indicator_label)
    val position = stringResource(R.string.woopos_page_indicator_position, currentPage + 1, pageCount)
    val state = pageName?.let {
        stringResource(R.string.woopos_page_indicator_named_position, it(currentPage), position)
    } ?: position

    Row(
        horizontalArrangement = Arrangement.spacedBy(DOT_SPACING),
        modifier = modifier.clearAndSetSemantics {
            contentDescription = label
            stateDescription = state
            if (pageCount > 1) {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = currentPage.toFloat(),
                    range = 0f..(pageCount - 1).toFloat(),
                    steps = pageCount - 2,
                )
                // TalkBack can send a fraction of a page (e.g. +5% with 2 pages), so step one page in its direction.
                setProgress { target ->
                    val page = when {
                        target > currentPage -> currentPage + 1
                        target < currentPage -> currentPage - 1
                        else -> currentPage
                    }
                    if (page in 0 until pageCount && page != currentPage) {
                        onPageSelected(page)
                        true
                    } else {
                        false
                    }
                }
            }
        }
    ) {
        repeat(pageCount) { page ->
            PageDot(isSelected = page == currentPage, style = style)
        }
    }
}

@Composable
private fun PageDot(isSelected: Boolean, style: WooPosPageIndicatorStyle) {
    val color by animateColorAsState(
        targetValue = if (isSelected) {
            when (style) {
                WooPosPageIndicatorStyle.FilledDots -> MaterialTheme.colorScheme.primary
                WooPosPageIndicatorStyle.OutlinedPill -> WooPosTheme.colors.onSurfaceVariantHighest
            }
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = UNSELECTED_DOT_ALPHA)
        },
        label = "PageDotColor"
    )
    val width by animateDpAsState(
        targetValue = if (isSelected && style == WooPosPageIndicatorStyle.OutlinedPill) PILL_WIDTH else DOT_SIZE,
        label = "PageDotWidth",
    )
    Box(
        modifier = Modifier
            .width(width)
            .height(DOT_SIZE)
            .then(
                if (!isSelected && style == WooPosPageIndicatorStyle.OutlinedPill) {
                    Modifier.border(DOT_BORDER, WooPosTheme.colors.outline, CircleShape)
                } else {
                    Modifier.background(color, CircleShape)
                }
            )
    )
}

private val DOT_SIZE = 8.dp
private val DOT_SPACING = 8.dp
private val PILL_WIDTH = 40.dp
private val DOT_BORDER = 1.dp
private const val UNSELECTED_DOT_ALPHA = 0.2f

@WooPosPreview
@Composable
fun WooPosPageIndicatorPreview() {
    WooPosTheme {
        Column(
            verticalArrangement = Arrangement.spacedBy(WooPosSpacing.Medium.value),
            modifier = Modifier.padding(WooPosSpacing.Medium.value)
        ) {
            WooPosPageIndicator(pageCount = 2, currentPage = 0, onPageSelected = {})
            WooPosPageIndicator(pageCount = 2, currentPage = 1, onPageSelected = {})
            WooPosPageIndicator(pageCount = 3, currentPage = 0, onPageSelected = {})
            WooPosPageIndicator(pageCount = 3, currentPage = 1, onPageSelected = {})
            WooPosPageIndicator(pageCount = 3, currentPage = 2, onPageSelected = {})
            WooPosPageIndicator(pageCount = 5, currentPage = 0, onPageSelected = {})
            WooPosPageIndicator(pageCount = 5, currentPage = 2, onPageSelected = {})
            WooPosPageIndicator(pageCount = 5, currentPage = 4, onPageSelected = {})
            WooPosPageIndicator(
                pageCount = 3,
                currentPage = 0,
                onPageSelected = {},
                style = WooPosPageIndicatorStyle.OutlinedPill,
            )
        }
    }
}
