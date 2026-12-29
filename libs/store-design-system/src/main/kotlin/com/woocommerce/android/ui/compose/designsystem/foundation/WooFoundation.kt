package com.woocommerce.android.ui.compose.designsystem.foundation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

@Immutable
data class WooFoundation(
    val colors: WooColors,
    val text: WooTypography,
    val spacing: WooSpacing,
    val padding: WooPadding,
    val radius: WooRadius,
    val iconSize: WooIconSize,
    val stroke: WooStroke,
)

object WooFoundationDefaults {
    val spacing: WooSpacing = DefaultWooSpacing
    val padding: WooPadding = DefaultWooPadding
    val radius: WooRadius = DefaultWooRadius
    val iconSize: WooIconSize = DefaultWooIconSize
    val stroke: WooStroke = DefaultWooStroke

    @Composable
    fun foundation(useDarkTheme: Boolean = isSystemInDarkTheme()): WooFoundation = WooFoundation(
        colors = colors(useDarkTheme = useDarkTheme),
        text = text(),
        spacing = spacing,
        padding = padding,
        radius = radius,
        iconSize = iconSize,
        stroke = stroke,
    )

    @Composable
    fun text(): WooTypography = wooTypography()

    @Composable
    fun colors(useDarkTheme: Boolean): WooColors = wooColors(useDarkTheme = useDarkTheme)
}
