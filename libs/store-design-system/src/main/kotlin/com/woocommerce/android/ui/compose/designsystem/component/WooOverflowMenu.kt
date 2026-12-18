package com.woocommerce.android.ui.compose.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.woocommerce.android.ui.compose.designsystem.WooTheme
import com.woocommerce.android.ui.compose.designsystem.foundation.WooDesignSystemTheme
import com.woocommerce.android.ui.compose.designsystem.icons.AngleRight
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
 * [content] may hold [WooOverflowSubmenuItem]s. Opening one closes the menu and shows its options in a new popup
 * at the same anchor. [content] is composed in both popups, so a menu with submenus should hold only
 * [WooOverflowMenuItem]s and [WooOverflowSubmenuItem]s. The menu always reopens at the top level.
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
    var isTopExpanded by remember { mutableStateOf(false) }
    var isSubmenuExpanded by remember { mutableStateOf(false) }
    // Kept after the submenu closes so its options stay drawn while the popup animates out.
    var openSubmenuKey by remember { mutableStateOf<String?>(null) }
    val dismiss = {
        isTopExpanded = false
        isSubmenuExpanded = false
    }
    val openSubmenu = { key: String ->
        openSubmenuKey = key
        isTopExpanded = false
        isSubmenuExpanded = true
    }
    Box(modifier = modifier) {
        trigger { isTopExpanded = true }
        WooOverflowMenuPopup(
            expanded = isTopExpanded,
            onDismissRequest = { isTopExpanded = false },
        ) {
            CompositionLocalProvider(
                LocalWooOverflowMenuLevel provides WooOverflowMenuLevel(
                    openKey = null,
                    parentKey = null,
                    openSubmenu = openSubmenu,
                ),
            ) {
                content(dismiss)
            }
        }
        WooOverflowMenuPopup(
            expanded = isSubmenuExpanded,
            onDismissRequest = { isSubmenuExpanded = false },
        ) {
            openSubmenuKey?.let { key ->
                CompositionLocalProvider(
                    LocalWooOverflowMenuLevel provides WooOverflowMenuLevel(
                        openKey = key,
                        parentKey = null,
                        openSubmenu = openSubmenu,
                    ),
                ) {
                    content(dismiss)
                }
            }
        }
    }
}

@Composable
private fun WooOverflowMenuPopup(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        containerColor = WooTheme.colors.surface.default,
        border = BorderStroke(WooTheme.stroke.regular, WooTheme.colors.outlineVariant),
        content = content,
    )
}

/**
 * Which items of a [WooOverflowMenu] draw in the current popup. [openKey] is the submenu the popup shows, or `null`
 * for the top level. [parentKey] is the submenu the items belong to, or `null` for top-level items.
 */
private class WooOverflowMenuLevel(
    val openKey: String?,
    val parentKey: String?,
    val openSubmenu: (String) -> Unit,
) {
    val isVisible: Boolean
        get() = parentKey == openKey
}

private val LocalWooOverflowMenuLevel = compositionLocalOf<WooOverflowMenuLevel?> { null }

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
    if (LocalWooOverflowMenuLevel.current?.isVisible == false) return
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

/**
 * Row for [WooOverflowMenu] that opens a submenu. It shows [text], an optional [subtitle] and a trailing chevron.
 * Tapping it closes the menu and opens [content] in a new popup at the same anchor, under a header with [text].
 * Back or a tap outside closes the submenu.
 *
 * [content] holds the options, usually [WooOverflowMenuItem]s with `isSelected` set. Like any menu item, each
 * option should call the menu's `dismiss` before running its action. Submenus can't be nested.
 *
 * [key] tells submenus apart and must be unique within the menu. It defaults to [text].
 */
@Composable
fun WooOverflowSubmenuItem(
    text: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    key: String = text,
    content: @Composable ColumnScope.() -> Unit,
) {
    require(text.isNotBlank()) {
        "WooOverflowSubmenuItem text must not be blank"
    }
    require(subtitle == null || subtitle.isNotBlank()) {
        "WooOverflowSubmenuItem subtitle must not be blank"
    }
    val level = LocalWooOverflowMenuLevel.current
    require(level?.parentKey == null) {
        "WooOverflowSubmenuItem can't be nested in another submenu"
    }
    val openKey = level?.openKey
    when {
        level == null || openKey == null -> WooOverflowSubmenuRow(
            text = text,
            subtitle = subtitle,
            enabled = enabled,
            onClick = { level?.openSubmenu?.invoke(key) },
            modifier = modifier,
        )

        openKey == key -> CompositionLocalProvider(
            LocalWooOverflowMenuLevel provides WooOverflowMenuLevel(
                openKey = key,
                parentKey = key,
                openSubmenu = level.openSubmenu,
            ),
        ) {
            WooOverflowSubmenuContent(text = text, content = content)
        }
    }
}

@Composable
private fun WooOverflowSubmenuRow(
    text: String,
    subtitle: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DropdownMenuItem(
        text = {
            WooOverflowMenuItemText(
                text = text,
                subtitle = subtitle,
                color = WooTheme.colors.surface.onDefault,
                enabled = enabled,
            )
        },
        onClick = onClick,
        modifier = modifier.semantics { role = Role.DropdownList },
        trailingIcon = {
            Icon(
                imageVector = WooIcons.Regular.AngleRight,
                contentDescription = null,
                modifier = Modifier.size(WooTheme.iconSize.size18),
            )
        },
        enabled = enabled,
    )
}

/**
 * Body of an open submenu: a heading with the row's [text], a divider, then the options.
 */
@Composable
internal fun WooOverflowSubmenuContent(
    text: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        Text(
            text = text,
            color = WooTheme.colors.surface.onVariant,
            style = WooTheme.text.bodyMedium.emphasized,
            modifier = Modifier
                .fillMaxWidth()
                .padding(MenuDefaults.DropdownMenuItemContentPadding)
                .padding(vertical = WooTheme.padding.padding4)
                .semantics { heading() },
        )
        WooDivider()
        content()
    }
}

@Composable
internal fun WooOverflowMenuDemo(
    modifier: Modifier = Modifier,
) {
    var isScheduled by rememberSaveable { mutableStateOf(true) }
    var orderDateType by rememberSaveable { mutableStateOf(DEMO_ORDER_DATE_TYPES.first().title) }

    WooOverflowMenu(
        trigger = { onClick ->
            WooOutlinedIconButton(
                imageVector = WooIcons.Regular.Ellipsis,
                contentDescription = "Settings",
                onClick = onClick,
            )
        },
        modifier = modifier,
    ) { dismiss ->
        WooOverflowSubmenuItem(text = "Updates", subtitle = "How often data updates") {
            WooOverflowMenuItem(
                text = "Scheduled",
                onClick = {
                    dismiss()
                    isScheduled = true
                },
                subtitle = "Every 12 hours",
                isSelected = isScheduled,
            )
            WooOverflowMenuItem(
                text = "Immediately",
                onClick = {
                    dismiss()
                    isScheduled = false
                },
                subtitle = "As soon as data arrives",
                isSelected = !isScheduled,
            )
        }
        WooOverflowSubmenuItem(text = "Order date type", subtitle = "What counts as order date") {
            DEMO_ORDER_DATE_TYPES.forEach { option ->
                WooOverflowMenuItem(
                    text = option.title,
                    onClick = {
                        dismiss()
                        orderDateType = option.title
                    },
                    subtitle = option.subtitle,
                    isSelected = orderDateType == option.title,
                )
            }
        }
    }
}

private data class WooOverflowMenuDemoOption(val title: String, val subtitle: String)

private val DEMO_ORDER_DATE_TYPES = listOf(
    WooOverflowMenuDemoOption("Paid orders", "Count orders on the date the order was paid."),
    WooOverflowMenuDemoOption("Placed orders", "Count orders on the date they were placed or created."),
    WooOverflowMenuDemoOption("Completed orders", "Count orders on the date they were marked as completed."),
)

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
            WooOverflowSubmenuItem(text = "Updates", subtitle = "How often data updates") {
                WooOverflowMenuItem(text = "Scheduled", onClick = dismiss, isSelected = true)
                WooOverflowMenuItem(text = "Immediately", onClick = dismiss, isSelected = false)
            }
            WooOverflowMenuItem(text = "Duplicate", onClick = dismiss)
            WooOverflowMenuItem(text = "Delete", onClick = dismiss, isDestructive = true)
        }
    }
}

@Suppress("UnusedPrivateMember")
@PreviewLightDark
@Composable
private fun WooOverflowSubmenuPreview() {
    WooDesignSystemTheme {
        Row(
            modifier = Modifier
                .background(WooTheme.colors.surface.default)
                .padding(WooTheme.padding.padding3),
            horizontalArrangement = Arrangement.spacedBy(WooTheme.spacing.space3),
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                WooOverflowSubmenuItem(text = "Updates", subtitle = "How often data updates") {}
                WooOverflowSubmenuItem(text = "Order date type", subtitle = "What counts as order date") {}
            }
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                WooOverflowSubmenuContent(text = "Updates") {
                    WooOverflowMenuItem(
                        text = "Scheduled",
                        onClick = {},
                        subtitle = "Every 12 hours",
                        isSelected = true,
                    )
                    WooOverflowMenuItem(
                        text = "Immediately",
                        onClick = {},
                        subtitle = "As soon as data arrives",
                        isSelected = false,
                    )
                }
            }
        }
    }
}
