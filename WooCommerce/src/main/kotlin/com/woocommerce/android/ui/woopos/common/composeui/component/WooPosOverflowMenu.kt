package com.woocommerce.android.ui.woopos.common.composeui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.woocommerce.android.R
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosTypography
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.currentWooPosBreakpoint
import com.woocommerce.android.ui.woopos.common.composeui.modifier.reportWooPosUserActivity

@Composable
fun WooPosOverflowMenu(
    modifier: Modifier = Modifier,
    primaryAction: WooPosOverflowPrimaryAction? = null,
    items: List<WooPosOverflowMenuItem>,
    contentDescription: String = stringResource(R.string.more_menu),
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(WooPosSpacing.Small.value),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (primaryAction != null) {
            WooPosButtonSmall(
                text = primaryAction.label,
                onClick = primaryAction.onClick
            )
        }

        if (items.isNotEmpty()) {
            OverflowDropdown(items = items, contentDescription = contentDescription)
        }
    }
}

@Composable
private fun OverflowDropdown(items: List<WooPosOverflowMenuItem>, contentDescription: String) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { showMenu = true }) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_menu_more_vert),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        if (currentWooPosBreakpoint() == WooPosBreakpoint.Phone) {
            FullScreenMenuOverlay(isVisible = showMenu, onClick = { showMenu = false })
        }

        DropdownMenu(
            modifier = Modifier
                .reportWooPosUserActivity()
                .background(color = MaterialTheme.colorScheme.surfaceContainerLowest),
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    modifier = Modifier.semantics {
                        item.contentDescription?.let { this.contentDescription = it }
                    },
                    text = {
                        WooPosText(
                            text = item.label,
                            style = WooPosTypography.BodyMedium,
                            color = item.color
                        )
                    },
                    leadingIcon = item.icon?.let { icon ->
                        {
                            Icon(
                                imageVector = ImageVector.vectorResource(icon),
                                contentDescription = null,
                                tint = item.color.takeOrElse { MaterialTheme.colorScheme.onSurface },
                                modifier = Modifier.size(WooPosIconSize.Small.value),
                            )
                        }
                    },
                    onClick = {
                        showMenu = false
                        item.onClick()
                    }
                )
            }
        }
    }
}

@Composable
private fun FullScreenMenuOverlay(isVisible: Boolean, onClick: () -> Unit) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = isVisible
    if (visibleState.currentState || !visibleState.isIdle) {
        Popup(
            popupPositionProvider = WindowOriginPositionProvider,
            properties = PopupProperties(focusable = false, clippingEnabled = false),
        ) {
            WooPosBackgroundOverlay(
                modifier = Modifier.clearAndSetSemantics {},
                visibleState = visibleState,
                onClick = onClick,
            )
        }
    }
}

private object WindowOriginPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

data class WooPosOverflowPrimaryAction(
    val label: String,
    val onClick: () -> Unit,
)

data class WooPosOverflowMenuItem(
    val label: String,
    val color: Color = Color.Unspecified,
    val contentDescription: String? = null,
    @DrawableRes val icon: Int? = null,
    val onClick: () -> Unit,
)
