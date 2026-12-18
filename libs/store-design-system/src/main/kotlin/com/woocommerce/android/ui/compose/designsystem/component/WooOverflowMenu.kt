package com.woocommerce.android.ui.compose.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemTheme
import com.woocommerce.android.ui.compose.designsystem.icons.CheckSmall
import com.woocommerce.android.ui.compose.designsystem.icons.Ellipsis
import com.woocommerce.android.ui.compose.designsystem.icons.WooIcons

/**
 * Anchored dropdown menu that owns its expanded state.
 *
 * The design system owns the anchor, the container styling, and dismissal. [trigger] receives the callback that
 * opens the menu, so callers decide what the anchor looks like. [content] receives the callback that closes the
 * menu; invoke it before running a selected action so the menu never stays open behind a navigation.
 *
 * For top app bar actions prefer [WooTopAppBarActionsScope.OverflowAction], which supplies the standard
 * vertical ellipsis trigger. Cards, banners, and list items keep the horizontal ellipsis.
 */
@Composable
fun WooOverflowMenu(
    trigger: @Composable (onClick: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    var isExpanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        trigger { isExpanded = true }
        DropdownMenu(
            expanded = isExpanded,
            onDismissRequest = { isExpanded = false },
            containerColor = WooTheme.colors.surface.default,
            border = BorderStroke(WooTheme.stroke.regular, WooTheme.colors.outlineVariant),
        ) {
            content { isExpanded = false }
        }
    }
}

/**
 * Text item for [WooOverflowMenu]. [isDestructive] switches the label to the error color. [trailingIcon] renders
 * after the label, for menus that mark the selected entry.
 *
 * [subtitle] adds a second, smaller grey line under the label. Screen readers read both lines as one item.
 *
 * [isSelected] makes the item a single-choice option: `true` shows a trailing check and `false` shows nothing, and
 * both are announced as selected or not selected. `null` means the item is not a choice. A selected item can't
 * also have a [trailingIcon].
 */
@Composable
fun WooOverflowMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isSelected: Boolean? = null,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    require(text.isNotBlank()) {
        "WooOverflowMenuItem text must not be blank"
    }
    require(subtitle == null || subtitle.isNotBlank()) {
        "WooOverflowMenuItem subtitle must not be blank"
    }
    require(isSelected != true || trailingIcon == null) {
        "A selected WooOverflowMenuItem can't have a trailing icon"
    }
    DropdownMenuItem(
        text = {
            WooOverflowMenuItemText(
                text = text,
                subtitle = subtitle,
                color = if (isDestructive) {
                    WooTheme.colors.error
                } else {
                    WooTheme.colors.surface.onDefault
                },
                enabled = enabled,
            )
        },
        onClick = onClick,
        modifier = if (isSelected != null) {
            modifier.semantics {
                selected = isSelected
                role = Role.RadioButton
            }
        } else {
            modifier
        },
        trailingIcon = if (isSelected == true) {
            {
                Icon(
                    imageVector = WooIcons.Regular.CheckSmall,
                    contentDescription = null,
                    tint = WooTheme.colors.primary,
                )
            }
        } else {
            trailingIcon
        },
        enabled = enabled,
    )
}

@Composable
private fun WooOverflowMenuItemText(
    text: String,
    subtitle: String?,
    color: Color,
    enabled: Boolean,
) {
    Column(
        modifier = Modifier.padding(vertical = WooTheme.padding.padding3),
        verticalArrangement = Arrangement.spacedBy(WooTheme.spacing.space1),
    ) {
        Text(
            text = text,
            color = color,
            style = WooTheme.text.bodyLarge.regular,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (enabled) {
                    WooTheme.colors.surface.onVariant
                } else {
                    WooTheme.colors.surface.onVariantLowest
                },
                style = WooTheme.text.bodyMedium.regular,
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@PreviewLightDark
@Composable
private fun WooOverflowMenuPreview() {
    WooDesignSystemTheme {
        WooOverflowMenu(
            trigger = { onClick ->
                WooOutlinedIconButton(
                    imageVector = WooIcons.Regular.Ellipsis,
                    contentDescription = "More options",
                    onClick = onClick,
                )
            },
        ) { dismiss ->
            WooOverflowMenuItem(text = "Duplicate", onClick = dismiss)
            WooOverflowMenuItem(text = "Delete", onClick = dismiss, isDestructive = true)
        }
    }
}
