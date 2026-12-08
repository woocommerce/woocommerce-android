package com.woocommerce.android.ui.woopos.common.pin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosIconSize
import com.woocommerce.android.ui.woopos.common.composeui.designsystem.WooPosSpacing

internal val PIN_PHONE_COMPACT_BODY_HEIGHT = 380.dp

internal enum class WooPosPINPhoneLayoutMode { COMPACT, REGULAR }

@Composable
internal fun WooPosPINPhoneLayout(
    header: @Composable () -> Unit,
    content: @Composable BoxWithConstraintsScope.(WooPosPINPhoneLayoutMode) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxHeight < PIN_PHONE_COMPACT_BODY_HEIGHT) {
            Box(Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().padding(horizontal = WooPosIconSize.XLarge.value),
                    contentAlignment = Alignment.Center,
                ) {
                    content(WooPosPINPhoneLayoutMode.COMPACT)
                }
                header()
            }
            return@BoxWithConstraints
        }
        Column(
            Modifier.fillMaxSize().padding(
                horizontal = WooPosSpacing.XLarge.value,
                vertical = WooPosSpacing.Medium.value,
            ),
        ) {
            header()
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                content(WooPosPINPhoneLayoutMode.REGULAR)
            }
        }
    }
}
