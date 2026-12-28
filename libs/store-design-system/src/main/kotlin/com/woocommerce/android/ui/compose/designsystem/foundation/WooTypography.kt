package com.woocommerce.android.ui.compose.designsystem.foundation

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

@Immutable
@Suppress("LongParameterList")
data class WooTypography(
    val displayLarge: WooTextRole,
    val displayMedium: WooTextRole,
    val displaySmall: WooTextRole,
    val headlineLarge: WooTextRole,
    val headlineMedium: WooTextRole,
    val headlineSmall: WooTextRole,
    val titleLarge: WooTextRole,
    val titleMedium: WooTextRole,
    val titleSmall: WooTextRole,
    val bodyLarge: WooTextRole,
    val bodyMedium: WooTextRole,
    val bodySmall: WooTextRole,
    val labelLarge: WooTextRole,
    val labelMedium: WooTextRole,
    val labelSmall: WooTextRole,
)

@Immutable
data class WooTextRole(
    val regular: TextStyle,
    val emphasized: TextStyle,
    val strong: TextStyle,
)

internal val DefaultWooTypography = WooTypography(
    displayLarge = textRole(size = 56, lineHeight = 64),
    displayMedium = textRole(size = 48, lineHeight = 52),
    displaySmall = textRole(size = 36, lineHeight = 44),
    headlineLarge = textRole(size = 34, lineHeight = 40),
    headlineMedium = textRole(size = 28, lineHeight = 36),
    headlineSmall = textRole(size = 24, lineHeight = 32),
    titleLarge = textRole(size = 20, lineHeight = 28),
    titleMedium = textRole(size = 17, lineHeight = 20),
    titleSmall = textRole(size = 14, lineHeight = 16),
    bodyLarge = textRole(size = 17, lineHeight = 24),
    bodyMedium = textRole(size = 15, lineHeight = 20),
    bodySmall = textRole(size = 13, lineHeight = 16),
    labelLarge = textRole(size = 16, lineHeight = 24),
    labelMedium = textRole(size = 14, lineHeight = 20),
    labelSmall = textRole(size = 10, lineHeight = 14),
)

// Store content can be in another language than the app, so each text gets its direction from its content. TextAlign
// Start and End would follow that direction too, so the default alignment is set from the layout direction instead.
@Composable
internal fun wooTypography(): WooTypography {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    return remember(isRtl) {
        DefaultWooTypography.merge(
            TextStyle(
                textDirection = TextDirection.Content,
                textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
            )
        )
    }
}

private fun WooTypography.merge(style: TextStyle) = WooTypography(
    displayLarge = displayLarge.merge(style),
    displayMedium = displayMedium.merge(style),
    displaySmall = displaySmall.merge(style),
    headlineLarge = headlineLarge.merge(style),
    headlineMedium = headlineMedium.merge(style),
    headlineSmall = headlineSmall.merge(style),
    titleLarge = titleLarge.merge(style),
    titleMedium = titleMedium.merge(style),
    titleSmall = titleSmall.merge(style),
    bodyLarge = bodyLarge.merge(style),
    bodyMedium = bodyMedium.merge(style),
    bodySmall = bodySmall.merge(style),
    labelLarge = labelLarge.merge(style),
    labelMedium = labelMedium.merge(style),
    labelSmall = labelSmall.merge(style),
)

private fun WooTextRole.merge(style: TextStyle) = WooTextRole(
    regular = regular.merge(style),
    emphasized = emphasized.merge(style),
    strong = strong.merge(style),
)

internal fun WooTypography.toMaterialTypography(): Typography = Typography(
    displayLarge = displayLarge.regular,
    displayMedium = displayMedium.regular,
    displaySmall = displaySmall.regular,
    headlineLarge = headlineLarge.regular,
    headlineMedium = headlineMedium.regular,
    headlineSmall = headlineSmall.regular,
    titleLarge = titleLarge.regular,
    titleMedium = titleMedium.regular,
    titleSmall = titleSmall.regular,
    bodyLarge = bodyLarge.regular,
    bodyMedium = bodyMedium.regular,
    bodySmall = bodySmall.regular,
    labelLarge = labelLarge.regular,
    labelMedium = labelMedium.regular,
    labelSmall = labelSmall.regular,
)

internal val LocalWooText = staticCompositionLocalOf<WooTypography> {
    error("WooTheme.text is not available. Wrap content in WooDesignSystemTheme.")
}

private fun textRole(
    size: Int,
    lineHeight: Int,
): WooTextRole = WooTextRole(
    regular = textStyle(
        size = size,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Normal,
    ),
    emphasized = textStyle(
        size = size,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Medium,
    ),
    strong = textStyle(
        size = size,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Bold,
    ),
)

private fun textStyle(
    size: Int,
    lineHeight: Int,
    fontWeight: FontWeight,
): TextStyle = TextStyle(
    fontWeight = fontWeight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    // Since Android 15, negative letter spacing cuts off the last letters of Arabic text
    letterSpacing = 0.sp,
)
